package com.oleksandrhutsul.audioroute

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.datastore.preferences.core.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.junit.*
import org.junit.runner.RunWith
import org.json.JSONObject

@RunWith(AndroidJUnit4::class)
class DeviceTest {
    private val app=InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as App
    @Test fun settingsRoundTrip() = runBlocking {
        val key=stringPreferencesKey("test-only")
        try {
            app.preferences.edit { it[key]="Light" }
            Assert.assertEquals("Light",app.preferences.data.first()[key])
        } finally { app.preferences.edit { it.remove(key) } }
        Unit
    }
    @Test fun discoverAndExport() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            app.engine.refresh()
            val s=app.engine.current
            Assert.assertTrue(s.ports.isNotEmpty())
            Assert.assertFalse(s.testing)
            Assert.assertEquals(s.mode,JSONObject(s.report(true,"")).getInt("mode"))
        }
    }
}
