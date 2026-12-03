package app.lumen.phone

import app.lumen.phone.calls.AudioRoute
import app.lumen.phone.calls.CallAudio
import app.lumen.phone.calls.CallIds
import app.lumen.phone.calls.CallInfo
import app.lumen.phone.calls.CallPhase
import app.lumen.phone.calls.CallsState
import app.lumen.phone.calls.needsProximity
import app.lumen.phone.calls.notificationPlan
import app.lumen.phone.calls.shouldOpenCallScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CallRulesTest {

    private fun call(id: String, phase: CallPhase) = CallInfo(id, phase, null, null, incoming = false)

    @Test
    fun callWaitingGetsItsOwnNotificationBesideTheRunningCall() {
        val plan = notificationPlan(listOf(call("a", CallPhase.ACTIVE), call("b", CallPhase.RINGING)))
        assertEquals("b", plan.ringing?.id)
        assertEquals("a", plan.ongoing?.id)
        assertNull(notificationPlan(listOf(call("a", CallPhase.ENDED))).ongoing)
    }

    @Test
    fun opensScreenForCallWaitingAndWithoutFullScreen() {
        assertTrue("Anklopfen", shouldOpenCallScreen(null, CallPhase.RINGING, otherLiveCall = true, canFullScreen = true))
        assertFalse("Vollbild-Hinweis reicht", shouldOpenCallScreen(null, CallPhase.RINGING, false, true))
        assertTrue(shouldOpenCallScreen(null, CallPhase.RINGING, false, false))
        assertTrue("klingelt erst später", shouldOpenCallScreen(CallPhase.DIALING, CallPhase.RINGING, false, false))
        assertFalse("klingelt weiter", shouldOpenCallScreen(CallPhase.RINGING, CallPhase.RINGING, true, false))
        assertTrue("ausgehend", shouldOpenCallScreen(null, CallPhase.DIALING, false, true))
        assertFalse(shouldOpenCallScreen(CallPhase.DIALING, CallPhase.ACTIVE, false, false))
        assertFalse(shouldOpenCallScreen(null, CallPhase.ENDED, false, false))
    }

    @Test
    fun idsDifferAcrossProcessStarts() {
        val first = CallIds("aaaa")
        assertNotEquals(first.next(), first.next())
        assertNotEquals(CallIds("aaaa").next(), CallIds("bbbb").next())
    }

    @Test
    fun proximityOnlyOnEarpieceDuringACall() {
        val active = listOf(call("a", CallPhase.ACTIVE))
        assertTrue(needsProximity(CallsState(active)))
        assertTrue("bleibt beim Anklopfen", needsProximity(CallsState(active + call("b", CallPhase.RINGING))))
        assertFalse(needsProximity(CallsState(active, CallAudio(route = AudioRoute.SPEAKER))))
        assertFalse(needsProximity(CallsState(listOf(call("a", CallPhase.ENDED)))))
        assertFalse(needsProximity(CallsState()))
    }
}
