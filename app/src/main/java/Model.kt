package com.oleksandrhutsul.audioroute

import android.media.AudioDeviceInfo.*
import android.content.Context
import androidx.datastore.preferences.preferencesDataStore
import androidx.datastore.preferences.core.*

val Context.preferences by preferencesDataStore("settings")
object Keys {
    val theme = stringPreferencesKey("theme")
    val device = stringPreferencesKey("device")
    val mode = stringPreferencesKey("mode")
    val reconnect = booleanPreferencesKey("reconnect")
    val history = intPreferencesKey("history")
    val logging = stringPreferencesKey("logging")
}
enum class Phase {
    Idle, Discovering, Connecting, Requested, Selected, Verified, Active,
    Interrupted, Overridden, Unsupported, Failed, Restoring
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
    val history:List<Event> = emptyList()
)
data class Event(val time:Long,val type:String,val before:Int,val stateMode:Int,val request:String?,
                 val selected:String?,val verified:String?,val result:String,val error:String,val session:String) {
    fun fields() = linkedMapOf("timestampMs" to time,"event" to type,"previousMode" to before,
        "mode" to stateMode,"requested" to request,"selected" to selected,"verified" to verified,
        "result" to result,"error" to error,"session" to session)
}
fun State.event(previous:Int, type:String, result:String) =
    Event(System.currentTimeMillis(),type,previous,mode,requested?.let { kind(it.type) },
        selected?.let { kind(it.type) },actual?.let { kind(it.type) },result,error,session)
fun releaseRequests(device:Boolean, mode:Boolean, clear:()->Unit, normal:()->Unit):List<String> =
    buildList {
        if(device) runCatching(clear).onFailure { add("Device release failed") }
        if(mode) runCatching(normal).onFailure { add("Mode release failed") }
    }
