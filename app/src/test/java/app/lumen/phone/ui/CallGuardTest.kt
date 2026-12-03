package app.lumen.phone.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CallGuardTest {
    @Test
    fun firstCallIsNeverLocked() {
        assertFalse(buttonsMoved(null, Buttons("a", ringing = true)))
    }

    @Test
    fun endingWaitingCallLocksBriefly() {
        assertTrue(buttonsMoved(Buttons("b", ringing = true), Buttons("a", ringing = false)))
    }

    @Test
    fun newWaitingCallAndAnsweringMoveTheButtons() {
        assertTrue(buttonsMoved(Buttons("a", ringing = false), Buttons("b", ringing = true)))
        assertTrue(buttonsMoved(Buttons("a", ringing = true), Buttons("a", ringing = false)))
    }

    @Test
    fun sameButtonsStayUsable() {
        assertFalse(buttonsMoved(Buttons("a", ringing = false), Buttons("a", ringing = false)))
    }
}
