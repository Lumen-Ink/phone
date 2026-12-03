package app.lumen.phone.calls

/* Regelentscheidungen rund um Anrufe als reine Logik, mit Unit-Tests. */

/**
 * Anruf-IDs. [session] ist je Prozessstart neu, damit eine alte Mitteilung nach einem Neustart
 * nie einen neuen Anruf trifft.
 */
class CallIds(private val session: String) {
    private var count = 0
    fun next(): String = "call-$session-${++count}"
}

/**
 * Welche Anruf-Mitteilungen gelten. Eingehende bekommen je Anruf eine eigene, damit auch ein
 * anklopfender zweiter Anruf neu meldet.
 */
data class NotificationPlan(val ringing: CallInfo?, val ongoing: CallInfo?)

fun notificationPlan(calls: List<CallInfo>): NotificationPlan = NotificationPlan(
    ringing = calls.lastOrNull { it.phase == CallPhase.RINGING },
    ongoing = primaryCall(calls.filter { it.phase != CallPhase.RINGING }),
)

/**
 * Soll der Anrufbildschirm jetzt direkt geöffnet werden? Für den Anruf, der sich gerade geändert hat.
 *
 * @param before null = neu hinzugekommen.
 * @param otherLiveCall es läuft schon ein anderer Anruf (Anklopfen).
 * @param canFullScreen Mitteilung mit Vollbild-Hinweis ist möglich.
 */
fun shouldOpenCallScreen(before: CallPhase?, now: CallPhase, otherLiveCall: Boolean, canFullScreen: Boolean): Boolean = when {
    now == CallPhase.ENDED -> false
    // Klingelt (neu oder erst später): sonst übernimmt das der Vollbild-Hinweis der Mitteilung.
    now == CallPhase.RINGING -> before != CallPhase.RINGING && (otherLiveCall || !canFullScreen)
    else -> before == null
}

/** Näherungssensor (Bildschirm aus am Ohr): im laufenden oder wählenden Gespräch über den Hörer. */
fun needsProximity(state: CallsState): Boolean = state.audio.route == AudioRoute.EARPIECE &&
    state.calls.any { it.phase == CallPhase.ACTIVE || it.phase == CallPhase.DIALING }
