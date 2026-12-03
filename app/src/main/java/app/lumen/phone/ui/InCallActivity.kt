package app.lumen.phone.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.Headset
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import app.lumen.phone.R
import app.lumen.phone.calls.AudioRoute
import app.lumen.phone.calls.CallAudio
import app.lumen.phone.calls.CallInfo
import app.lumen.phone.calls.CallPhase
import app.lumen.phone.calls.Calls
import app.lumen.phone.calls.CallsState
import app.lumen.phone.calls.formatCallDuration
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class InCallActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        take(intent)
        setContent {
            val state by Calls.state.collectAsStateWithLifecycle()
            LaunchedEffect(state.hasLiveCall) {
                if (!state.hasLiveCall) {
                    delay(800)
                    finishAndRemoveTask()
                }
            }
            CallScreen(state)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        take(intent)
    }

    private fun take(intent: Intent) {
        intent.getStringExtra(EXTRA_ANSWER)?.let { Calls.answer(it) }
        intent.removeExtra(EXTRA_ANSWER)
    }

    companion object {
        private const val EXTRA_ANSWER = "answer"

        /** [answer] = diesen Anruf beim Öffnen annehmen (Knopf in der Mitteilung). */
        fun intent(context: Context, answer: String? = null): Intent =
            Intent(context, InCallActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .apply { if (answer != null) putExtra(EXTRA_ANSWER, answer) }
    }
}

/*
 * Annehmen, Ablehnen und Auflegen stehen fest am unteren Rand: ohne Gesten, ohne Einblenden, nie
 * weggescrollt. Alles andere liegt darüber und darf scrollen.
 */
@Composable
private fun CallScreen(state: CallsState) {
    val call = state.primary
    Column(
        Modifier.fillMaxSize().background(Slab.Night).safeDrawingPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (call == null) {
            HeaderPlate(stringResource(R.string.wordmark), stringResource(R.string.call_ended), Slab.Cream)
            return@Column
        }
        var keypad by remember(call.id) { mutableStateOf(false) }
        val ringing = call.phase == CallPhase.RINGING
        val controls = !ringing && call.phase != CallPhase.NEEDS_ACCOUNT && call.phase != CallPhase.ENDING

        // Wechselt die Belegung der unteren Knöpfe, zählen sie kurz nicht (siehe [buttonsMoved]).
        val buttons = Buttons(call.id, ringing)
        val last = remember { arrayOfNulls<Buttons>(1) }
        var locked by remember(buttons) { mutableStateOf(buttonsMoved(last[0], buttons)) }
        SideEffect { last[0] = buttons }
        LaunchedEffect(buttons) {
            if (locked) {
                delay(BUTTON_LOCK_MS)
                locked = false
            }
        }

        val toggles: @Composable () -> Unit = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Toggle(Icons.Rounded.MicOff, stringResource(R.string.mute), state.audio.muted, Modifier.weight(1f)) { Calls.setMuted(!state.audio.muted) }
                if (call.canHold || call.phase == CallPhase.HOLDING) {
                    val held = call.phase == CallPhase.HOLDING
                    Toggle(
                        if (held) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                        stringResource(if (held) R.string.resume else R.string.hold),
                        held, Modifier.weight(1f),
                    ) { Calls.setHold(call.id, !held) }
                }
                Toggle(Icons.Rounded.Dialpad, stringResource(R.string.keypad), keypad, Modifier.weight(1f)) { keypad = !keypad }
            }
        }

        // Alles außer den großen Knöpfen teilt sich den Rest: Die Knöpfe unten werden nie gedrückt.
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val room = maxHeight
            if (keypad && controls) {
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text((call.name ?: call.number ?: stringResource(R.string.unknown_caller)) + " · " + status(call), style = Type.Bold, maxLines = 1)
                    Box(Modifier.weight(1f).fillMaxWidth()) { TonePad(call.id) }
                    toggles()
                }
            } else {
                Column(
                    Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = room),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Caller(call)
                    Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        state.others.forEach { Other(it) }
                        if (call.phase == CallPhase.NEEDS_ACCOUNT) {
                            call.accounts.forEach { account ->
                                Pill(account.label, { Calls.selectAccount(call.id, account.id) }, Modifier.fillMaxWidth(), fill = Slab.Sky)
                            }
                        }
                        if (controls) {
                            Routes(state.audio)
                            toggles()
                        }
                    }
                }
            }
        }
        val faded = Modifier.alpha(if (locked) 0.4f else 1f)
        if (ringing) {
            Row(faded.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Decision(Icons.Rounded.CallEnd, stringResource(R.string.decline), Slab.Orange, Modifier.weight(1f)) { if (!locked) Calls.reject(call.id) }
                Decision(Icons.Rounded.Call, stringResource(R.string.answer), Slab.Lime, Modifier.weight(1f)) { if (!locked) Calls.answer(call.id) }
            }
        } else {
            Decision(Icons.Rounded.CallEnd, stringResource(R.string.hang_up), Slab.Orange, faded.fillMaxWidth()) { if (!locked) Calls.hangUp(call.id) }
        }
    }
}

@Composable
private fun Caller(call: CallInfo) {
    val unknown = stringResource(R.string.unknown_caller)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(Slab.Lavender).padding(20.dp)) {
        Text(status(call).uppercase(), color = Slab.Black.copy(alpha = 0.75f), style = Type.Label)
        Text(call.name ?: call.number ?: unknown, color = Slab.Black, style = Type.Headline, maxLines = 3)
        val number = call.number
        if (call.name != null && number != null) Text(number, color = Slab.Black.copy(alpha = 0.75f), style = Type.Bold)
    }
}

