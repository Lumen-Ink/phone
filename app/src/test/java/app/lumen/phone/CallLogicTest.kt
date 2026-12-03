package app.lumen.phone

import android.telecom.Call
import app.lumen.phone.calls.CallInfo
import app.lumen.phone.calls.CallPhase
import app.lumen.phone.calls.CallsState
import app.lumen.phone.calls.formatCallDuration
import app.lumen.phone.calls.isDtmf
import app.lumen.phone.calls.phaseOf
import app.lumen.phone.data.Contact
import app.lumen.phone.data.PhoneNumber
import app.lumen.phone.data.searchContacts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CallLogicTest {

    private fun call(id: String, phase: CallPhase) = CallInfo(id, phase, null, null, incoming = false)

    @Test
    fun ringingCallComesFirst() {
        val state = CallsState(listOf(call("a", CallPhase.ACTIVE), call("b", CallPhase.RINGING), call("c", CallPhase.ENDED)))
        assertEquals("b", state.primary?.id)
        assertEquals(listOf("a"), state.others.map { it.id })
    }

    @Test
    fun activeBeforeHeld() {
        assertEquals("b", CallsState(listOf(call("a", CallPhase.HOLDING), call("b", CallPhase.ACTIVE))).primary?.id)
    }

    @Test
    fun endedCallsAreNotLive() {
        val state = CallsState(listOf(call("a", CallPhase.ENDED)))
        assertNull(state.primary)
        assertFalse(state.hasLiveCall)
    }

    @Test
    fun mapsAndroidStates() {
        assertEquals(CallPhase.RINGING, phaseOf(Call.STATE_RINGING))
        assertEquals(CallPhase.DIALING, phaseOf(Call.STATE_CONNECTING))
        assertEquals(CallPhase.NEEDS_ACCOUNT, phaseOf(Call.STATE_SELECT_PHONE_ACCOUNT))
        assertEquals(CallPhase.ENDED, phaseOf(Call.STATE_DISCONNECTED))
        assertEquals("Unbekanntes bleibt bedienbar", CallPhase.ACTIVE, phaseOf(999))
    }

    @Test
    fun dtmfKeysAndDuration() {
        assertTrue("0123456789*#".all(::isDtmf))
        assertFalse(isDtmf('+'))
        assertEquals("0:07", formatCallDuration(7))
        assertEquals("1:02:03", formatCallDuration(3723))
        assertEquals("0:00", formatCallDuration(-5))
    }

    // Erfundene Testdaten; die Nummern werden nirgends gewählt.
    private val anna = Contact(1, "a", "Änne Beispiel", false, listOf(PhoneNumber("+00 000 1234-567", "Mobil")))
    private val bo = Contact(2, "b", "Bo Muster", true, listOf(PhoneNumber("000 999", "Privat")))

    @Test
    fun searchByNameIgnoresAccents() {
        assertEquals(listOf(anna), searchContacts(listOf(anna, bo), "anne beis"))
    }

    @Test
    fun searchByDigitsAndFavouritesFirst() {
        assertEquals(listOf(anna), searchContacts(listOf(anna, bo), "1234 567"))
        assertEquals(listOf(bo, anna), searchContacts(listOf(anna, bo), "000"))
        assertEquals(listOf(bo, anna), searchContacts(listOf(anna, bo), ""))
        assertEquals("Nummer bleibt unverändert", "+00 000 1234-567", searchContacts(listOf(anna), "1234").single().numbers.single().number)
    }
}
