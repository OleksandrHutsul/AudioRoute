package com.oleksandrhutsul.audioroute

import android.Manifest.permission.BLUETOOTH_CONNECT
import android.annotation.SuppressLint
import android.bluetooth.*
import android.content.pm.PackageManager
import android.os.*
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.UUID

private val assigned=mapOf("110b" to "A2DP sink","111e" to "HFP","1108" to "HSP","1131" to "HSP HS",
    "1846" to "CSIS (CSIP)","184e" to "ASCS","184f" to "BASS","1850" to "PACS",
    "1851" to "Basic Audio Announcement","1852" to "Broadcast Audio Announcement",
    "1855" to "TMAS (TMAP)","1856" to "Public Broadcast Announcement","1858" to "GMAS (GMAP)")
fun serviceEvidence(ids:List<UUID>)=ids.mapNotNull {
    val value=it.toString()
    if(value.startsWith("0000") && value.endsWith("-0000-1000-8000-00805f9b34fb"))
        assigned[value.substring(4,8)] else null
}.distinct().joinToString().ifEmpty { "No recognized audio services observed" }

fun support(code:Int)=when(code) {
    BluetoothStatusCodes.FEATURE_SUPPORTED -> "Supported"
    BluetoothStatusCodes.FEATURE_NOT_SUPPORTED -> "Unsupported"
    BluetoothStatusCodes.ERROR_BLUETOOTH_NOT_ENABLED -> "Disabled"
    BluetoothStatusCodes.ERROR_MISSING_BLUETOOTH_CONNECT_PERMISSION -> "Restricted"
    else -> "Unknown ($code)"
}
data class Headset(val device:BluetoothDevice,val title:String,val evidence:String)
data class Discovery(val local:String="Not inspected",val devices:List<Headset> = emptyList(),
                     val selected:Int=0,val live:String="Not queried") {
    val peer get()=devices.getOrNull(selected)
    fun summary()=listOf(local,peer?.evidence?:"No connected audio peer visible","GATT request · $live").joinToString("\n")
}