/** Zustand in Worten; im Gespräch die Dauer. Die Uhr läuft nur, solange der Bildschirm sichtbar ist. */
@Composable
private fun status(call: CallInfo): String {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(call.id, call.phase, owner) {
        if (call.phase != CallPhase.ACTIVE) return@LaunchedEffect
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                now = System.currentTimeMillis()
                delay(1_000)
            }
        }
    }
    return when (call.phase) {
        CallPhase.RINGING -> stringResource(R.string.call_incoming)
        CallPhase.DIALING -> stringResource(R.string.status_dialing)
        CallPhase.ACTIVE -> if (call.connectedAt > 0) formatCallDuration((now - call.connectedAt) / 1000) else stringResource(R.string.status_connected)
        CallPhase.HOLDING -> stringResource(R.string.status_holding)
        CallPhase.NEEDS_ACCOUNT -> stringResource(R.string.status_account)
        CallPhase.ENDING -> stringResource(R.string.status_ending)
        CallPhase.ENDED -> stringResource(R.string.call_ended)
    }
}

/** Weiterer Anruf (gehalten oder anklopfend) mit eigenen Knöpfen. */
@Composable
private fun Other(call: CallInfo) {
    val who = call.name ?: call.number ?: stringResource(R.string.unknown_caller)
    Notice(who, status(call)) {
        if (call.phase == CallPhase.RINGING) {
            Pill(stringResource(R.string.decline), { Calls.reject(call.id) }, fill = Slab.Orange)
            Pill(stringResource(R.string.answer), { Calls.answer(call.id) }, fill = Slab.Lime)
        } else {
            if (call.phase == CallPhase.HOLDING) Pill(stringResource(R.string.resume), { Calls.setHold(call.id, false) }, fill = Slab.Sky)
            Pill(stringResource(R.string.hang_up), { Calls.hangUp(call.id) })
        }
    }
}

/** Tonausgabe: alle verfügbaren Wege nebeneinander, der aktive ist gefüllt. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Routes(audio: CallAudio) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AudioRoute.entries.filter { it in audio.available }.forEach { route ->
            val on = route == audio.route
            val (label, icon) = when (route) {
                AudioRoute.EARPIECE -> R.string.route_earpiece to Icons.Rounded.PhoneInTalk
                AudioRoute.SPEAKER -> R.string.route_speaker to Icons.AutoMirrored.Rounded.VolumeUp
                AudioRoute.BLUETOOTH -> R.string.route_bluetooth to Icons.Rounded.Bluetooth
                AudioRoute.WIRED -> R.string.route_wired to Icons.Rounded.Headset
            }
            Pill(stringResource(label), { Calls.setRoute(route) }, Modifier.semantics { selected = on }, icon, fill = if (on) Slab.Cream else null)
        }
    }
}

/** Tastenfeld im Gespräch: Der Ton läuft, solange die Taste gedrückt ist, mindestens kurz. */
@Composable
private fun TonePad(callId: String) {
    var typed by remember(callId) { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val stop = remember { arrayOfNulls<Job>(1) }
    DisposableEffect(callId) { onDispose { Calls.stopTone(callId) } }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(typed.takeLast(20), Modifier.fillMaxWidth().height(30.dp), style = Type.Title, maxLines = 1, center = true)
        KeyGrid(
            onKey = { typed += it },
            modifier = Modifier.weight(1f).fillMaxWidth(),
            onDown = {
                stop[0]?.cancel() // das Ende des vorigen Tons darf diesen nicht abschneiden
                Calls.startTone(callId, it)
            },
            onUp = {
                // Ganz kurze Tipps (auch über den Bildschirmleser) brauchen eine Mindestlänge.
                stop[0] = scope.launch {
                    delay(120)
                    Calls.stopTone(callId)
                }
            },
        )
    }
}

@Composable
private fun Toggle(icon: ImageVector, label: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier.semantics { selected = on }.pressable(onClick).clip(shape).background(if (on) Slab.Cream else Color.Transparent)
            .border(1.6.dp, Slab.Cream, shape).heightIn(min = 72.dp).padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, if (on) Slab.Black else Slab.Cream, 26.dp)
        Text(label, color = if (on) Slab.Black else Slab.Cream, style = Type.Small, maxLines = 1)
    }
}

/** Die großen Entscheidungen: Annehmen, Ablehnen, Auflegen. */
@Composable
private fun Decision(icon: ImageVector, label: String, color: Color, modifier: Modifier, onClick: () -> Unit) {
    BoxWithConstraints(
        modifier.pressable(onClick).clip(RoundedCornerShape(32.dp)).background(color).heightIn(min = 96.dp).padding(12.dp),
        contentAlignment = Alignment.Center,
    ) {
        // Bei großer Schrift oder schmalem Knopf verkleinern, statt das Wort abzuschneiden.
        val measurer = rememberTextMeasurer()
        val width = measurer.measure(label, Type.Title, softWrap = false).size.width
        val fit = if (width > constraints.maxWidth) constraints.maxWidth * 0.96f / width else 1f
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, Slab.Black, 32.dp)
            Text(label, color = Slab.Black, style = Type.Title.copy(fontSize = Type.Title.fontSize * fit, letterSpacing = 0.sp), maxLines = 1)
        }
    }
}
