package com.oleksandrhutsul.audioroute

import android.graphics.*
import android.os.Looper
import android.content.Intent
import android.app.Service
import androidx.activity.compose.setContent
import androidx.datastore.preferences.core.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.json.JSONObject
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.*
import java.io.File
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],qualifiers="w412dp-h915dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AndroidHostTest {
    private val app get()=RuntimeEnvironment.getApplication() as App
    @Test fun labReportSeparatesPeerData() {
        val s=State(capability="LE unicast unknown",lab="mismatch",protocol="Hybrid",probeOut=Port(9,8,"private headset",false,true,false,""))
        val report=s.report(true,"test")
        Assert.assertEquals("Hybrid",JSONObject(report).getString("protocol"))
        Assert.assertFalse(report.contains("private headset"))
        Assert.assertTrue(report.contains("mismatch"))
    }
    @Test fun serialization() {
        val s=State(mode=3,history=listOf(State().event(0,"Request","false")))
        val json=JSONObject(s.report(true,"test"))
        Assert.assertEquals(3,json.getInt("mode"))
        Assert.assertEquals("false",json.getJSONArray("events").getJSONObject(0).getString("result"))
    }
    @Test fun stopDoesNotRestart() {
        val controller=Robolectric.buildService(RouteService::class.java).create()
        Assert.assertEquals(Service.START_NOT_STICKY,controller.get().onStartCommand(Intent("STOP"),0,1))
        controller.destroy()
        Assert.assertFalse(app.engine.current.service)
        Assert.assertFalse(app.engine.current.testing)
    }
    @Test fun automaticWaitAndRelease() {
        val engine=app.engine
        engine.start(preferencesOf(Keys.mode to "Automatic"))
        Assert.assertTrue(engine.current.service)
        Assert.assertEquals(Phase.Interrupted,engine.current.phase)
        Assert.assertFalse(engine.current.testing)
        engine.finish()
        Assert.assertEquals(Phase.Idle,engine.current.phase)
        Assert.assertFalse(engine.current.service)
        Assert.assertNull(engine.current.requested)
    }
    @Test fun unsupportedRequestStops() {
        val engine=app.engine
        engine.start(preferencesOf(Keys.mode to "Bluetooth",Keys.device to "absent"))
        Assert.assertEquals(Phase.Unsupported,engine.current.phase)
        Assert.assertFalse(engine.current.service)
    }
    @Test fun persistence() {
        runBlocking {
            app.preferences.edit { it[Keys.history]=25 }
            Assert.assertEquals(25,app.preferences.data.first()[Keys.history])
            app.preferences.edit { it.clear() }
        }
    }
    @Test fun renderScreens() {
        val activity=Robolectric.buildActivity(MainActivity::class.java).setup()
        val a=activity.get()
        val view=a.window.decorView
        titles.forEach { title ->
            a.setContent { androidx.compose.runtime.key(title) { Utility(app,title) } }
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(600))
            Assert.assertTrue(view.width>0 && view.height>0)
            val bitmap=Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            val output=File("build/screens/$title.png")
            output.parentFile!!.mkdirs()
            output.outputStream().use { Assert.assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG,100,it)) }
            bitmap.recycle()
        }
        activity.pause().stop().destroy()
    }
}
