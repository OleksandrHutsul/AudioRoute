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
    private var modeHeld=false
    private var deviceHeld=false
    private var attempted=false
    private var choice=Choice.Default
    private var key=""
    private var reconnect=false
    private var deadline=0L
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
            audio.addOnModeChangedListener(app.mainExecutor){ schedule() }
            audio.addOnCommunicationDeviceChangedListener(app.mainExecutor){ schedule() }
        }.onFailure { problem("Audio callbacks unavailable") }
        refresh()
    }
    fun publish(s:State, event:String="", result:String="") {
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
    fun start(config:Preferences) {
        if(current.service) return
        choice=Choice.valueOf(config[Keys.mode]?:Choice.Bluetooth.name)
        key=config[Keys.device].orEmpty()
        reconnect=config[Keys.reconnect]?:true
        attempted=false
        publish(current.copy(session=UUID.randomUUID().toString(),service=true,phase=Phase.Discovering,error=""),"Discovering")
        refresh()
    }
    private fun reconcile() {
        val s=current
        val target=s.requested
        if(target==null) {
            val p=s.ports.firstOrNull { it.eligible && choice.accepts(it.type) && (key.isEmpty() || it.key==key) }
            if(p==null) {
                if(!mayWait(choice,reconnect,attempted)) finish(Phase.Unsupported,"No compatible communication device")
                else if(s.phase!=Phase.Interrupted) phase(Phase.Interrupted,"Waiting for Bluetooth")
                return
            }
            if(s.mode!=AudioManager.MODE_NORMAL) return finish(Phase.Overridden,"Audio mode already in use")
            attempted=true
            if(choice==Choice.Automatic) key=p.key
            publish(s.copy(requested=p,phase=Phase.Connecting,error=""),"Connecting")
            audio.mode=AudioManager.MODE_IN_COMMUNICATION
            modeHeld=true
            deviceHeld=audio.setCommunicationDevice(listed.first { it.id==p.id })
            if(!deviceHeld) return finish(Phase.Failed,"setCommunicationDevice returned false")
            deadline=SystemClock.elapsedRealtime()+5000
            phase(Phase.Requested,result="setCommunicationDevice accepted")
            schedule()
            return
        }
        val established=s.phase==Phase.Active
        when(outcome(listed.any { it.id==target.id },s.selected?.id==target.id && s.mode==AudioManager.MODE_IN_COMMUNICATION,
            established,SystemClock.elapsedRealtime()>=deadline)) {
            Phase.Interrupted -> {
                if(mayWait(choice,reconnect,true)) {
                    val errors=release()
                    if(errors.isNotEmpty()) return finish(Phase.Failed,errors)
                    publish(s.copy(requested=null,phase=Phase.Interrupted,error="Disconnected · waiting"),"Disconnected")
                } else finish(Phase.Interrupted,"Device disconnected")
            }
            Phase.Overridden -> finish(Phase.Overridden,"Communication device or mode changed")
            Phase.Failed -> finish(Phase.Failed,"Selection or mode not confirmed within 5 seconds")
            Phase.Selected -> if(!established) {
                phase(Phase.Selected)
                phase(Phase.Active)
            }
            else -> schedule()
        }
    }
    private fun release():String {
        val errors=releaseRequests(deviceHeld,modeHeld,{audio.clearCommunicationDevice()},{audio.mode=AudioManager.MODE_NORMAL})
        deviceHeld=false
        modeHeld=false
        return errors.joinToString()
    }
    fun finish(end:Phase=Phase.Idle,reason:String="") {
        if(current.service) phase(Phase.Restoring,reason)
        val errors=release()
        val failure=listOf(reason,errors).filter { it.isNotEmpty() }.joinToString()
        publish(current.copy(service=false,phase=if(errors.isEmpty()) end else Phase.Failed,error=failure),end.name,
            if(failure.isBlank()) "released" else "stopped")
        publish(current.copy(requested=null,session=""))
        schedule()
    }
}
