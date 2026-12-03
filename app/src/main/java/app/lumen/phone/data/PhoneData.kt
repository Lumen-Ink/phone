package app.lumen.phone.data

import java.text.Normalizer

/* Modelle und reine Suche, mit Unit-Tests. */

data class PhoneNumber(val number: String, val label: String)

data class Contact(
    val id: Long,
    /** Stabiler Schlüssel für Androids Kontakt-Editor. */
    val lookupKey: String,
    val name: String,
    val starred: Boolean,
    val numbers: List<PhoneNumber>,
)

enum class CallType { INCOMING, OUTGOING, MISSED, REJECTED, BLOCKED, OTHER }

data class LogEntry(
    val id: Long,
    /** null = unterdrückt. */
    val number: String?,
    val name: String?,
    val type: CallType,
    val time: Long,
    val durationSeconds: Long,
)

private val marks = Regex("\\p{Mn}+")

private fun fold(text: String): String =
    Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(marks, "").replace("ß", "ss")

private fun digits(text: String): String = text.filter { it.isDigit() }

/**
 * Suche nach Name (ohne Akzente, jedes Wort der Anfrage muss vorkommen) oder nach Ziffern der Nummer.
 * Favoriten zuerst, sonst bleibt die Reihenfolge. Die Nummern selbst werden nicht verändert.
 */
fun searchContacts(contacts: List<Contact>, query: String): List<Contact> {
    val q = query.trim()
    val found = if (q.isEmpty()) {
        contacts
    } else {
        val words = fold(q).split(' ').filter { it.isNotEmpty() }
        val wanted = digits(q).takeIf { it.length >= 2 && q.all { c -> c.isDigit() || c in " +-/()" } }
        contacts.filter { c ->
            val name = fold(c.name)
            words.all { it in name } || (wanted != null && c.numbers.any { wanted in digits(it.number) })
        }
    }
    return found.sortedByDescending { it.starred }
}
