package app.lumen.phone.calls

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Person
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import app.lumen.phone.R
import app.lumen.phone.ui.InCallActivity

/** Anruf-Mitteilung: eingehend mit Vollbild-Hinweis, sonst leise mit "Auflegen". */
object CallNotifications {
    private const val INCOMING = "incoming"
    private const val ONGOING = "ongoing"
    private const val ID_ONGOING = 1
    private const val ID_INCOMING = 2

    /** Zuletzt gemeldeter eingehender Anruf (Tag der Mitteilung). */
    private var incomingTag: String? = null

    fun createChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(INCOMING, context.getString(R.string.channel_incoming), NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null) // den Klingelton spielt Android
            }
        )
        manager.createNotificationChannel(
            NotificationChannel(ONGOING, context.getString(R.string.channel_ongoing), NotificationManager.IMPORTANCE_LOW)
        )
    }

    /** false = Mitteilungen oder Vollbild-Hinweis sind aus; dann den Anrufbildschirm direkt öffnen. */
    fun canShowFullScreen(context: Context): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (!manager.areNotificationsEnabled()) return false
        val channel = manager.getNotificationChannel(INCOMING)
        if (channel != null && channel.importance < NotificationManager.IMPORTANCE_HIGH) return false
        return Build.VERSION.SDK_INT < 34 || manager.canUseFullScreenIntent()
    }

    fun update(context: Context, state: CallsState) {
        val manager = context.getSystemService(NotificationManager::class.java)
        val plan = notificationPlan(state.calls)
        // Ein Fehler beim Anzeigen darf den Anruf nie stören.
        runCatching {
            incomingTag?.takeIf { it != plan.ringing?.id }?.let {
                manager.cancel(it, ID_INCOMING)
                incomingTag = null
            }
            plan.ringing?.let {
                manager.notify(it.id, ID_INCOMING, build(context, it))
                incomingTag = it.id
            }
            if (plan.ongoing != null) manager.notify(ID_ONGOING, build(context, plan.ongoing)) else manager.cancel(ID_ONGOING)
        }.onFailure { runCatching { context.startActivity(InCallActivity.intent(context)) } }
    }

    /** Alle Anruf-Mitteilungen entfernen, auch übrig gebliebene aus einem früheren Prozess. */
    fun clear(context: Context) {
        incomingTag = null
        context.getSystemService(NotificationManager::class.java).cancelAll()
    }

    private fun build(context: Context, call: CallInfo): Notification {
        val title = context.getString(if (call.phase == CallPhase.RINGING) R.string.call_incoming else R.string.call_ongoing)
        // Zeigt der Sperrbildschirm keine vertraulichen Inhalte, bleibt die Fassung ohne Name und Nummer.
        val neutral = builder(context, call, title, context.getString(R.string.app_name)).build()
        return builder(context, call, call.name ?: call.number ?: context.getString(R.string.unknown_caller), title)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setPublicVersion(neutral)
            .build()
    }

    private fun builder(context: Context, call: CallInfo, who: String, text: String): Notification.Builder {
        val ringing = call.phase == CallPhase.RINGING
        val open = activity(context, 0, InCallActivity.intent(context))
        val builder = Notification.Builder(context, if (ringing) INCOMING else ONGOING)
            .setSmallIcon(android.R.drawable.sym_action_call)
            .setContentTitle(who)
            .setContentText(text)
            .setCategory(Notification.CATEGORY_CALL)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
        val end = PendingIntent.getBroadcast(
            context, 1,
            Intent(context, CallActionReceiver::class.java)
                .setAction(if (ringing) CallActionReceiver.REJECT else CallActionReceiver.HANG_UP)
                .putExtra(CallActionReceiver.EXTRA_ID, call.id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        if (!ringing) return builder.addAction(action(context, R.string.hang_up, end))

        val answer = activity(context, 2, InCallActivity.intent(context, answer = call.id))
        builder.setFullScreenIntent(open, true)
        if (Build.VERSION.SDK_INT >= 31) {
            val person = Person.Builder().setName(who).setImportant(true).build()
            builder.style = Notification.CallStyle.forIncomingCall(person, end, answer)
        } else {
            builder.addAction(action(context, R.string.decline, end)).addAction(action(context, R.string.answer, answer))
        }
        return builder
    }

    private fun action(context: Context, label: Int, intent: PendingIntent) =
        Notification.Action.Builder(null, context.getString(label), intent).build()

    private fun activity(context: Context, code: Int, intent: Intent) =
        PendingIntent.getActivity(context, code, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
}

class CallActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra(EXTRA_ID) ?: return
        when (intent.action) {
            REJECT -> Calls.reject(id)
            HANG_UP -> Calls.hangUp(id)
        }
    }

    companion object {
        const val REJECT = "app.lumen.phone.REJECT"
        const val HANG_UP = "app.lumen.phone.HANG_UP"
        const val EXTRA_ID = "call"
    }
}