@SuppressLint("MissingPermission")
class BluetoothCapabilityScanner(private val app:App) {
    val state=MutableStateFlow(Discovery())
    private val handler=Handler(Looper.getMainLooper())
    private val adapter get()=app.getSystemService(BluetoothManager::class.java)?.adapter
    private val proxies=mutableMapOf<Int,BluetoothProfile>()
    private var running=false
    private var gatt:BluetoothGatt?=null
    private var epoch=0
    private val timeout=Runnable { end("Timed out · capability unknown") }
    private fun update(next:Discovery) {
        state.value=next
        val e=app.engine
        if(e.current.capability!=next.summary()) e.publish(e.current.copy(capability=next.summary()),"Capability update")
    }
    private val listener=object:BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile:Int,proxy:BluetoothProfile) {
            if(!running) { runCatching { adapter?.closeProfileProxy(profile,proxy) }; return }
            proxies[profile]=proxy
            read()
        }
        override fun onServiceDisconnected(profile:Int) { proxies.remove(profile); if(running) read() }
    }
    fun open() {
        running=true
        read()
        if(!app.granted(BLUETOOTH_CONNECT)) return
        val profiles=mutableListOf(BluetoothProfile.A2DP,BluetoothProfile.HEADSET)
        if(Build.VERSION.SDK_INT>=33) profiles.add(BluetoothProfile.LE_AUDIO)
        profiles.filterNot { it in proxies }.forEach { runCatching { adapter?.getProfileProxy(app,listener,it) } }
    }
    private fun visible(block:()->String)=try { block() } catch(_:SecurityException) { "Restricted" }
        catch(_:Exception) { "Unknown" }
    fun read() {
        if(!running) return
        val a=adapter
        val pm=app.packageManager
        val framework="API ${Build.VERSION.SDK_INT} · Classic ${pm.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH)} · BLE ${pm.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)}"
        val blocked=when {
            a==null -> "No Bluetooth adapter"
            !app.granted(BLUETOOTH_CONNECT) -> "Restricted · allow Nearby devices"
            !runCatching { a.isEnabled }.getOrDefault(false) -> "Bluetooth disabled or unavailable"
            else -> null
        }
        if(a==null || blocked!=null) {
            closeGatt()
            update(Discovery("$framework\n$blocked"))
            return
        }
        val local=buildList {
            add(framework)
            if(Build.VERSION.SDK_INT>=33) {
                add("LE unicast · "+visible { support(a.isLeAudioSupported) })
                add("Broadcast source · "+visible { support(a.isLeAudioBroadcastSourceSupported) })
                add("Broadcast assistant · "+visible { support(a.isLeAudioBroadcastAssistantSupported) })
            } else add("LE profile support query requires API 33")
            add("A2DP codec inventory · restricted (privileged). Negotiated codec unknown.")
        }.joinToString("\n")
        val peers=linkedMapOf<BluetoothDevice,MutableList<String>>()
        proxies.forEach { (id,p) ->
            runCatching { p.connectedDevices }.getOrNull()?.forEach { d ->
                val row=peers.getOrPut(d){mutableListOf()}
                row+=when {
                    p is BluetoothA2dp -> "A2DP connected · playing "+visible { p.isA2dpPlaying(d).toString() }
                    p is BluetoothHeadset -> "Headset connected · SCO audio "+visible { p.isAudioConnected(d).toString() }
                    Build.VERSION.SDK_INT>=33 && p is BluetoothLeAudio -> "LE Audio connected · "+visible {
                        val group=p.getGroupId(d)
                        if(group<0) "no group reported" else "group $group · active status unknown"
                    }
                    else -> "Profile $id connected"
                }
            }
        }
        val list=peers.map { (d,rows) ->
            val cached=visible { serviceEvidence(d.uuids.orEmpty().map { it.uuid }) }
            Headset(d,visible { d.name?:"Unnamed headset" },rows.joinToString("\n")+"\nCached UUIDs · $cached")
        }
        val old=state.value
        val index=list.indexOfFirst { it.device==old.peer?.device }.coerceAtLeast(0)
        val same=old.peer?.device==list.getOrNull(index)?.device
        if(!same) closeGatt()
        update(Discovery(local,list,index,if(same) old.live else "Not queried"))
    }
    fun matchingPorts(ports:List<Port>):List<Port> {
        val peer=state.value.peer?:return emptyList()
        return runCatching {
            val address=peer.device.address
            if(address.isBlank() || address=="02:00:00:00:00:00") return emptyList()
            val ids=(app.engine.audio.getDevices(android.media.AudioManager.GET_DEVICES_ALL).toList()+
                app.engine.audio.availableCommunicationDevices).filter { it.address.equals(address,true) }.map { it.id }
            ports.filter { it.id in ids && group(it.type)=="Bluetooth" }
        }.getOrDefault(emptyList())
    }
    fun select(i:Int) {
        closeGatt()
        update(state.value.copy(selected=i,live="Not queried"))
    }
    private fun closeGatt() {
        epoch++
        handler.removeCallbacks(timeout)
        gatt?.let { runCatching { it.disconnect() }; runCatching { it.close() } }
        gatt=null
    }
    private fun end(message:String) {
        closeGatt()
        update(state.value.copy(live=message))
    }
    @Suppress("DEPRECATION")
    fun discover() {
        val d=state.value.peer?.device?:return
        closeGatt()
        val attempt=epoch
        update(state.value.copy(live="Discovering…"))
        val callback=object:BluetoothGattCallback(){
            override fun onConnectionStateChange(g:BluetoothGatt,status:Int,newState:Int) {
                handler.post {
                    if(attempt!=epoch) return@post
                    if(status!=0 || newState==BluetoothProfile.STATE_DISCONNECTED) end("Connection ended ($status)")
                    else if(newState==BluetoothProfile.STATE_CONNECTED && !runCatching { g.discoverServices() }.getOrDefault(false))
                        end("Service query rejected")
                }
            }
            override fun onServicesDiscovered(g:BluetoothGatt,status:Int) {
                handler.post {
                    if(attempt!=epoch) return@post
                    end(if(status==0) visible { serviceEvidence(g.services.map { it.uuid }) } else "Discovery error $status")
                }
            }
        }
        try {
            gatt=d.connectGatt(app,false,callback,BluetoothDevice.TRANSPORT_LE)
            if(gatt==null) end("Connection unavailable") else handler.postDelayed(timeout,15000)
        } catch(_:Exception) { end("GATT restricted or unavailable") }
    }
    fun close() {
        running=false
        closeGatt()
        proxies.toMap().forEach { (id,p)->runCatching { adapter?.closeProfileProxy(id,p) } }
        proxies.clear()
        if(state.value.live=="Discovering…") update(state.value.copy(live="Cancelled"))
    }
}
