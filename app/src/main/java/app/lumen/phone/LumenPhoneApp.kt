package app.lumen.phone

import android.app.Application
import app.lumen.phone.calls.CallNotifications

class LumenPhoneApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CallNotifications.createChannels(this)
        // Nach einem Prozessneustart gehört keine alte Anruf-Mitteilung mehr zu einem bekannten Anruf.
        CallNotifications.clear(this)
    }
}
