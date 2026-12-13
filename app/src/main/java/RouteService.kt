package com.oleksandrhutsul.audioroute

import android.app.*
import android.content.Intent
import android.os.Build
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
            .setContentTitle("AudioRoute · communication").setContentText(message)
            .setOngoing(true).setOnlyAlertOnce(true).setContentIntent(content)
            .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(Notification.Action.Builder(null as android.graphics.drawable.Icon?,"Stop",stop).build()).build()
    }
    private var started=false
    override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int {
        if(intent?.action=="STOP" || intent==null) {
            if(engine.current.service) engine.finish()
            stopSelf()
        } else if(!started) {
            started=true
            runCatching {
                manager.createNotificationChannel(NotificationChannel("routing","Routing sessions",NotificationManager.IMPORTANCE_LOW))
                startForeground(21,notification("Discovering devices"))
                check(manager.areNotificationsEnabled() && manager.getNotificationChannel("routing").importance>0)
                engine.start(preferencesOf(Keys.mode to intent.getStringExtra("mode").orEmpty(),
                    Keys.device to intent.getStringExtra("key").orEmpty(),
                    Keys.reconnect to intent.getBooleanExtra("retry",true)))
                scope.launch {
                    engine.states.map { if(it.service) "${it.phase} · ${it.requested?.let { p->kind(p.type) }?:"Waiting"}" else null }
                        .distinctUntilChanged().collect { message ->
                            if(message==null) stopSelf()
                            else runCatching { manager.notify(21,notification(message)) }.onFailure {
                                engine.finish(Phase.Failed,"Notification unavailable")
                            }
                        }
                }
            }.onFailure {
                engine.finish(Phase.Failed,"Service unavailable · check notifications (${it.javaClass.simpleName})")
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }
    override fun onDestroy() {
        scope.cancel()
        if(engine.current.service) engine.finish()
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }
    override fun onBind(intent:Intent?)=null
}
