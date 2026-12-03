package app.lumen.phone.calls

import android.telecom.Call

/*
 * Anrufzustand für die Oberfläche und reine Logik mit Unit-Tests.
 */

enum class CallPhase {
    /** Eingehend, klingelt. */
    RINGING,
    /** Ausgehend: wird aufgebaut oder es klingelt beim Gegenüber. */
    DIALING,
    ACTIVE,
    HOLDING,
    /** Android verlangt eine Konto-/SIM-Wahl, bevor gewählt wird (bei einer SIM normalerweise nie). */
    NEEDS_ACCOUNT,
    ENDING,
    ENDED,
}

data class CallInfo(
    val id: String,
    val phase: CallPhase,
    /** Wie von Android geliefert, unverändert. null = unterdrückt/unbekannt. */
    val number: String?,
    /** Aus den Kontakten bzw. vom Netz; null = unbekannt. */
    val name: String?,
    val incoming: Boolean,
    /** Beginn des Gesprächs (System.currentTimeMillis), 0 = noch nicht verbunden. */
    val connectedAt: Long = 0L,
    val canHold: Boolean = false,
    /** Nur bei [CallPhase.NEEDS_ACCOUNT]: wählbare Konten. */
    val accounts: List<CallAccount> = emptyList(),
)

data class CallAccount(val id: String, val label: String)

enum class AudioRoute { EARPIECE, SPEAKER, BLUETOOTH, WIRED }

data class CallAudio(
    val muted: Boolean = false,
    val route: AudioRoute = AudioRoute.EARPIECE,
    val available: Set<AudioRoute> = setOf(AudioRoute.EARPIECE, AudioRoute.SPEAKER),
)

data class CallsState(val calls: List<CallInfo> = emptyList(), val audio: CallAudio = CallAudio()) {
    /** Der Anruf, um den es gerade geht. */
    val primary: CallInfo? get() = primaryCall(calls)

    /** Weitere Anrufe (z. B. gehalten, während ein zweiter läuft). */
    val others: List<CallInfo> get() = primary.let { p -> calls.filter { it.id != p?.id && it.phase != CallPhase.ENDED } }

    val hasLiveCall: Boolean get() = calls.any { it.phase != CallPhase.ENDED }
}

private val priority = listOf(
    CallPhase.RINGING, CallPhase.NEEDS_ACCOUNT, CallPhase.DIALING, CallPhase.ACTIVE, CallPhase.HOLDING, CallPhase.ENDING,
)

/** Klingelnde zuerst, dann was gerade aufgebaut wird oder läuft. Beendete zählen nicht. */
fun primaryCall(calls: List<CallInfo>): CallInfo? =
    calls.filter { it.phase != CallPhase.ENDED }.minByOrNull { priority.indexOf(it.phase) }

/** Zustände von Android auf die wenigen, die die Oberfläche braucht. */
fun phaseOf(state: Int): CallPhase = when (state) {
    Call.STATE_RINGING, Call.STATE_SIMULATED_RINGING -> CallPhase.RINGING
    Call.STATE_NEW, Call.STATE_CONNECTING, Call.STATE_DIALING, Call.STATE_PULLING_CALL -> CallPhase.DIALING
    Call.STATE_HOLDING -> CallPhase.HOLDING
    Call.STATE_SELECT_PHONE_ACCOUNT -> CallPhase.NEEDS_ACCOUNT
    Call.STATE_DISCONNECTING -> CallPhase.ENDING
    Call.STATE_DISCONNECTED -> CallPhase.ENDED
    // ACTIVE, AUDIO_PROCESSING und Unbekanntes: Der Anruf besteht, also muss man auflegen können.
    else -> CallPhase.ACTIVE
}

/** Zeichen, für die es Tastentöne gibt. */
fun isDtmf(c: Char): Boolean = c in "0123456789*#"

/** "0:07", "12:30", "1:02:03". */
fun formatCallDuration(seconds: Long): String {
    val s = seconds.coerceAtLeast(0)
    val h = s / 3600
    val m = s % 3600 / 60
    val rest = "%02d".format(s % 60)
    return if (h > 0) "$h:${"%02d".format(m)}:$rest" else "$m:$rest"
}
