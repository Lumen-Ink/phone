package app.lumen.phone.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.History
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lumen.phone.R
import app.lumen.phone.calls.CallNotifications
import app.lumen.phone.calls.Calls
import app.lumen.phone.calls.DialResult
import app.lumen.phone.calls.Dialer

class MainActivity : ComponentActivity() {

    /** Nummer im Wählfeld, auch aus ACTION_DIAL. Wird nur eingetragen, nie von selbst gewählt. */
    private var dialed by mutableStateOf("")
    private var tab by mutableIntStateOf(TAB_DIAL)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        if (savedInstanceState == null) {
            take(intent)
        } else {
            dialed = savedInstanceState.getString(KEY_NUMBER).orEmpty()
            tab = savedInstanceState.getInt(KEY_TAB)
        }
        setContent { Home(dialed, { dialed = it }, tab, { tab = it }) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        take(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_NUMBER, dialed)
        outState.putInt(KEY_TAB, tab)
    }

    private fun take(intent: Intent) {
        if (intent.action != Intent.ACTION_DIAL) return
        // schemeSpecificPart ist bereits dekodiert; sonst bleibt die Nummer, wie sie kam.
        dialed = intent.data?.schemeSpecificPart.orEmpty()
        tab = TAB_DIAL
    }

    private companion object {
        const val KEY_NUMBER = "number"
        const val KEY_TAB = "tab"
    }
}

private const val TAB_DIAL = 0
private const val TAB_RECENTS = 1
private const val TAB_CONTACTS = 2

private fun Context.has(permission: String) = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

private fun Context.openSettings(intent: Intent) {
    runCatching { startActivity(intent) }
        .onFailure { Toast.makeText(this, R.string.settings_unavailable, Toast.LENGTH_LONG).show() }
}

private fun Context.appSettings() =
    openSettings(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))

private fun Context.openOldPhone(number: String) {
    if (!Dialer.openSystemDialer(this, number)) Toast.makeText(this, R.string.old_app_failed, Toast.LENGTH_LONG).show()
}

