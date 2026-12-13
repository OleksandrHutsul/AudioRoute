package com.oleksandrhutsul.audioroute

import android.media.AudioDeviceInfo.*
import androidx.datastore.preferences.core.*

enum class Protocol(val title:String,val output:Int?,val input:Int?,val sink:Int?) {
    System("System default",null,null,null),
    Fidelity("High fidelity · A2DP",TYPE_BLUETOOTH_A2DP,null,null),
    Voice("Voice priority · SCO",TYPE_BLUETOOTH_SCO,TYPE_BLUETOOTH_SCO,TYPE_BLUETOOTH_SCO),
    LE("LE Audio",TYPE_BLE_HEADSET,TYPE_BLE_HEADSET,TYPE_BLE_HEADSET),
    Hybrid("Hybrid · A2DP + SCO",TYPE_BLUETOOTH_A2DP,TYPE_BLUETOOTH_SCO,TYPE_BLUETOOTH_SCO),
    Custom("Custom experiment",null,null,null)
}
enum class Trial(val title:String,val mic:Boolean=false) {
    Switch("Switch output · silent"),Left("Left"),Right("Right"),Stereo("Alternate L/R"),Sweep("Sweep"),Replay("Record & replay",true),
    Duplex("Stereo + microphone",true),Stability("60 s route monitor")
}
data class Plan(val protocol:Protocol,val output:Port?,val input:Port?,val sink:Port?) {
    fun problem(mic:Boolean):String? = when {
        output==null -> "Select an available output"
        protocol==Protocol.Fidelity && mic -> "A2DP has no microphone. Select Hybrid or Custom explicitly."
        mic && input==null -> "No matching input. Check again after communication starts."
        else -> null
    }
    fun communicationIssue()=when {
        protocol.sink==null -> "Own streams only · no communication request"
        sink==null -> "Matching communication sink unavailable"
        protocol==Protocol.Hybrid && output==null -> "Missing A2DP output"
        else -> null
    }
    fun describe()="${protocol.name} · output ${output?.let { kind(it.type) }?:"unavailable"} · input ${input?.let { kind(it.type) }?:"none"}"
}
fun resolve(protocol:Protocol,ports:List<Port>,outKey:String="",inKey:String="",sinkKey:String=""):Plan {
    fun choose(items:List<Port>,key:String):Port? =
        if(key.isBlank()) items.singleOrNull() else items.singleOrNull { it.key==key }
    val outs=ports.filter { it.output && (protocol.output==null || protocol.output==it.type) }
    val ins=ports.filter { it.input && (protocol.input==null || protocol.input==it.type) }
    val sink=choose(ports.filter { it.eligible && it.type==protocol.sink },sinkKey)
    return Plan(protocol,if(protocol==Protocol.System) null else choose(outs,outKey),
        if(protocol in listOf(Protocol.System,Protocol.Fidelity)) null else choose(ins,inKey),sink)
}
fun Preferences.requestedProtocol()=Protocol.entries.firstOrNull { it.name==this[Keys.protocol] }?:Protocol.Voice
fun preferredStrategy(prefs:Preferences)=Strategy.entries.firstOrNull { it.name==prefs[Keys.strategy] }?:Strategy.Passive
fun Preferences.plan(ports:List<Port>)=resolve(requestedProtocol(),ports,this[Keys.output].orEmpty(),
    this[Keys.input].orEmpty(),this[Keys.device].orEmpty())
fun App.chooseProtocol(p:Protocol,peerPorts:List<Port>?=null) {
    val plan=resolve(p,peerPorts.orEmpty())
    save {
        it[Keys.protocol]=p.name
        it[Keys.mode]=(if(p.sink==null) Choice.Default else Choice.Bluetooth).name
        it[Keys.device]=plan.sink?.key?:if(peerPorts!=null && p.sink!=null)"unmatched" else ""
        it[Keys.input]=plan.input?.key?:if(peerPorts!=null && p.input!=null)"unmatched" else ""
        it[Keys.output]=plan.output?.key.orEmpty()
    }
}
fun verifyPort(request:Int,actual:Int?)=when(actual) {
    null -> "pending"
    request -> "matched"
    else -> "mismatch"
}
