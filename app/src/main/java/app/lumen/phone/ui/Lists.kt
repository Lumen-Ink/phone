package app.lumen.phone.ui

import android.content.Context
import android.content.Intent
import android.text.format.DateUtils
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallMissed
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lumen.phone.R
import app.lumen.phone.calls.formatCallDuration
import app.lumen.phone.data.CallHistory
import app.lumen.phone.data.CallType
import app.lumen.phone.data.Contact
import app.lumen.phone.data.Contacts
import app.lumen.phone.data.LogEntry
import app.lumen.phone.data.searchContacts

/** Androids Kontakt-App öffnen; fehlt sie, sagt Lumen das. */
internal fun Context.openContacts(intent: Intent) {
    runCatching { startActivity(intent) }
        .onFailure { Toast.makeText(this, R.string.no_contacts_app, Toast.LENGTH_LONG).show() }
}

@Composable
private fun Card(onClick: () -> Unit, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().pressable(onClick).clip(RoundedCornerShape(20.dp))
            .background(Slab.Cream.copy(alpha = 0.06f)).padding(12.dp),
    ) { content() }
}

// ---------- Anrufliste ----------

/** Tipp auf eine Zeile klappt sie auf; gewählt wird nur über einen Anrufknopf. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RecentsScreen(resumed: Int, onCall: (String) -> Unit, onEdit: (String) -> Unit) {
    val context = LocalContext.current
    // null = lädt noch, damit nicht kurz "keine Anrufe" aufblitzt.
    val log by remember(resumed) { CallHistory.flow(context) }.collectAsStateWithLifecycle<List<LogEntry>?>(null)
    var open by rememberSaveable { mutableStateOf<Long?>(null) }
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (log?.isEmpty() == true) item { Text(stringResource(R.string.recents_empty), Modifier.padding(16.dp)) }
        items(log.orEmpty(), key = { it.id }) { entry ->
            val who = entry.name ?: entry.number ?: stringResource(R.string.unknown_caller)
            val missed = entry.type == CallType.MISSED
            Card({ open = if (open == entry.id) null else entry.id }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(typeIcon(entry.type), if (missed) Slab.Orange else Slab.Cream.copy(alpha = 0.7f))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(who, color = if (missed) Slab.Orange else Slab.Cream, style = Type.Bold, maxLines = 1)
                        val time = DateUtils.getRelativeTimeSpanString(entry.time, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS)
                        val duration = entry.durationSeconds.takeIf { it > 0 }?.let { " · " + formatCallDuration(it) }.orEmpty()
                        Text(
                            stringResource(typeLabel(entry.type)) + " · " + time + duration,
                            color = Slab.Cream.copy(alpha = 0.6f), style = Type.Small, maxLines = 1,
                        )
                    }
                    entry.number?.let { number ->
                        RoundButton(Icons.Rounded.Call, stringResource(R.string.call_who, who), { onCall(number) }, ink = Slab.Lime)
                    }
                }
                val number = entry.number
                if (open == entry.id && number != null) {
                    if (entry.name != null) Text(number, Modifier.padding(top = 8.dp), color = Slab.Cream.copy(alpha = 0.7f))
                    FlowRow(
                        Modifier.padding(top = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Pill(stringResource(R.string.to_keypad), { onEdit(number) }, icon = Icons.Rounded.Edit)
                        if (entry.name == null) {
                            Pill(stringResource(R.string.add_to_contacts), { context.openContacts(Contacts.addIntent(number)) }, icon = Icons.Rounded.PersonAdd)
                        }
                    }
                }
            }
        }
    }
}

private fun typeIcon(type: CallType) = when (type) {
    CallType.OUTGOING -> Icons.AutoMirrored.Rounded.CallMade
    CallType.MISSED -> Icons.AutoMirrored.Rounded.CallMissed
    CallType.REJECTED, CallType.BLOCKED -> Icons.Rounded.Block
    CallType.INCOMING -> Icons.AutoMirrored.Rounded.CallReceived
    CallType.OTHER -> Icons.Rounded.Call
}

private fun typeLabel(type: CallType) = when (type) {
    CallType.INCOMING -> R.string.type_incoming
    CallType.OUTGOING -> R.string.type_outgoing
    CallType.MISSED -> R.string.type_missed
    CallType.REJECTED -> R.string.type_rejected
    CallType.BLOCKED -> R.string.type_blocked
    CallType.OTHER -> R.string.type_other
}

// ---------- Kontakte ----------

@Composable
internal fun ContactsScreen(resumed: Int, onCall: (String) -> Unit) {
    val context = LocalContext.current
    val contacts by remember(resumed) { Contacts.flow(context) }.collectAsStateWithLifecycle<List<Contact>?>(null)
    var query by rememberSaveable { mutableStateOf("") }
    var open by rememberSaveable { mutableStateOf<Long?>(null) }
    val found = remember(contacts, query) { searchContacts(contacts.orEmpty(), query) }
    val (favourites, others) = remember(found) { found.partition { it.starred } }
    val searchHint = stringResource(R.string.search_contacts)
    val favouritesTitle = stringResource(R.string.favourites)
    val allTitle = stringResource(R.string.all_contacts)

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(Slab.Cream).heightIn(min = 52.dp).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Search, Slab.Black, 20.dp)
                Spacer(Modifier.width(10.dp))
                BasicTextField(
                    query, { query = it },
                    Modifier.weight(1f).semantics { contentDescription = searchHint },
                    singleLine = true,
                    textStyle = Type.Body.copy(color = Slab.Black),
                    cursorBrush = SolidColor(Slab.Black),
                    decorationBox = { inner ->
                        if (query.isEmpty()) Text(searchHint, color = Slab.Black.copy(alpha = 0.55f))
                        inner()
                    },
                )
                if (query.isNotEmpty()) RoundButton(Icons.Rounded.Close, stringResource(R.string.clear_search), { query = "" }, size = 44.dp, ink = Slab.Black)
            }
            Spacer(Modifier.width(8.dp))
            RoundButton(Icons.Rounded.PersonAdd, stringResource(R.string.new_contact), { context.openContacts(Contacts.addIntent(null)) }, fill = Slab.Sky)
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (contacts != null && found.isEmpty()) {
                item { Text(stringResource(if (query.isBlank()) R.string.contacts_empty else R.string.contacts_none_found), Modifier.padding(16.dp)) }
            }
            listOf(favouritesTitle to favourites, allTitle to others).forEach { (title, list) ->
                if (list.isEmpty()) return@forEach
                item(key = title) {
                    Text(title.uppercase(), Modifier.padding(start = 4.dp, top = 8.dp), color = Slab.Cream.copy(alpha = 0.6f), style = Type.Label)
                }
                items(list, key = { it.id }) { contact ->
                    ContactCard(contact, open == contact.id, { open = if (open == contact.id) null else contact.id }, onCall)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ContactCard(contact: Contact, open: Boolean, onToggle: () -> Unit, onCall: (String) -> Unit) {
    val context = LocalContext.current
    Card(onToggle) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(if (contact.starred) Icons.Rounded.Star else Icons.Rounded.Person, if (contact.starred) Slab.Lime else Slab.Cream.copy(alpha = 0.7f))
            Spacer(Modifier.width(12.dp))
            Text(contact.name, Modifier.weight(1f).padding(vertical = 14.dp), style = Type.Bold, maxLines = 1)
            // Nur bei genau einer Nummer gleich anrufen, sonst erst aufklappen und wählen.
            contact.numbers.singleOrNull()?.let {
                RoundButton(Icons.Rounded.Call, stringResource(R.string.call_who, contact.name), { onCall(it.number) }, ink = Slab.Lime)
            }
        }
        if (open) {
            contact.numbers.forEach { n ->
                val shape = RoundedCornerShape(16.dp)
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp)
                        .border(1.6.dp, Slab.Cream.copy(alpha = 0.4f), shape).padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(n.number, style = Type.Bold)
                        Text(n.label, color = Slab.Cream.copy(alpha = 0.6f), style = Type.Small)
                    }
                    // Gewählt wird nur über diesen Knopf, nicht über die ganze Zeile.
                    RoundButton(Icons.Rounded.Call, stringResource(R.string.call_who, n.number), { onCall(n.number) }, ink = Slab.Lime)
                }
            }
            FlowRow(
                Modifier.padding(top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Pill(stringResource(R.string.show_contact), { context.openContacts(Contacts.viewIntent(contact)) }, icon = Icons.Rounded.Person)
                Pill(stringResource(R.string.edit_contact), { context.openContacts(Contacts.editIntent(contact)) }, icon = Icons.Rounded.Edit)
            }
        }
    }
}