@Composable
private fun Home(number: String, onNumber: (String) -> Unit, tab: Int, onTab: (Int) -> Unit) {
    val context = LocalContext.current
    var resumed by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        resumed++
        onPauseOrDispose { }
    }
    // Nach einer Ablehnung fragt Android evtl. nicht mehr; dann hilft nur die App-Seite.
    var denied by rememberSaveable { mutableStateOf(false) }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        denied = result.values.any { !it }
        resumed++
    }
    val role = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { resumed++ }
    val ask: (String) -> Unit = { permissions.launch(arrayOf(it)) }
    val calls by Calls.state.collectAsStateWithLifecycle()

    val isDefault = remember(resumed) { Dialer.isDefaultDialer(context) }
    val canCall = remember(resumed) { context.has(Manifest.permission.CALL_PHONE) }
    val canLog = remember(resumed) { context.has(Manifest.permission.READ_CALL_LOG) }
    val canContacts = remember(resumed) { context.has(Manifest.permission.READ_CONTACTS) }
    val canAlert = remember(resumed) { CallNotifications.canShowFullScreen(context) }
    var hideDefault by rememberSaveable { mutableStateOf(false) }

    // Warum der letzte Anruf nicht ging, samt Nummer für den Rückweg.
    var problem by remember { mutableStateOf<Pair<DialResult, String>?>(null) }
    val call: (String) -> Unit = { target ->
        when (val result = Dialer.call(context, target)) {
            DialResult.OK, DialResult.EMPTY -> problem = null
            else -> {
                problem = result to target
                onTab(TAB_DIAL)
            }
        }
    }

    BackHandler(enabled = tab != TAB_DIAL) { onTab(TAB_DIAL) }

    Column(
        Modifier.fillMaxSize().background(Slab.Night).safeDrawingPadding().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (calls.hasLiveCall) {
            Pill(
                stringResource(R.string.back_to_call), { context.startActivity(InCallActivity.intent(context)) },
                Modifier.fillMaxWidth(), Icons.Rounded.Call, fill = Slab.Lime,
            )
        }
        val (title, plate) = when (tab) {
            TAB_RECENTS -> R.string.tab_recents to Slab.Lavender
            TAB_CONTACTS -> R.string.tab_contacts to Slab.Sky
            else -> R.string.tab_dial to Slab.Orange
        }
        HeaderPlate(stringResource(R.string.wordmark), stringResource(title), plate)

        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            // Hinweise bekommen nur, was das Wählfeld übrig lässt (mindestens einen scrollbaren Streifen).
            val noticeMax = (maxHeight - DialMinHeight).coerceIn(96.dp, 220.dp)
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.heightIn(max = noticeMax).verticalScroll(rememberScrollState())) {
                    val failed = problem
                    if (failed != null) {
                        val needs = failed.first == DialResult.NEEDS_PERMISSION
                        Notice(
                            stringResource(if (needs) R.string.call_needs_permission_title else R.string.call_failed_title),
                            stringResource(if (needs) R.string.call_needs_permission else R.string.call_failed),
                        ) {
                            if (needs) Pill(stringResource(R.string.allow), { problem = null; ask(Manifest.permission.CALL_PHONE) }, fill = Slab.Lime)
                            if (needs && denied) Pill(stringResource(R.string.app_settings), { context.appSettings() })
                            Pill(stringResource(R.string.open_old_app), { context.openOldPhone(failed.second) })
                            Pill(stringResource(R.string.close), { problem = null })
                        }
                    } else if (tab == TAB_DIAL && !isDefault && !hideDefault) {
                        Notice(stringResource(R.string.default_title), stringResource(R.string.default_text)) {
                            Pill(stringResource(R.string.default_set), {
                                val request = Dialer.defaultDialerRequest(context)
                                if (request != null) role.launch(request)
                                else context.openSettings(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
                            }, fill = Slab.Orange)
                            Pill(stringResource(R.string.later), { hideDefault = true })
                        }
                    } else if (tab == TAB_DIAL && !canCall) {
                        Notice(stringResource(R.string.call_needs_permission_title), stringResource(R.string.call_needs_permission)) {
                            Pill(stringResource(R.string.allow), { ask(Manifest.permission.CALL_PHONE) }, fill = Slab.Lime)
                            if (denied) Pill(stringResource(R.string.app_settings), { context.appSettings() })
                            Pill(stringResource(R.string.open_old_app), { context.openOldPhone(number) })
                        }
                    } else if (tab == TAB_DIAL && isDefault && !canAlert) {
                        Notice(stringResource(R.string.alerts_title), stringResource(R.string.alerts_text)) {
                            if (Build.VERSION.SDK_INT >= 33 && !context.has(Manifest.permission.POST_NOTIFICATIONS)) {
                                Pill(stringResource(R.string.allow), { ask(Manifest.permission.POST_NOTIFICATIONS) }, fill = Slab.Lime)
                            }
                            Pill(stringResource(R.string.notification_settings), {
                                context.openSettings(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                            })
                            if (Build.VERSION.SDK_INT >= 34) {
                                Pill(stringResource(R.string.full_screen_settings), {
                                    context.openSettings(
                                        Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.fromParts("package", context.packageName, null))
                                    )
                                })
                            }
                        }
                    }
                }

                Box(Modifier.weight(1f).fillMaxWidth()) {
                    when {
                        tab == TAB_RECENTS && !canLog ->
                            MissingAccess(R.string.log_access_title, R.string.log_access, denied) { ask(Manifest.permission.READ_CALL_LOG) }
                        tab == TAB_RECENTS -> RecentsScreen(resumed, call) { onNumber(it); onTab(TAB_DIAL) }
                        tab == TAB_CONTACTS && !canContacts ->
                            MissingAccess(R.string.contacts_access_title, R.string.contacts_access, denied) { ask(Manifest.permission.READ_CONTACTS) }
                        tab == TAB_CONTACTS -> ContactsScreen(resumed, call)
                        else -> DialScreen(number, onNumber, call)
                    }
                }
            }
        }
        Tabs(tab, onTab)
    }
}

@Composable
private fun MissingAccess(title: Int, text: Int, denied: Boolean, onAllow: () -> Unit) {
    val context = LocalContext.current
    Column(Modifier.verticalScroll(rememberScrollState())) {
        Notice(stringResource(title), stringResource(text)) {
            Pill(stringResource(R.string.allow), onAllow, fill = Slab.Lime)
            if (denied) Pill(stringResource(R.string.app_settings), { context.appSettings() })
            Pill(stringResource(R.string.open_old_app), { context.openOldPhone("") })
        }
    }
}

@Composable
private fun Tabs(tab: Int, onTab: (Int) -> Unit) {
    val tabs = listOf(
        Triple(TAB_DIAL, R.string.tab_dial, Icons.Rounded.Dialpad),
        Triple(TAB_RECENTS, R.string.tab_recents, Icons.Rounded.History),
        Triple(TAB_CONTACTS, R.string.tab_contacts, Icons.Rounded.Contacts),
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        tabs.forEach { (id, label, icon) ->
            val on = id == tab
            Column(
                Modifier.weight(1f).semantics { selected = on }.pressable { onTab(id) }.clip(RoundedCornerShape(22.dp))
                    .background(if (on) Slab.Cream else Color.Transparent).padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(icon, if (on) Slab.Black else Slab.Cream)
                Text(stringResource(label), color = if (on) Slab.Black else Slab.Cream, style = Type.Small, maxLines = 1)
            }
        }
    }
}
