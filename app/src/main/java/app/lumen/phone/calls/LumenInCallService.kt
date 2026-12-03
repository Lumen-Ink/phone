package app.lumen.phone.calls

import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import app.lumen.phone.ui.InCallActivity

/**
 * Android bindet diesen Dienst, solange es Anrufe gibt und Lumen die Standard-Telefon-App ist.
 * onBind bleibt bewusst unverändert (nie null). Bewusst klein: Stirbt der Prozess mitten im Gespräch,
 * wechselt Android zur vorinstallierten Telefon-App (siehe docs/API.md).
 * Den Klingelton spielt Android (kein IN_CALL_SERVICE_RINGING).
 */
class LumenInCallService : InCallService() {

    internal lateinit var ear: EarSensor
        private set

    override fun onCreate() {
        super.onCreate()
        ear = EarSensor(this)
        Calls.attach(this)
    }

    /** Ob dabei der Anrufbildschirm geöffnet wird, entscheidet [shouldOpenCallScreen]. */
    override fun onCallAdded(call: Call) = Calls.add(this, call)

    override fun onCallRemoved(call: Call) = Calls.remove(call)

    @Deprecated("Deprecated in Java")
    @Suppress("DEPRECATION")
    override fun onCallAudioStateChanged(audioState: CallAudioState?) {
        if (audioState != null) Calls.audioChanged(audioState)
    }

    override fun onBringToForeground(showDialpad: Boolean) = showCallScreen()

    override fun onDestroy() {
        Calls.detach(this)
        ear.set(false)
        CallNotifications.clear(this)
        super.onDestroy()
    }

    /** Android erlaubt dem gebundenen Dienst, den Bildschirm direkt zu öffnen. */
    internal fun showCallScreen() {
        runCatching { startActivity(InCallActivity.intent(this)) }
    }
}
