package app.lumen.phone.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.CallLog
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Phone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

private fun Context.allowed(permission: String) = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

/** Liest bei jeder Änderung neu. Ohne Recht: eine leere Liste (nach dem Erlauben neu sammeln). */
private fun <T> Context.watch(uri: Uri, permission: String, read: () -> List<T>): Flow<List<T>> = callbackFlow {
    val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            trySend(Unit)
        }
    }
    val watching = allowed(permission) &&
        runCatching { contentResolver.registerContentObserver(uri, true, observer) }.isSuccess
    trySend(Unit)
    awaitClose { if (watching) contentResolver.unregisterContentObserver(observer) }
}.conflate()
    .map { if (allowed(permission)) runCatching(read).getOrDefault(emptyList()) else emptyList() }
    .flowOn(Dispatchers.IO)

/** Kontakte mit Telefonnummer, nur lesend. Anlegen und Bearbeiten macht Androids Editor. */
object Contacts {
    fun flow(context: Context): Flow<List<Contact>> {
        val app = context.applicationContext
        return app.watch(ContactsContract.AUTHORITY_URI, Manifest.permission.READ_CONTACTS) { read(app) }
    }

    private fun read(context: Context): List<Contact> {
        val byId = LinkedHashMap<Long, Contact>()
        val columns = arrayOf(
            Phone.CONTACT_ID, Phone.LOOKUP_KEY, Phone.DISPLAY_NAME_PRIMARY, Phone.STARRED,
            Phone.NUMBER, Phone.TYPE, Phone.LABEL,
        )
        context.contentResolver.query(Phone.CONTENT_URI, columns, null, null, Phone.SORT_KEY_PRIMARY)?.use { c ->
            while (c.moveToNext()) {
                val number = c.getString(4) ?: continue
                val label = Phone.getTypeLabel(context.resources, c.getInt(5), c.getString(6)).toString()
                val id = c.getLong(0)
                val known = byId[id] ?: Contact(id, c.getString(1).orEmpty(), c.getString(2) ?: number, c.getInt(3) != 0, emptyList())
                byId[id] = if (known.numbers.any { it.number == number }) known
                else known.copy(numbers = known.numbers + PhoneNumber(number, label))
            }
        }
        return byId.values.toList()
    }

    /** Name zu einer Nummer (Android vergleicht die Schreibweisen). null = unbekannt oder kein Recht. */
    fun nameFor(context: Context, number: String): String? {
        if (!context.allowed(Manifest.permission.READ_CONTACTS)) return null
        return runCatching {
            val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
            context.contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull()
    }

    private fun uri(contact: Contact): Uri = ContactsContract.Contacts.getLookupUri(contact.id, contact.lookupKey)
        ?: ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contact.id)

    fun viewIntent(contact: Contact) = Intent(Intent.ACTION_VIEW, uri(contact))

    fun editIntent(contact: Contact) = Intent(Intent.ACTION_EDIT)
        .setDataAndType(uri(contact), ContactsContract.Contacts.CONTENT_ITEM_TYPE)

    /** Neuer Kontakt oder Nummer zu einem vorhandenen hinzufügen. */
    fun addIntent(number: String?) = Intent(Intent.ACTION_INSERT_OR_EDIT)
        .setType(ContactsContract.Contacts.CONTENT_ITEM_TYPE)
        .apply { if (!number.isNullOrBlank()) putExtra(ContactsContract.Intents.Insert.PHONE, number) }
}

/** Anrufliste, nur lesend. Mitteilungen über verpasste Anrufe überlässt Lumen Android. */
object CallHistory {
    private const val LIMIT = 300

    fun flow(context: Context): Flow<List<LogEntry>> {
        val app = context.applicationContext
        return app.watch(CallLog.Calls.CONTENT_URI, Manifest.permission.READ_CALL_LOG) { read(app) }
    }

    private fun read(context: Context): List<LogEntry> {
        val list = ArrayList<LogEntry>()
        val columns = arrayOf(
            CallLog.Calls._ID, CallLog.Calls.NUMBER, CallLog.Calls.CACHED_NAME,
            CallLog.Calls.TYPE, CallLog.Calls.DATE, CallLog.Calls.DURATION,
        )
        context.contentResolver.query(CallLog.Calls.CONTENT_URI, columns, null, null, "${CallLog.Calls.DATE} DESC")?.use { c ->
            while (list.size < LIMIT && c.moveToNext()) {
                list += LogEntry(
                    id = c.getLong(0),
                    number = c.getString(1)?.takeIf { it.isNotEmpty() },
                    name = c.getString(2)?.takeIf { it.isNotEmpty() },
                    type = callType(c.getInt(3)),
                    time = c.getLong(4),
                    durationSeconds = c.getLong(5),
                )
            }
        }
        return list
    }

    private fun callType(type: Int) = when (type) {
        CallLog.Calls.INCOMING_TYPE -> CallType.INCOMING
        CallLog.Calls.OUTGOING_TYPE -> CallType.OUTGOING
        CallLog.Calls.MISSED_TYPE -> CallType.MISSED
        CallLog.Calls.REJECTED_TYPE -> CallType.REJECTED
        CallLog.Calls.BLOCKED_TYPE -> CallType.BLOCKED
        else -> CallType.OTHER
    }
}
