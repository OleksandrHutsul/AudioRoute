package com.oleksandrhutsul.audioroute

import android.os.Build
import org.json.*

fun State.report(json:Boolean, permissions:String):String {
    val snapshot=linkedMapOf<String,Any?>(
        "capabilities" to capability,"protocol" to protocol,"lab" to lab,
        "probeIn" to probeIn?.let { kind(it.type) },"probeOut" to probeOut?.let { kind(it.type) },
        "serviceOutput" to media?.let { kind(it.type) },"codec" to "Not observable from PCM",
        "model" to Build.MODEL,"android" to Build.VERSION.RELEASE,"api" to Build.VERSION.SDK_INT,
        "strategy" to strategy.name,"elapsedMs" to elapsed,"stream" to stream,"lastInterruption" to interruption,
        "routeVerifiedAtMs" to routeAt,"requestedMode" to requestedMode,"session" to session.ifEmpty { lastSession },
        "lastRequested" to lastTarget?.let { kind(it.type) },
        "version" to BuildConfig.VERSION_NAME,"mode" to mode,"service" to service,"phase" to phase.name,
        "profiles" to profiles,"permissions" to permissions,"lastVerificationMs" to verifiedAt,
        "requested" to requested?.let { kind(it.type) },"selected" to selected?.let { kind(it.type) },
        "ownInput" to (capture?:actual)?.let { kind(it.type) },"thirdPartyInput" to "Unknown · verify with ADB",
        "capture" to format,"error" to error)
    val devices=ports.map { p-> mapOf("type" to kind(p.type),"input" to p.input,"output" to p.output,
        "communication" to p.eligible,"advertised" to p.formats) }
    if(!json) return listOf(snapshot.entries.joinToString("\n"),"Devices",devices.joinToString("\n"),
        "Events (newest first)",history.joinToString("\n"){ it.fields().toString() }).joinToString("\n")
    fun obj(fields:Map<String,Any?>) = JSONObject().apply { fields.forEach { (k,v)->put(k,v?:JSONObject.NULL) } }
    return obj(snapshot).put("devices",JSONArray(devices.map { obj(it) }))
        .put("events",JSONArray(history.map { obj(it.fields()) })).toString(2)
}
