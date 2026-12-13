package com.oleksandrhutsul.audioroute

import android.Manifest.permission.*
import android.content.*
import android.os.Build
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*

@Composable fun Diagnostics(app:App,s:State) {
    val context=LocalContext.current
    val engine=app.engine
    val inputs=s.ports.filter { it.input }
    var requested by remember { mutableStateOf<Port?>(null) }
    val micPermission=rememberLauncherForActivityResult(RequestPermission()) {
        if(it) engine.mic.start(requested) else engine.problem("Microphone permission denied")
    }
    DisposableEffect(Unit){ onDispose { engine.mic.stop() } }
    val permissions=buildList {
        add("Microphone ${app.granted(RECORD_AUDIO)}")
        add("Nearby devices ${app.granted(BLUETOOTH_CONNECT)}")
        if(Build.VERSION.SDK_INT>=33) add("Notifications ${app.granted(POST_NOTIFICATIONS)}")
    }.joinToString(" · ")
    fun save(uri:Uri?,json:Boolean) {
        if(uri==null) return
        val report=s.report(json,permissions)
        app.scope.launch {
            runCatching { withContext(Dispatchers.IO){
                checkNotNull(app.contentResolver.openOutputStream(uri,"wt")).bufferedWriter().use { it.write(report) }
            } }.onFailure { engine.problem("Report write failed") }
                .onSuccess { Toast.makeText(app,"Report saved",Toast.LENGTH_SHORT).show() }
        }
    }
    val txt=rememberLauncherForActivityResult(CreateDocument("text/plain")) { save(it,false) }
    val json=rememberLauncherForActivityResult(CreateDocument("application/json")) { save(it,true) }
    Heading(if(s.testing)"Microphone in use" else "Microphone test")
    Hint("Tests AudioRoute only. Microphone permission enables a live meter. No audio is saved.")
    Pick("Preferred input",requested?.label?:"System",listOf("System")+inputs.map { it.label },!s.testing) {
        requested=inputs.getOrNull(it-1)
    }
    Line("Actual input",(s.capture?:s.actual)?.label?:"Unverified")
    if(s.testing) {
        LinearProgressIndicator(progress={s.level},modifier=Modifier.fillMaxWidth().height(8.dp))
        Hint(s.format)
        Line("Requested",s.preferred)
        if(requested!=null && s.actual!=null && requested?.id!=s.actual.id)
            Text("Android selected a different input",color=MaterialTheme.colorScheme.error)
    }
    Button(enabled=!(s.service && s.strategy==Strategy.Recording),onClick={
        if(s.testing) engine.mic.stop()
        else if(app.granted(RECORD_AUDIO)) engine.mic.start(requested)
        else micPermission.launch(RECORD_AUDIO)
    },modifier=Modifier.fillMaxWidth()){Text(if(s.testing)"Stop test" else "Run microphone test")}
    Heading("System")
    SessionDetails(s)
    Hint("Other apps’ microphones are unknown. Verify by UID with ADB.")
    Line("Mode",modeName(s.mode))
    Line("Communication",s.selected?.label?:"None")
    Line("Service",if(s.service)"Running · ${s.phase}" else "Stopped")
    Hint(s.profiles)
    Expand("Capabilities and access") {
        Text(s.capability)
        Hint("Android controls LE pairing, codec negotiation and connection policy. ADB reports are opt-in via Watch-Route.ps1. No privileged switches.")
    }
    Expand("Gaming comparison") {
        Text("1. Match the headset and ports in Protocol Lab. Capture a game baseline with routing off.\n2. Select Voice, LE or Hybrid and Playback-assisted. Start on Dashboard.\n3. Run Stereo + microphone in Protocol Lab. Stop the test before switching apps.\n4. Open PUBG or another game, enable voice, and collect ADB snapshots while speaking.\n5. Export JSON here. Compare active game UID input AND output with baseline. Verify stereo by listening.")
    }
    Expand("Ports and permissions") {
        Text("${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} · API ${Build.VERSION.SDK_INT}")
        Hint(permissions)
        listOf("Communication" to s.ports.filter { it.eligible },"Inputs" to inputs,"Outputs" to s.ports.filter { it.output }).forEach { (name,list)->
            Heading(name)
            Text(list.joinToString("\n"){ it.label }.ifBlank{"None"})
        }
    }
    Expand("Test another app") {
        Text("1. Connect your headset and stop the mic test.\n2. Choose the protocol in Routing and on Dashboard and start routing.\n3. Switch to PUBG MOBILE, ChatGPT, Discord, Telegram or WhatsApp.\n4. Activate voice chat and collect ADB while speaking.\n5. Return here, review events and export. Repeat without routing.")
        Hint("External microphone unknown. Compare the active UID and input via ADB.")
    }
    OutlinedButton(onClick={engine.refresh();engine.publish(engine.current,"Manual refresh")}) {Text("Refresh diagnostics")}
    HorizontalDivider()
    Expand("Routing events (${s.history.size})") {
        s.history.forEach {
            Text("${clock(it.time)} · ${it.type}")
            Hint("${it.strategy} +${it.durationMs} ms · ${modeName(it.before)} → ${modeName(it.stateMode)} · ${it.request?:"—"} → ${it.selected?:"—"} · mic ${it.verified?:"—"} ${it.result} ${it.error}")
        }
    }
    Heading("Export")
    Hint("Reports omit device names, hardware addresses and persistent identifiers.")
    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick={txt.launch("AudioRoute.txt")}){Text("Save text")}
        OutlinedButton(onClick={json.launch("AudioRoute.json")}){Text("Save JSON")}
    }
    Row {
        TextButton(onClick={
            app.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("AudioRoute",s.report(false,permissions)))
        }){Text("Copy report")}
        TextButton(onClick={
            runCatching { context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT,s.report(false,permissions)),null)) }.onFailure { engine.problem("Sharing failed") }
        }){Text("Share text")}
    }
    TextButton(onClick={engine.publish(s.copy(history=emptyList(),verifiedAt=0,lab=""))}){Text("Clear history")}
}

@Composable fun SessionDetails(s:State) {
    Line(if(s.service)"Strategy" else "Last strategy",s.strategy.title)
    Line("Requested mode",s.requestedMode?.let { modeName(it) }?:"None")
    Line("Stream",s.stream)
    Line("Duration","${s.elapsed/1000} s")
    Line("Route verified",clock(s.routeAt))
    if(s.interruption.isNotEmpty() && s.interruption!=s.error) Hint("Last interruption · ${s.interruption}")
}
