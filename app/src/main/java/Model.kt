package com.oleksandrhutsul.audioroute

import android.media.AudioDeviceInfo.*
import android.content.Context
import androidx.datastore.preferences.preferencesDataStore
import androidx.datastore.preferences.core.*

val Context.preferences by preferencesDataStore("settings")
object Keys {
    val protocol = stringPreferencesKey("protocol")
    val strategy = stringPreferencesKey("strategy")
    val input = stringPreferencesKey("labInput")
    val output = stringPreferencesKey("labOutput")
    val theme = stringPreferencesKey("theme")
    val device = stringPreferencesKey("device")
    val mode = stringPreferencesKey("mode")
    val reconnect = booleanPreferencesKey("reconnect")
    val history = intPreferencesKey("history")
    val logging = stringPreferencesKey("logging")
}
enum class Phase {
    Idle, Discovering, Connecting, Requested, Selected, Verified, Active,
    Interrupted, Overridden, Unsupported, Failed, Restoring, StartingStream, AwaitingRoute, Transition,
    ModeLost, SuspectedTimeout, StreamFailed, PermissionDenied, Stopped
}
enum class Choice { Default, Bluetooth, Phone, Cable, Automatic }
fun group(type:Int) = when(type) {
    TYPE_BLUETOOTH_SCO, TYPE_BLUETOOTH_A2DP, TYPE_BLE_HEADSET, TYPE_BLE_SPEAKER, TYPE_BLE_BROADCAST -> "Bluetooth"
    TYPE_BUILTIN_MIC, TYPE_BUILTIN_SPEAKER, TYPE_BUILTIN_EARPIECE, TYPE_BUILTIN_SPEAKER_SAFE -> "Phone"
    TYPE_USB_DEVICE, TYPE_USB_HEADSET, TYPE_USB_ACCESSORY -> "USB"
    TYPE_WIRED_HEADSET, TYPE_WIRED_HEADPHONES, TYPE_LINE_ANALOG -> "Wired"
    else -> "Other"
}
fun kind(t:Int) = when(t) {
    TYPE_BLUETOOTH_SCO -> "SCO"
    TYPE_BLUETOOTH_A2DP -> "A2DP"
    TYPE_BLE_HEADSET -> "LE headset"
    TYPE_BUILTIN_MIC -> "Phone mic"
    TYPE_BUILTIN_SPEAKER -> "Speaker"
    TYPE_BUILTIN_EARPIECE -> "Earpiece"
    TYPE_USB_HEADSET -> "USB headset"
    TYPE_WIRED_HEADSET -> "Wired headset"
    TYPE_WIRED_HEADPHONES -> "Headphones"
    else -> "${group(t)} · type $t"
}
fun Choice.accepts(t:Int) = when(this) {
    Choice.Bluetooth,Choice.Automatic -> t==TYPE_BLUETOOTH_SCO || t==TYPE_BLE_HEADSET
    Choice.Phone -> group(t)=="Phone"
    Choice.Cable -> group(t) in listOf("USB","Wired")
    Choice.Default -> false
}
fun outcome(present:Boolean, matches:Boolean, established:Boolean, expired:Boolean) = when {
    !present -> Phase.Interrupted
    matches -> Phase.Selected
    established -> Phase.Overridden
    expired -> Phase.Failed
    else -> Phase.Requested
}
fun mayWait(choice:Choice, reconnect:Boolean, attempted:Boolean) =
    choice==Choice.Automatic && (!attempted || reconnect)
fun allowed(api:Int, notification:Boolean, bluetooth:Boolean, choice:Choice) =
    (api<33 || notification) && (choice !in listOf(Choice.Automatic,Choice.Bluetooth) || bluetooth)

data class Port(val id:Int,val type:Int,val name:String,val input:Boolean,val output:Boolean,
                val eligible:Boolean,val formats:String) {
    val label get() = "$name · ${kind(type)}"
    val key get() = "$type:$name"
}
data class State(
    val ports:List<Port> = emptyList(), val mode:Int=0, val selected:Port?=null,
    val requested:Port?=null,val phase:Phase=Phase.Idle,val service:Boolean=false,
    val session:String="",val error:String="",val profiles:String="",
    val testing:Boolean=false,val actual:Port?=null,val preferred:String="System",
    val level:Float=0f,val format:String="",val verifiedAt:Long=0,
    val strategy:Strategy=Strategy.Passive, val stream:String="Off",
    val started:Long=0, val elapsed:Long=0, val routeAt:Long=0,
    val interruption:String="", val lastTarget:Port?=null, val lastSession:String="",
    val requestedMode:Int?=null, val capture:Port?=null,
    val capability:String="Not inspected", val protocol:String="System", val lab:String="",
    val media:Port?=null, val probeIn:Port?=null, val probeOut:Port?=null, val probing:Boolean=false,
    val history:List<Event> = emptyList()
)
data class Event(val time:Long,val type:String,val before:Int,val stateMode:Int,val request:String?,
                 val selected:String?,val verified:String?,val result:String,val error:String,val session:String,val strategy:String,val durationMs:Long,val stream:String) {
    fun fields() = linkedMapOf("strategy" to strategy,"elapsedMs" to durationMs,"stream" to stream,"timestampMs" to time,"event" to type,"previousMode" to before,
        "mode" to stateMode,"requested" to request,"selected" to selected,"verified" to verified,
        "result" to result,"error" to error,"session" to session)
}
fun State.event(previous:Int, type:String, result:String) =
    Event(System.currentTimeMillis(),type,previous,mode,requested?.let { kind(it.type) },
        selected?.let { kind(it.type) },(capture?:actual)?.let { kind(it.type) },result,error,session,strategy.name,elapsed,stream)
fun releaseRequests(device:Boolean, mode:Boolean, clear:()->Unit, normal:()->Unit):List<String> =
    buildList {
        if(device) runCatching(clear).onFailure { add("Device release failed") }
        if(mode) runCatching(normal).onFailure { add("Mode release failed") }
    }

enum class Strategy(val title:String) {
    Passive("Passive"), Playback("Playback-assisted"), Recording("Recording-assisted")
}

// Timing is evidence for a hypothesis, never an identity for the owner.
fun loss(mode:Int, age:Long):Pair<Phase,String> = when {
    mode==0 && age in 5000L..8000L -> Phase.SuspectedTimeout to
        "Android returned to Normal near 6 s. Possible inactive communication stream. Confirm via ADB."
    mode==0 -> Phase.ModeLost to "Android returned to Normal. Mode ownership no longer evident."
    mode!=3 -> Phase.ModeLost to "System mode changed to $mode. A call or another client may have priority."
    else -> Phase.Interrupted to "Communication endpoint changed. Owner unknown."
}
fun State.timed(now:Long) = if(service) copy(elapsed=(now-started).coerceAtLeast(0)) else this
