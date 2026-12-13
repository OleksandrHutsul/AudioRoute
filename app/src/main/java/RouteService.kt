package com.oleksandrhutsul.audioroute

import android.app.*
import android.content.Intent
import android.os.Build
import android.content.pm.ServiceInfo
import android.Manifest.permission.RECORD_AUDIO
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import androidx.datastore.preferences.core.*

class RouteService:Service() {
    private val engine get()=(application as App).engine
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    private val manager get()=getSystemService(NotificationManager::class.java)!!
    private fun notification(message:String):Notification {
        val content=PendingIntent.getActivity(this,0,Intent(this,MainActivity::class.java),PendingIntent.FLAG_IMMUTABLE)
        val stop=PendingIntent.getService(this,1,Intent(this,RouteService::class.java).setAction("STOP"),PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this,"routing").setSmallIcon(R.drawable.ic_headset)
            .setContentTitle("${applicationInfo.loadLabel(packageManager)} · communication").setContentText(message)
            .setOngoing(true).setOnlyAlertOnce(true).setContentIntent(content)
            .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(Notification.Action.Builder(null as android.graphics.drawable.Icon?,"Stop",stop).build()).build()
    }
    private var started=false
    private val session by lazy { SessionStream(engine,scope) }
    private fun types(strategy:Strategy):Int {
        val special=if(Build.VERSION.SDK_INT>=34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        return special or when(strategy) {
            Strategy.Passive -> 0
            Strategy.Playback -> ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            Strategy.Recording -> ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        }
    }
    override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int {
        if(intent?.action=="STOP" || intent==null) {
            if(engine.current.service) engine.finish(Phase.Stopped)
            stopSelf()
        } else if(!started) {
            started=true
            runCatching {
                manager.createNotificationChannel(NotificationChannel("routing","Routing sessions",NotificationManager.IMPORTANCE_LOW))
                val strategy=Strategy.valueOf(intent.getStringExtra("strategy")?:"Passive")
                if(strategy==Strategy.Recording && (!intent.getBooleanExtra("consent",false) || !granted(RECORD_AUDIO)))
                    throw SecurityException("Microphone authorization required")
                val label=if(strategy==Strategy.Recording) "Microphone experiment" else strategy.title
                startForeground(21,notification("$label · starting"),types(strategy))
                check(manager.areNotificationsEnabled() && manager.getNotificationChannel("routing").importance>0)
                engine.mic.stop()
                engine.quality.stop("Service starting")
                engine.start(preferencesOf(Keys.mode to intent.getStringExtra("mode").orEmpty(),
                    Keys.protocol to intent.getStringExtra("protocol").orEmpty(),
                    Keys.device to intent.getStringExtra("key").orEmpty(),
                    Keys.reconnect to intent.getBooleanExtra("retry",true)),strategy,session)
                scope.launch {
                    engine.states.map { if(it.service) "$label · ${it.phase} · ${it.stream}" else null }
                        .distinctUntilChanged().collect { message ->
                            if(message==null) stopSelf()
                            else runCatching { manager.notify(21,notification(message)) }.onFailure {
                                engine.finish(Phase.Failed,"Notification unavailable")
                            }
                        }
                }
            }.onFailure {
                when(it) {
                    is SecurityException -> engine.finish(Phase.PermissionDenied,"Check microphone permission and start while AudioRoute is visible")
                    is IllegalArgumentException -> engine.finish(Phase.Unsupported,"Foreground strategy unsupported")
                    else -> engine.finish(Phase.Failed,"Service unavailable · check notifications (${it.javaClass.simpleName})")
                }
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }
    override fun onDestroy() {
        scope.cancel()
        if(engine.current.service) engine.finish(Phase.Interrupted,"Foreground service destroyed")
        if(started) {
            session.close()
            engine.publish(engine.current.copy(session=engine.current.lastSession),"Foreground service stopped")
            engine.publish(engine.current.copy(session=""))
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }
    override fun onBind(intent:Intent?)=null
}
