package app.lumen.phone.ui

/** Welche Knöpfe unten gerade liegen: zu welchem Anruf, und ob es „Annehmen/Ablehnen“ sind. */
internal data class Buttons(val callId: String, val ringing: Boolean)

/** So lange zählen die unteren Knöpfe nach einem Wechsel nicht. Kurz, damit Auflegen nie lange wartet. */
internal const val BUTTON_LOCK_MS = 600L

/**
 * Hat sich die Belegung unter dem Finger geändert (anderer Anruf oder Klingeln ↔ Gespräch)? Dann könnte
 * ein Tipp, der noch den alten Knöpfen galt, das Falsche auslösen. Der erste Anruf wird nie gesperrt.
 */
internal fun buttonsMoved(before: Buttons?, now: Buttons): Boolean = before != null && before != now
