package com.oleksandrhutsul.audioroute

import android.Manifest.permission.*
import android.app.Application
import android.bluetooth.*
import android.content.*
import android.media.*
import android.os.*
import androidx.datastore.preferences.core.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.util.UUID

fun Context.granted(p:String) = checkSelfPermission(p)==0
class App:Application() {
    val scope = CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    val engine by lazy { Engine(this) }
    val scanner by lazy { BluetoothCapabilityScanner(this) }
    val prefs by lazy {
        preferences.data.catch { engine.problem("Settings unavailable"); emit(emptyPreferences()) }
            .stateIn(scope,SharingStarted.Eagerly,emptyPreferences())
    }
    fun save(change:(MutablePreferences)->Unit) {
        scope.launch {
            runCatching { preferences.edit { change(it) } }.onFailure { engine.problem("Settings write failed") }
        }
    }
}
fun AudioDeviceInfo.port(eligible:Boolean=false) = Port(id,type,productName.toString(),
    isSource,isSink,eligible,"Rates (Hz) ${sampleRates.joinToString().ifEmpty{"unspecified"}}\nChannels ${channelCounts.joinToString().ifEmpty{"unspecified"}} · masks ${channelMasks.joinToString().ifEmpty{"unspecified"}}")

class Engine(val app:App) {
    val audio = app.getSystemService(AudioManager::class.java)!!
    private val handler = Handler(Looper.getMainLooper())
    private val flow = MutableStateFlow(State())
    val states = flow.asStateFlow()
    val current get() = flow.value
    val mic = Mic(this)
    val quality = AudioQualityTestEngine(this)
    private var modeHeld=false
    private var deviceHeld=false
    private var attempted=false
    private var choice=Choice.Default
    private var requestedProtocol=Protocol.Custom
    private var key=""
    private var reconnect=false
    private var deadline=0L
    private var modeAt=0L
    private var lostAt:Long?=null
    private var stream:SessionStream?=null
    private val heartbeat=object:Runnable {
        override fun run() {
            if(!current.service) return
            publish(current.timed(SystemClock.elapsedRealtime()))
            refresh()
            if(current.service) handler.postDelayed(this,1000)
        }
    }
    fun log(event:String,result:String="") = publish(current,event,result)
    private val playback=object:AudioManager.AudioPlaybackCallback(){
        override fun onPlaybackConfigChanged(configs:MutableList<AudioPlaybackConfiguration>) {
            if(current.service) log("Playback configurations",configs.joinToString { "usage=${it.audioAttributes.usage}" }.ifEmpty{"none visible"})
        }
    }
    private val recording=object:AudioManager.AudioRecordingCallback(){
        override fun onRecordingConfigChanged(configs:MutableList<AudioRecordingConfiguration>) {
            if(current.service) log("Recording configurations",configs.joinToString { "source=${it.clientAudioSource} silenced=${it.isClientSilenced}" }.ifEmpty{"none visible"})
        }
    }
    private var listed = listOf<AudioDeviceInfo>()
    private val update = Runnable { refresh() }
    private fun schedule() {
        handler.removeCallbacks(update)
        handler.postDelayed(update,180)
    }
    init {
        runCatching {
            audio.registerAudioDeviceCallback(object:AudioDeviceCallback(){
                override fun onAudioDevicesAdded(addedDevices:Array<out AudioDeviceInfo>) = schedule()
                override fun onAudioDevicesRemoved(removedDevices:Array<out AudioDeviceInfo>) = schedule()
            },handler)
            audio.addOnModeChangedListener(app.mainExecutor){ mode ->
                if(current.service) publish(current.copy(mode=mode),"Mode callback",mode.toString())
                schedule()
            }
            audio.addOnCommunicationDeviceChangedListener(app.mainExecutor){ d ->
                if(current.service) publish(current.copy(selected=d?.port(true)),"Communication callback",d?.let { kind(it.type) }?:"none")
                schedule()
            }
        }.onFailure { problem("Audio callbacks unavailable") }
        refresh()
    }
    fun publish(snapshot:State, event:String="", result:String="") {
        val s=snapshot.timed(SystemClock.elapsedRealtime())
        val prefs=app.prefs.value
        flow.value=if(event.isBlank() || (prefs[Keys.logging]=="Errors" && s.error.isBlank())) s
            else s.copy(history=(listOf(s.event(current.mode,event,result))+s.history).take(prefs[Keys.history]?:100))
    }
    fun problem(msg:String) = publish(current.copy(error=msg),"Error", "failed")
    private fun phase(p:Phase,error:String="",result:String="") =
        publish(current.copy(phase=p,error=error),p.name,result)
    private fun profiles():String = runCatching {
        if(!app.granted(BLUETOOTH_CONNECT)) return "Bluetooth permission required"
        val a=app.getSystemService(BluetoothManager::class.java)?.adapter ?: return "No adapter"
        if(!a.isEnabled) return "Bluetooth off"
        buildMap {
            put("Headset",BluetoothProfile.HEADSET)
            put("A2DP",BluetoothProfile.A2DP)
            if(Build.VERSION.SDK_INT>=33) put("LE Audio",BluetoothProfile.LE_AUDIO)
        }.entries.joinToString(" · ") { (name,id) ->
            name+" "+when(a.getProfileConnectionState(id)){
                2->"connected"; 1->"connecting"; 3->"disconnecting"; else->"disconnected"
            }
        }
    }.getOrDefault("Profile state unavailable")
    fun refresh() {
        runCatching {
            listed=audio.availableCommunicationDevices
            val ports=(audio.getDevices(AudioManager.GET_DEVICES_ALL).toList()+listed)
                .distinctBy { it.id }.map { d-> d.port(listed.any { it.id==d.id }) }
            val s=current.copy(ports=ports,mode=audio.mode,selected=audio.communicationDevice?.port(true),profiles=profiles())
            if(s!=current) publish(s,"System change")
            if(s.service) reconcile()
        }.onFailure {
            if(current.service) finish(Phase.Failed,"Audio API: ${it.javaClass.simpleName}")
            else problem("Audio discovery failed: ${it.javaClass.simpleName}")
        }
    }
    fun start(config:Preferences,strategy:Strategy=Strategy.Passive,owner:SessionStream?=null) {
        if(current.service) return
        choice=Choice.valueOf(config[Keys.mode]?:Choice.Bluetooth.name)
        requestedProtocol=Protocol.entries.firstOrNull { it.name==config[Keys.protocol] }?:Protocol.Custom
        key=config[Keys.device].orEmpty()
        reconnect=config[Keys.reconnect]?:true
        attempted=false
        stream=owner
        lostAt=null
        publish(current.copy(session=UUID.randomUUID().toString(),service=true,phase=Phase.Discovering,error="",
            started=SystemClock.elapsedRealtime(),elapsed=0,protocol=requestedProtocol.name,strategy=strategy,stream="Off",requestedMode=null,
            routeAt=0,lastTarget=null,interruption="",requested=null),"Foreground service started")
        runCatching {
            audio.registerAudioPlaybackCallback(playback,handler)
            audio.registerAudioRecordingCallback(recording,handler)
            playback.onPlaybackConfigChanged(audio.activePlaybackConfigurations.toMutableList())
            recording.onRecordingConfigChanged(audio.activeRecordingConfigurations.toMutableList())
        }.onFailure { log("Configuration visibility restricted") }
        handler.postDelayed(heartbeat,1000)
        refresh()
    }
    private fun reconcile() {
        val s=current
        val target=s.requested
        if(target==null) {
            val p=s.ports.filter { it.eligible && (requestedProtocol==Protocol.Custom || it.type==requestedProtocol.sink) && choice.accepts(it.type) && (key.isEmpty() || it.key==key) }.let { if(requestedProtocol==Protocol.Custom) it.firstOrNull() else it.singleOrNull() }
            if(p==null) {
                if(!mayWait(choice,reconnect,attempted)) finish(Phase.Unsupported,"No compatible communication device")
                else if(s.phase!=Phase.Interrupted) phase(Phase.Interrupted,"Waiting for Bluetooth")
                return
            }
            if(s.mode!=AudioManager.MODE_NORMAL) return finish(Phase.Overridden,"Audio mode already in use")
            attempted=true
            if(choice==Choice.Automatic) key=p.key
            lostAt=null
            publish(s.copy(requested=p,lastTarget=p,requestedMode=3,phase=Phase.Connecting,error=""),"Mode request","MODE_IN_COMMUNICATION")
            modeAt=SystemClock.elapsedRealtime()
            audio.mode=AudioManager.MODE_IN_COMMUNICATION
            modeHeld=true
            log("Communication device request",kind(p.type))
            deviceHeld=audio.setCommunicationDevice(listed.first { it.id==p.id })
            if(!deviceHeld) return finish(Phase.Failed,"setCommunicationDevice returned false")
            phase(Phase.Requested,result="setCommunicationDevice accepted")
            if(s.strategy!=Strategy.Passive) {
                phase(Phase.StartingStream)
                try {
                    val session=stream ?: throw UnsupportedOperationException()
                    session.start(s.strategy)
                } catch(e:Exception) {
                    return when(e) {
                        is SecurityException -> finish(Phase.PermissionDenied,"Permission denied for communication stream")
                        is UnsupportedOperationException -> finish(Phase.Unsupported,"Communication stream unsupported")
                        else -> finish(Phase.StreamFailed,"Could not start ${s.strategy.title} · ${e.javaClass.simpleName}")
                    }
                }
            }
            deadline=SystemClock.elapsedRealtime()+5000
            phase(Phase.AwaitingRoute)
            schedule()
            return
        }
        val established=s.phase==Phase.Active || s.phase==Phase.Transition
        when(outcome(listed.any { it.id==target.id },s.selected?.id==target.id && s.mode==AudioManager.MODE_IN_COMMUNICATION,
            established,SystemClock.elapsedRealtime()>=deadline)) {
            Phase.Interrupted -> {
                if(mayWait(choice,reconnect,true)) {
                    val errors=release()
                    if(errors.isNotEmpty()) return finish(Phase.Failed,errors)
                    publish(current.copy(requested=null,phase=Phase.Interrupted,error="Disconnected · waiting",
                        interruption="Device disconnected",requestedMode=null),"Disconnected")
                } else finish(Phase.Interrupted,"Device disconnected")
            }
            Phase.Overridden -> {
                val now=SystemClock.elapsedRealtime()
                val since=lostAt ?: now.also { lostAt=it; phase(Phase.Transition) }
                if(now-since<900) schedule()
                else {
                    val (end,reason)=loss(s.mode,since-modeAt)
                    finish(end,reason)
                }
            }
            Phase.Failed -> finish(Phase.Failed,"Selection or mode not confirmed within 5 seconds")
            Phase.Selected -> if(s.phase!=Phase.Active) {
                lostAt=null
                phase(Phase.Selected)
                publish(current.copy(phase=Phase.Active,routeAt=System.currentTimeMillis()),"Route active")
            }
            else -> schedule()
        }
    }
    private fun release():String {
        val issues=stream?.close().orEmpty()
        if(deviceHeld) log("Clear communication device")
        if(modeHeld) log("Release mode","MODE_NORMAL")
        val errors=issues+releaseRequests(deviceHeld,modeHeld,{audio.clearCommunicationDevice()},{audio.mode=AudioManager.MODE_NORMAL})
        deviceHeld=false
        modeHeld=false
        publish(current.copy(stream="Off",capture=null,media=null),"Cleanup",errors.joinToString().ifEmpty{"released"})
        return errors.joinToString()
    }
    fun finish(end:Phase=Phase.Idle,reason:String="") {
        quality.stop("Routing ended")
        handler.removeCallbacks(heartbeat)
        if(current.service) {
            phase(Phase.Restoring,reason)
            runCatching { audio.unregisterAudioPlaybackCallback(playback) }
            runCatching { audio.unregisterAudioRecordingCallback(recording) }
        }
        val errors=release()
        val failure=listOf(reason,errors).filter { it.isNotEmpty() }.joinToString()
        stream=null
        publish(current.timed(SystemClock.elapsedRealtime()).copy(service=false,phase=if(errors.isEmpty()) end else Phase.Failed,
            lastSession=current.session.ifEmpty { current.lastSession },interruption=failure.ifEmpty { current.interruption },
            error=failure),end.name,
            if(failure.isBlank()) "released" else "stopped")
        publish(current.copy(requested=null,session=""))
        schedule()
    }
}
