package com.oleksandrhutsul.audioroute

import org.junit.Assert.*
import org.junit.Test
import android.media.AudioDeviceInfo.*

class RoutingTest {
    @Test fun profiles() {
        assertTrue(Choice.Bluetooth.accepts(TYPE_BLUETOOTH_SCO))
        assertTrue(Choice.Automatic.accepts(TYPE_BLE_HEADSET))
        assertFalse(Choice.Bluetooth.accepts(TYPE_BLUETOOTH_A2DP))
        assertTrue(Choice.Cable.accepts(TYPE_USB_HEADSET))
        assertTrue(Choice.Cable.accepts(TYPE_WIRED_HEADSET))
        assertTrue(Choice.Phone.accepts(TYPE_BUILTIN_EARPIECE))
    }
    @Test fun permissions() {
        assertTrue(allowed(31,false,false,Choice.Phone))
        assertFalse(allowed(33,false,true,Choice.Bluetooth))
        assertFalse(allowed(37,true,false,Choice.Automatic))
        assertTrue(allowed(37,true,true,Choice.Automatic))
    }
    @Test fun pendingIsNotVerified() {
        assertEquals(Phase.Requested,outcome(true,false,false,false))
        assertEquals(Phase.Selected,outcome(true,true,false,false))
        assertNull(State(phase=Phase.Active).actual)
    }
    @Test fun timeout() = assertEquals(Phase.Failed,outcome(true,false,false,true))
    @Test fun override() = assertEquals(Phase.Overridden,outcome(true,false,true,false))
    @Test fun disconnect() = assertEquals(Phase.Interrupted,outcome(false,false,true,true))
    @Test fun reconnect() {
        assertTrue(mayWait(Choice.Automatic,true,true))
        assertTrue(mayWait(Choice.Automatic,false,false))
        assertFalse(mayWait(Choice.Automatic,false,true))
        assertFalse(mayWait(Choice.Bluetooth,true,true))
    }
    @Test fun cleanupAfterException() {
        var dropped=false
        val failures=releaseRequests(true,true,{error("failed")},{dropped=true})
        assertTrue(dropped)
        assertEquals(1,failures.size)
        assertTrue(releaseRequests(false,false,{fail()},{fail()}).isEmpty())
    }
    @Test fun eventRedaction() {
        val port=Port(777,TYPE_BLUETOOTH_SCO,"Private",true,false,false,"")
        val data=State(actual=port,selected=port).event(3,"Verified","ok").fields()
        assertFalse(data.toString().contains("Private"))
        assertEquals("SCO",data["verified"])
    }
}
