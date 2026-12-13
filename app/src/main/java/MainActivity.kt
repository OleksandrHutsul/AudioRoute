package com.oleksandrhutsul.audioroute

import android.Manifest.permission.*
import android.content.*
import android.os.*
import android.provider.Settings
import android.widget.Toast
import androidx.activity.*
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.*
import kotlinx.coroutines.*
import java.text.DateFormat

class MainActivity:ComponentActivity() {
    private val app get()=application as App
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { Utility(app) }
    }
    override fun onResume() { super.onResume(); app.engine.refresh(); app.scanner.open() }
    override fun onStop() { app.engine.quality.stop("Activity stopped"); app.engine.mic.stop(); app.scanner.close(); super.onStop() }
}

val titles=listOf("Dashboard","Protocol Lab","Routing","Diagnostics")
fun modeName(m:Int)=when(m){0->"Normal"; 1->"Ringtone"; 2->"Call"; 3->"In communication"; else->"Mode $m"}
fun clock(t:Long)=if(t==0L) "Never" else DateFormat.getTimeInstance().format(java.util.Date(t))
fun Choice.title()=when(this){
    Choice.Default->"System default"
    Choice.Cable->"Wired or USB"
    Choice.Automatic->"Automatic Bluetooth"
    else->"$name communication"
}
@Composable fun Heading(text:String) {
    Text(text,Modifier.padding(top=16.dp,bottom=6.dp),color=MaterialTheme.colorScheme.primary,
        style=MaterialTheme.typography.titleSmall)
}
@Composable fun Hint(text:String) {
    Text(text,style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
}
@Composable fun Line(label:String,value:String) {
    Row(Modifier.fillMaxWidth().padding(vertical=6.dp),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        Text(label,Modifier.weight(1f),color=MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value,Modifier.weight(1.25f))
    }
}
@Composable fun Pick(label:String,current:String,options:List<String>,enabled:Boolean=true,select:(Int)->Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        ListItem(headlineContent={ Text(label) }, supportingContent={ Text(current) },
            trailingContent={ if(enabled) Icon(Icons.Outlined.ArrowDropDown,null) },
            modifier=Modifier.clickable(enabled=enabled){ open=true })
        DropdownMenu(open,{open=false}) {
            options.forEachIndexed { index,item ->
                DropdownMenuItem(text={ Text(item) },onClick={ open=false; select(index) })
            }
        }
    }
}
@Composable fun Expand(label:String,body:@Composable ()->Unit) {
    var open by remember { mutableStateOf(false) }
    TextButton(onClick={open=!open},modifier=Modifier.fillMaxWidth()) {
        Text(label,Modifier.weight(1f))
        Icon(if(open) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown,
            if(open)"Collapse" else "Expand")
    }
    if(open) body()
}

