package com.oleksandrhutsul.audioroute

import android.content.Intent
import android.media.AudioManager
import androidx.datastore.preferences.core.preferencesOf
import kotlinx.coroutines.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.Config

class ModeTest {
    @Test fun samsungTimelineIsOnlySuspected() {
        assertEquals(Phase.SuspectedTimeout,loss(0,6005).first)
        assertEquals(Phase.ModeLost,loss(0,12000).first)
        assertEquals(Phase.ModeLost,loss(AudioManager.MODE_IN_CALL,6005).first)
        assertEquals(Phase.Interrupted,loss(3,6005).first)
    }
    @Test fun elapsedStopsAtTermination() {
        val s=State(service=true,started=3000).timed(9005)
        assertEquals(6005L,s.elapsed)
        assertEquals(6005L,s.copy(service=false).timed(60000).elapsed)
    }
    @Test fun passiveIsDefault() = assertEquals(Strategy.Passive,State().strategy)
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34])
class PersistenceTest {
    private val app get()=RuntimeEnvironment.getApplication() as App
    @Test fun recordingRequiresExplicitConsentEvenWithPermission() {
        Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.RECORD_AUDIO)
        val c=Robolectric.buildService(RouteService::class.java).create()
        c.get().onStartCommand(Intent().putExtra("strategy","Recording").putExtra("mode","Automatic"),0,1)
        assertEquals(Phase.PermissionDenied,app.engine.current.phase)
        assertFalse(app.engine.current.service)
        c.destroy()
    }
    @Test fun failureRetainsRedactedEndpointAndSession() {
        val e=app.engine
        e.start(preferencesOf(Keys.mode to "Automatic"),Strategy.Playback)
        val session=e.current.session
        val p=Port(9,7,"private name",false,true,true,"")
        e.publish(e.current.copy(requested=p,lastTarget=p))
        e.finish(Phase.SuspectedTimeout,"Check activity")
        val data=JSONObject(e.current.report(true,""))
        assertTrue(session.isNotBlank())
        assertEquals(session,data.getString("session"))
        assertEquals("Playback",data.getString("strategy"))
        assertEquals("SCO",data.getString("lastRequested"))
        assertFalse(data.toString().contains("private name"))
        assertFalse(e.current.service)
        assertTrue(e.current.history.any { it.type=="Cleanup" })
    }
    @Test fun serviceSurvivesActivityStopAndReleasesOnDestroy() {
        val activity=Robolectric.buildActivity(MainActivity::class.java).setup()
        val c=Robolectric.buildService(RouteService::class.java).create()
        c.get().onStartCommand(Intent().putExtra("strategy","Passive").putExtra("mode","Automatic"),0,1)
        activity.pause().stop().destroy()
        assertTrue(app.engine.current.service)
        c.destroy()
        assertFalse(app.engine.current.service)
        assertEquals(Phase.Interrupted,app.engine.current.phase)
    }
    @Test fun captureIsReleasedOnStop() {
        Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.RECORD_AUDIO)
        val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main)
        val stream=SessionStream(app.engine,scope)
        try {
            stream.start(Strategy.Recording)
            assertTrue(app.engine.current.stream.startsWith("AudioRecord"))
            stream.close()
            assertEquals("AudioRecord stopped",app.engine.current.stream)
            assertNull(app.engine.current.capture)
        } finally { scope.cancel(); stream.close() }
    }
    @Test fun playbackStartsAndClosesIdempotently() {
        val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main)
        val stream=SessionStream(app.engine,scope)
        try {
            stream.start(Strategy.Playback)
            assertTrue(app.engine.current.stream.startsWith("AudioTrack"))
            assertNull(app.engine.current.capture)
            stream.close()
            assertEquals("AudioTrack stopped",app.engine.current.stream)
            assertTrue(stream.close().isEmpty())
        } finally { scope.cancel(); stream.close() }
    }
}
