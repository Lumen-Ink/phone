package app.lumen.phone.calls

import android.content.Context
import android.os.PowerManager

/**
 * Hält den Näherungs-Wakelock. Er gehört zum [LumenInCallService] und nicht zum Anrufbildschirm:
 * So endet er sicher mit dem Gespräch, auch wenn der Bildschirm gerade gestoppt ist.
 */
internal class EarSensor(context: Context) {
    private val lock: PowerManager.WakeLock? = context.getSystemService(PowerManager::class.java)
        ?.takeIf { it.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK) }
        ?.newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "lumenphone:ear")
        ?.apply { setReferenceCounted(false) }

    fun set(on: Boolean) {
        val lock = lock ?: return
        if (on && !lock.isHeld) lock.acquire(MAX_MS)
        else if (!on && lock.isHeld) lock.release(PowerManager.RELEASE_FLAG_WAIT_FOR_NO_PROXIMITY)
    }

    private companion object {
        const val MAX_MS = 4 * 60 * 60_000L // letzte Absicherung
    }
}