@Composable fun Utility(app:App, initial:String="Dashboard") {
    val context=LocalContext.current
    val engine=app.engine
    val s by engine.states.collectAsStateWithLifecycle()
    val prefs by app.prefs.collectAsStateWithLifecycle()
    val dark=when(prefs[Keys.theme]){"Light"->false;"Dark"->true;else->isSystemInDarkTheme()}
    val nav=rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val page=entry?.destination?.route?:"Dashboard"
    val plan=prefs.plan(s.ports)
    val protocol=plan.protocol
    val custom=protocol==Protocol.Custom
    val choice=if(custom) Choice.valueOf(prefs[Keys.mode]?:"Default")
        else if(protocol.sink==null) Choice.Default
        else if(prefs[Keys.mode]=="Automatic") Choice.Automatic else Choice.Bluetooth
    LaunchedEffect(s.ports,s.profiles) { app.scanner.read() }
    val key=prefs[Keys.device].orEmpty()
    val compatible=s.ports.filter { it.eligible && choice.accepts(it.type) }
    val candidate=if(!custom) plan.sink else compatible.firstOrNull { key.isEmpty() || it.key==key }
    fun setMode(c:Choice,port:Port?=null) {
        app.save { it[Keys.protocol]=Protocol.Custom.name; it[Keys.mode]=c.name; it[Keys.device]=port?.key.orEmpty() }
    }
    val experiment=preferredStrategy(prefs)
    var confirm by remember { mutableStateOf(false) }
    val strategy=if(s.service) s.strategy else experiment
    fun start() {
        if(strategy==Strategy.Recording && !app.granted(RECORD_AUDIO)) {
            engine.finish(Phase.PermissionDenied,"Microphone permission needed for recording assistance")
            return
        }
        if(!allowed(Build.VERSION.SDK_INT,app.granted(POST_NOTIFICATIONS),app.granted(BLUETOOTH_CONNECT),choice)) {
            engine.finish(Phase.PermissionDenied,"Enable routing permissions in Android settings")
            return
        }
        runCatching {
            context.startForegroundService(Intent(context,RouteService::class.java).putExtra("mode",choice.name).putExtra("protocol",protocol.name)
                .putExtra("strategy",strategy.name).putExtra("consent",strategy==Strategy.Recording)
                .putExtra("retry",prefs[Keys.reconnect]?:true).putExtra("key",candidate?.key?:key))
        }.onFailure { engine.problem("Foreground start rejected") }
    }
    val permission=rememberLauncherForActivityResult(RequestMultiplePermissions()) { engine.refresh(); app.scanner.open(); start() }
    fun requestStart() {
        val needs=buildList {
            if(strategy==Strategy.Recording && !app.granted(RECORD_AUDIO)) add(RECORD_AUDIO)
            if(Build.VERSION.SDK_INT>=33 && !app.granted(POST_NOTIFICATIONS)) add(POST_NOTIFICATIONS)
            if(choice in listOf(Choice.Automatic,Choice.Bluetooth) && !app.granted(BLUETOOTH_CONNECT)) add(BLUETOOTH_CONNECT)
        }
        if(needs.isEmpty()) start() else permission.launch(needs.toTypedArray())
    }
    val bluetooth=rememberLauncherForActivityResult(RequestPermission()) { engine.refresh() }
    fun openBluetooth() {
        runCatching { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
            .onFailure { engine.problem("Open Bluetooth settings manually") }
    }
    val icons=listOf(Icons.Outlined.Home,Icons.AutoMirrored.Outlined.List,Icons.Outlined.Settings,Icons.Outlined.Info)
    MaterialTheme(colorScheme=if(dark) dynamicDarkColorScheme(app) else dynamicLightColorScheme(app)) {
        if(confirm) AlertDialog(onDismissRequest={confirm=false},
            title={Text("Use the microphone until stopped?")},
            text={Text("Recording assistance captures and discards audio even in the background or with the screen locked. It can silence game chat. Automatic reconnect may resume capture. Stop from the notification. No audio is saved or sent.")},
            confirmButton={TextButton(onClick={confirm=false; requestStart()}) { Text("Start microphone session") }},
            dismissButton={TextButton(onClick={confirm=false}) { Text("Cancel") }})
        Scaffold(bottomBar={
            NavigationBar {
                titles.forEachIndexed { i,title ->
                    NavigationBarItem(selected=page==title,icon={ Icon(icons[i],null) },label={Text(title,maxLines=2,style=MaterialTheme.typography.labelSmall)},
                        onClick={ nav.navigate(title){ popUpTo("Dashboard"); launchSingleTop=true } })
                }
            }
        }) { padding ->
            NavHost(nav,initial,Modifier.padding(padding)) {
                titles.forEach { title -> composable(title) {
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=20.dp,vertical=12.dp),
                        verticalArrangement=Arrangement.spacedBy(5.dp)) {
                        Text(if(title=="Dashboard") context.applicationInfo.loadLabel(context.packageManager).toString() else title,style=MaterialTheme.typography.headlineSmall)
                        if(s.service && s.strategy==Strategy.Recording) FilledTonalButton(onClick={engine.finish(Phase.Stopped)}) {
                            Text(if(s.stream=="Off") "Microphone armed · Stop" else "Microphone in use · Stop")
                        }
                        if(s.error.isNotEmpty()) Text(s.error,color=MaterialTheme.colorScheme.error)
                        if(s.testing && title!="Diagnostics") FilledTonalButton(onClick={engine.mic.stop()}) { Text("Microphone in use · Stop") }
                        when(title) {
                            "Dashboard" -> {
                                val headset=listOfNotNull(s.requested,s.selected,candidate).firstOrNull { group(it.type)=="Bluetooth" }
                                    ?: s.ports.firstOrNull { group(it.type)=="Bluetooth" && it.output }
                                ListItem(leadingContent={Icon(androidx.compose.ui.res.painterResource(R.drawable.ic_headset),null)},
                                    headlineContent={ Text(headset?.name?:"No Bluetooth audio output") },
                                    supportingContent={ Text(if(headset==null)"Connect a headset in Android settings" else "Connected · ${kind(headset.type)}") })
                                HorizontalDivider()
                                Heading("Routing · ${s.phase}")
                                Line("Requested profile",protocol.title)
                                Line("Audio mode",modeName(s.mode))
                                Line("Own output",(s.probeOut?:s.media)?.label?:"Unverified")
                                Line("Radio codec","Unknown · use ADB")
                                Line(if(s.service)"Requested" else "Last request",(s.requested?:s.lastTarget)?.label?:"None")
                                Line("Selected sink",s.selected?.label?:"None")
                                Line("AudioRoute mic",(s.capture?:s.actual)?.label?:"Unverified")
                                Line("Mic verified",clock(s.verifiedAt))
                                if(s.service || s.lastSession.isNotBlank()) { Line("Duration","${s.elapsed/1000} s"); Hint(s.stream) }
                                HorizontalDivider()
                                if(!s.service) TextButton(onClick={nav.navigate("Routing")}) { Text("Change protocol and ports") }
                                Pick("Experimental strategy",strategy.title,Strategy.entries.map { it.title },!s.service) { i->app.save { it[Keys.strategy]=Strategy.entries[i].name } }
                                Hint(when(strategy) {
                                    Strategy.Passive -> "Baseline · no stream. Android may reset the mode after 6 seconds."
                                    Strategy.Playback -> "Experimental silent speech playback. No microphone or focus request. May affect media quality."
                                    Strategy.Recording -> "Continuous microphone use until stopped. Can interfere with game chat."
                                })
                                if(protocol==Protocol.Hybrid) Hint(plan.communicationIssue()?:"SCO session only. Run Stereo + microphone in Protocol Lab to test A2DP.")
                                if(protocol==Protocol.Fidelity) FilledTonalButton(onClick={nav.navigate("Protocol Lab")}) { Text("Open A2DP tests") }
                                if(candidate==null && choice!=Choice.Default)
                                    Hint(if(choice==Choice.Automatic)"Will wait for the requested communication sink" else "No matching device. Check Devices or clear your preference.")
                                Button(modifier=Modifier.fillMaxWidth().heightIn(min=52.dp),
                                    enabled=s.service || (!s.probing && (candidate!=null || choice==Choice.Automatic) && (protocol!=Protocol.Hybrid || plan.output!=null)),onClick={
                                        if(s.service) engine.finish(Phase.Stopped)
                                        else {
                                            if(strategy==Strategy.Recording) confirm=true else requestStart()
                                        }
                                    }) { Text(if(s.service)"Stop routing" else if(choice==Choice.Default)"System manages audio" else "Start ${strategy.title.lowercase()} routing") }
                                if(!app.granted(BLUETOOTH_CONNECT) && choice.accepts(android.media.AudioDeviceInfo.TYPE_BLUETOOTH_SCO))
                                    TextButton(onClick={bluetooth.launch(BLUETOOTH_CONNECT)}){Text("Allow Bluetooth profile checks")}
                                Hint("Nearby devices enables Bluetooth checks. Notifications show the ongoing service and Stop action. Communication may reduce stereo quality.")
                                Hint("Other apps’ microphones and media outputs are unknown. Verify with ADB.")
                            }
                            "Protocol Lab" -> Lab(app,s,prefs)
                            "Routing" -> {
                                ProtocolPicker(app,s,prefs)
                                Pick("Default strategy",experiment.title,Strategy.entries.map { it.title },!s.service) { i->
                                    app.save { it[Keys.strategy]=Strategy.entries[i].name }
                                }
                                if(protocol.sink!=null) {
                                    ListItem(headlineContent={Text("Wait for reconnection")},trailingContent={
                                        Switch(choice==Choice.Automatic,{ on->app.save {
                                            it[Keys.mode]=if(on) "Automatic" else "Bluetooth"
                                            it[Keys.reconnect]=on
                                        } },enabled=!s.service)
                                    })
                                }
                                Hint("Android controls negotiated profiles. These preferences affect AudioRoute only. No fallback is requested.")
                                HorizontalDivider()
                                Hint("Connected ports · input and output may appear separately")
                                if(s.ports.isEmpty()) {
                                    Heading("No audio ports reported")
                                    Hint("Check your connection, then refresh the device list.")
                                }
                                if(s.ports.none { group(it.type)=="Bluetooth" }) {
                                    OutlinedButton(onClick={openBluetooth()}) { Text("Bluetooth settings") }
                                }
                                TextButton(onClick={engine.refresh();engine.publish(engine.current,"Manual refresh")
                                    Toast.makeText(context,"Device list refreshed",Toast.LENGTH_SHORT).show()
                                }) {Text("Refresh devices")}
                                s.ports.groupBy { group(it.type) }.forEach { (category,ports) ->
                                    Heading(category)
                                    ports.forEach { p ->
                                        Expand(p.label+" · "+if(p.input)"Input" else "Output") {
                                            Text(if(p.id==s.selected?.id)"Selected communication device" else if(p.eligible)"Communication available" else "Connected only")
                                            Hint("Advertised capabilities\n${p.formats}")
                                            val c=Choice.entries.firstOrNull { it.accepts(p.type) }
                                            if(c!=null && p.eligible) FilledTonalButton(enabled=!s.service,onClick={
                                                setMode(c,p); nav.popBackStack("Dashboard",false)
                                            }) { Text("Use in Custom mode") }
                                        }
                                    }
                                    HorizontalDivider()
                                }
                                val themes=listOf("System","Light","Dark")
                                Pick("Theme",prefs[Keys.theme]?:"System",themes){ i-> app.save { it[Keys.theme]=themes[i] } }
                                if(custom) {
                                Heading("Custom communication")
                                Pick("Mode",choice.title(),Choice.entries.map { it.title() },!s.service) { setMode(Choice.entries[it]) }
                                Pick("Preferred communication device",if(key.isEmpty())"First compatible" else candidate?.label?:"Disconnected",
                                    listOf("First compatible")+compatible.map { it.label },!s.service && choice!=Choice.Default) {
                                    setMode(choice,compatible.getOrNull(it-1))
                                }
                                val retry=prefs[Keys.reconnect]?:true
                                ListItem(headlineContent={Text("Reconnect in automatic mode")},trailingContent={
                                    Switch(retry,{ v->app.save { it[Keys.reconnect]=v } },enabled=!s.service)
                                })
                                Hint("Automatic mode waits only after Start. Preferences match device type and display name.")
                                }
                                Heading("Diagnostics")
                                Pick("Logging",prefs[Keys.logging]?:"All",listOf("All","Errors")) { i->app.save { it[Keys.logging]=if(i==0)"All" else "Errors" } }
                                val sizes=listOf(25,100,250)
                                Pick("History limit",(prefs[Keys.history]?:100).toString(),sizes.map { it.toString() }) { i->
                                    app.save { it[Keys.history]=sizes[i] }
                                    engine.publish(s.copy(history=s.history.take(sizes[i])))
                                }
                                if(!app.granted(BLUETOOTH_CONNECT)) OutlinedButton(onClick={bluetooth.launch(BLUETOOTH_CONNECT)}) { Text("Allow Bluetooth profile checks") }
                                OutlinedButton(onClick={context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,app.packageName))}) { Text("Notification settings") }
                                OutlinedButton(enabled=!s.service,onClick={app.save { it.clear() }}) { Text("Reset settings") }
                                Heading("AudioRoute · ${BuildConfig.VERSION_NAME}")
                                Hint("Local only. Test samples are discarded. Events live in memory until cleared or the process exits. Only settings persist. No access to other apps’ input choices.")
                            }
                            "Diagnostics" -> Diagnostics(app,s)
                        }
                    }
                } }
            }
        }
    }
}
