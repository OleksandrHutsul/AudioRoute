package com.oleksandrhutsul.audioroute

import android.os.Build
import org.json.*

fun State.report(json:Boolean, permissions:String):String {
    val snapshot=linkedMapOf<String,Any?>(
        "model" to Build.MODEL,"android" to Build.VERSION.RELEASE,"api" to Build.VERSION.SDK_INT,
        "version" to BuildConfig.VERSION_NAME,"mode" to mode,"service" to service,"phase" to phase.name,
        "profiles" to profiles,"permissions" to permissions,"lastVerificationMs" to verifiedAt,
        "requested" to requested?.let { kind(it.type) },"selected" to selected?.let { kind(it.type) },
        "ownInput" to actual?.let { kind(it.type) },"thirdPartyInput" to "Unknown · verify with ADB",
        "capture" to format,"error" to error)
    val devices=ports.map { p-> mapOf("type" to kind(p.type),"input" to p.input,"output" to p.output,
        "communication" to p.eligible,"advertised" to p.formats) }
    if(!json) return listOf(snapshot.entries.joinToString("\n"),"Devices",devices.joinToString("\n"),
        "Events (newest first)",history.joinToString("\n"){ it.fields().toString() }).joinToString("\n")
    fun obj(fields:Map<String,Any?>) = JSONObject().apply { fields.forEach { (k,v)->put(k,v?:JSONObject.NULL) } }
    return obj(snapshot).put("devices",JSONArray(devices.map { obj(it) }))
        .put("events",JSONArray(history.map { obj(it.fields()) })).toString(2)
}
