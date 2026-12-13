package com.oleksandrhutsul.audioroute

import android.Manifest.permission.*
import android.media.AudioManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.*

@Composable fun ProtocolPicker(app:App,s:State,prefs:Preferences) {
    val plan=prefs.plan(s.ports)
    val p=plan.protocol
    val enabled=!s.service && !s.probing
    Pick("Preferred protocol",p.title,Protocol.entries.map { it.title },enabled) {
        app.chooseProtocol(Protocol.entries[it])
    }
    Hint(when(p) {
        Protocol.System -> "Android manages audio. Select another mode to run a targeted test."
        Protocol.Fidelity -> "Media playback in Protocol Lab only. A2DP has no input."
        Protocol.Voice -> "Requests an exposed SCO communication sink. Stereo may be lost."
        Protocol.LE -> "Requires a BLE headset port. Connection policy is controlled by Android."
        Protocol.Hybrid -> "Start SCO on Dashboard, then test A2DP media and SCO capture in Protocol Lab. Only our player can request the media port."
        Protocol.Custom -> "Choose the lab ports independently. Communication mode is configured separately under Routing."
    })
    if(p==Protocol.System) return
    fun label(port:Port?,list:List<Port>)=port?.label?:if(list.isEmpty())"Unavailable" else "Select a unique port"
    @Composable fun field(name:String,port:Port?,list:List<Port>,key:Preferences.Key<String>) {
        Pick(name,label(port,list),list.map { it.label },enabled && list.isNotEmpty()) { i->
            app.save { it[key]=list[i].key }
        }
    }
    val outs=s.ports.filter { it.output && (p.output==null || p.output==it.type) }
    val ins=s.ports.filter { it.input && (p.input==null || p.input==it.type) }
    field("Lab output",plan.output,outs,Keys.output)
    if(p!=Protocol.Fidelity) field("Lab input",plan.input,ins,Keys.input)
    if(p.sink!=null) {
        field("Communication sink",plan.sink,s.ports.filter { it.eligible && p.sink==it.type },Keys.device)
        plan.communicationIssue()?.let { Hint(it) }
    }
    Hint("Saved for future sessions by type and display name. No automatic protocol fallback.")
}

@Composable fun DiscoveryPanel(app:App,s:State) {
    val scanner=app.scanner
    val d by scanner.state.collectAsState()
    val bluetooth=rememberLauncherForActivityResult(RequestPermission()) { scanner.open() }
    Heading("Bluetooth capabilities")
    if(!app.granted(BLUETOOTH_CONNECT)) {
        OutlinedButton(onClick={bluetooth.launch(BLUETOOTH_CONNECT)}) { Text("Allow nearby device inspection") }
    }
    if(d.devices.isNotEmpty()) Pick("Inspect headset",d.peer?.title?:"Choose",d.devices.map { it.title }) { scanner.select(it) }
    Hint(d.summary())
    if(d.peer!=null) {
        val matched=remember(d.peer,s.ports) { scanner.matchingPorts(s.ports) }
        val preferences by app.prefs.collectAsState()
        val p=preferences.requestedProtocol()
        val target=resolve(p,matched)
        val usable=target.output!=null && (p.sink==null || target.sink!=null) &&
            (p.input==null || target.input!=null)
        val deviceKey=stringPreferencesKey("peerPreset."+d.peer!!.title)
        val saved=preferences[deviceKey]?.let { name->Protocol.entries.firstOrNull { it.name==name } }
        if(p!=Protocol.Custom) TextButton(enabled=!s.service && !s.probing,onClick={app.save { it[deviceKey]=p.name }}) {
            Text("Save ${p.title} for this device name")
        }
        if(saved!=null) OutlinedButton(enabled=!s.service && !s.probing && (saved==Protocol.System || resolve(saved,matched).output!=null),onClick={
            app.chooseProtocol(saved,matched)
        }) { Text("Load preset · ${saved.title}") }
        if(usable) OutlinedButton(enabled=!s.service && !s.probing,onClick={app.chooseProtocol(p,matched)}) {
            Text("Use this headset for ${p.title}")
        } else Hint("Cannot match all requested ports to this headset. Choose explicit ports under Routing.")
        OutlinedButton(enabled=d.live!="Discovering…" && !s.probing,onClick={scanner.discover()}) { Text("Discover GATT services") }
        Hint("Connects to the selected peer for up to 15 seconds. Android may reuse its GATT cache. No writes.")
    }
    Expand("Protocol matrix") {
        listOf(Protocol.Fidelity,Protocol.Voice,Protocol.LE,Protocol.Hybrid).forEach { p->
            val outs=s.ports.count { it.output && it.type==p.output }
            val inputs=s.ports.count { it.input && it.type==p.input }
            val sinks=s.ports.count { it.eligible && it.type==p.sink }
            Line(p.title,"$outs out · $inputs in · $sinks communication")
        }
        Hint("Port counts are phone-wide. Profile and UUID evidence above belongs to the inspected peer. Choose matching audio ports separately. ASCS/PACS are BAP evidence. CSIS, TMAS and GMAS do not prove a live stream.")
        Hint("HSP and HFP may share the Headset profile. SCO vs eSCO, mSBC, LC3-SWB, current SBC/AAC/SSC or LC3, active LE group and Auracast reception require independent evidence. Broadcast assistant support does not establish reception.")
    }
    OutlinedButton(onClick={app.engine.refresh(); scanner.open()}) { Text("Refresh capabilities") }
}

