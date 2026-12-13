package com.oleksandrhutsul.audioroute

import android.bluetooth.BluetoothStatusCodes
import android.media.AudioDeviceInfo.*
import androidx.datastore.preferences.core.*
import org.junit.Assert.*
import org.junit.Test
import java.util.UUID

class ProtocolTest {
    private val a=Port(11,TYPE_BLUETOOTH_A2DP,"one",false,true,false,"")
    private val h=Port(12,TYPE_BLUETOOTH_SCO,"one",false,true,true,"")
    private val mic=h.copy(id=13,input=true,output=false,eligible=false)
    private val le=h.copy(id=14,type=TYPE_BLE_HEADSET)
    private val ports=listOf(a,h,mic,le)
    @Test fun hybridRequiresBothRoles() {
        val p=resolve(Protocol.Hybrid,ports)
        assertEquals(a,p.output)
        assertEquals(h,p.sink)
        assertEquals(mic,p.input)
        assertNull(p.problem(true))
        assertNotNull(resolve(Protocol.Hybrid,listOf(h,mic)).communicationIssue())
    }
    @Test fun leProfileIsNotAnInput() {
        assertNull(resolve(Protocol.LE,ports).problem(false))
        assertNotNull(resolve(Protocol.LE,ports).problem(true))
        assertNotNull(resolve(Protocol.LE,listOf(h)).communicationIssue())
    }
    @Test fun classicMediaCannotCapture() = assertNotNull(resolve(Protocol.Fidelity,ports).problem(true))
    @Test fun noSilentReplacement() {
        assertNull(resolve(Protocol.Voice,ports,sinkKey="missing").sink)
        assertNull(resolve(Protocol.Voice,ports+h.copy(id=18)).sink)
        assertNull(resolve(Protocol.System,ports).output)
        assertNull(resolve(Protocol.Fidelity,listOf(le)).output)
    }
    @Test fun savedProtocolAndStrategy() {
        val p=preferencesOf(Keys.protocol to "Hybrid",Keys.strategy to "Playback",Keys.input to mic.key)
        assertEquals(Strategy.Playback,preferredStrategy(p))
        assertEquals(mic,p.plan(ports).input)
        assertEquals(Strategy.Passive,preferredStrategy(emptyPreferences()))
    }
    @Test fun permissionIsNotLackOfHardware() {
        assertEquals("Restricted",support(BluetoothStatusCodes.ERROR_MISSING_BLUETOOTH_CONNECT_PERMISSION))
        assertEquals("Disabled",support(BluetoothStatusCodes.ERROR_BLUETOOTH_NOT_ENABLED))
        assertEquals("Supported",support(BluetoothStatusCodes.FEATURE_SUPPORTED))
    }
    @Test fun onlyAssignedUuidCounts() {
        val suffix="-0000-1000-8000-00805f9b34fb"
        assertEquals("PACS, ASCS",serviceEvidence(listOf("00001850","0000184e","ffff1850").map { UUID.fromString(it+suffix) }))
    }
    @Test fun mismatchNeverMatches() {
        assertEquals("pending",verifyPort(7,null))
        assertEquals("mismatch",verifyPort(7,8))
        assertEquals("matched",verifyPort(7,7))
    }
    @Test fun toneIsolationAndSilentSwitch() {
        for(i in 0..3000) {
            assertEquals(0,sample(Trial.Left,i,1).toInt())
            assertEquals(0,sample(Trial.Right,i,0).toInt())
            assertEquals(0,sample(Trial.Switch,i,0).toInt())
        }
        assertTrue((0..100).any { sample(Trial.Stereo,it,0).toInt()!=0 })
        assertTrue((0..100).any { sample(Trial.Stereo,RATE+it,1).toInt()!=0 })
    }
}