@Composable fun Lab(app:App,s:State,prefs:Preferences) {
    val quality=app.engine.quality
    val plan=prefs.plan(s.ports)
    var switchId by remember { mutableIntStateOf(-1) }
    val others=s.ports.filter { it.output && it.id!=plan.output?.id }
    val second=others.firstOrNull { it.id==switchId }
    var trial by remember { mutableStateOf(Trial.Stereo) }
    var confirm by remember { mutableStateOf(false) }
    val permission=rememberLauncherForActivityResult(RequestPermission()) {
        if(it) quality.start(plan,trial,second) else app.engine.problem("Microphone permission denied")
    }
    DisposableEffect(Unit) { onDispose { quality.stop("Lab closed") } }
    DiscoveryPanel(app,s)
    HorizontalDivider()
    ProtocolPicker(app,s,prefs)
    Heading("Audio quality · own streams")
    Pick("Test",trial.title,Trial.entries.map { it.title },!s.probing) { trial=Trial.entries[it] }
    if(trial==Trial.Switch) Pick("Switch to",second?.label?:"Select another output",others.map { it.label },!s.probing && others.isNotEmpty()) { switchId=others[it].id }
    val problem=if(trial==Trial.Switch && second==null) "A second output is required" else plan.problem(trial.mic)
    if(problem!=null) Hint(problem)
    Hint(when(trial) {
        Trial.Switch -> "Four seconds of silence. Requests the second output at two seconds."
        Trial.Stability -> "Silent output for 60 s. Keep the lab open. Check communication persistence separately on Dashboard."
        Trial.Replay -> "Record three seconds and replay once. Lower the volume first."
        Trial.Duplex -> "Record and discard while playing alternating tones for 10 s."
        Trial.Sweep -> "200 Hz to 8 kHz in four seconds. Lower the volume first."
        else -> "Quiet 440 Hz tone for four seconds. Confirm channel separation by listening."
    })
    if(confirm) AlertDialog(onDismissRequest={confirm=false},title={Text("Use the microphone?")},
        text={Text("Local RAM only. ${if(trial==Trial.Replay)"The clip will play back once." else "Samples are discarded immediately."} This can affect game chat.")},
        confirmButton={TextButton(onClick={
            confirm=false
            if(app.granted(RECORD_AUDIO)) quality.start(plan,trial,second) else permission.launch(RECORD_AUDIO)
        }) { Text("Allow this test") }},dismissButton={TextButton(onClick={confirm=false}) { Text("Cancel") }})
    Button(modifier=Modifier.fillMaxWidth(),enabled=s.probing || problem==null && !s.testing,onClick={
        if(s.probing) quality.stop() else if(trial.mic) confirm=true else quality.start(plan,trial,second)
    }) { Text(if(s.probing)"Stop test" else "Run test") }
    if(s.probing && trial.mic) Text("Microphone test · local only",color=MaterialTheme.colorScheme.primary)
    if(s.probing) {
        Line("Actual output",s.probeOut?.label?:"Pending")
        if(trial.mic) Line("Actual input",s.probeIn?.label?:"Unverified or released")
    }
    if(s.lab.isNotBlank()) Text(s.lab,style=MaterialTheme.typography.bodyMedium)
    Hint("PCM values describe app streams. Stereo delivery and radio codec cannot be inferred. Route changes stop the test.")
    Expand("Recent results") {
        val history=s.history.filter { it.type=="Lab result" }
        if(history.isEmpty()) Hint("No retained results")
        history.forEach { Text(clock(it.time)); Hint(it.result) }
    }
}
