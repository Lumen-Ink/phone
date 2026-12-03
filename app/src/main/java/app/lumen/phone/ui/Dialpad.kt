package app.lumen.phone.ui

import android.content.ClipboardManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.lumen.phone.R
import app.lumen.phone.data.Contacts

/** So hoch muss das Wählfeld mindestens sein: Nummer, vier Reihen zu je 48 dp, Anrufknopf. */
internal val DialMinHeight = 400.dp

private val KeyRows = listOf("123", "456", "789", "*0#")
private val Letters = mapOf('2' to "ABC", '3' to "DEF", '4' to "GHI", '5' to "JKL", '6' to "MNO", '7' to "PQRS", '8' to "TUV", '9' to "WXYZ", '0' to "+")

/**
 * Zwölf große Tasten. [onDown] beim Aufsetzen und [onUp] beim Loslassen (für Töne), [onKey] beim Tipp.
 * Mit [onPlus] fügt langes Drücken auf 0 ein Plus ein.
 */
@Composable
internal fun KeyGrid(
    onKey: (Char) -> Unit,
    modifier: Modifier = Modifier,
    onDown: (Char) -> Unit = {},
    onUp: () -> Unit = {},
    onPlus: (() -> Unit)? = null,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        KeyRows.forEach { row ->
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { key ->
                    Key(key, onKey, onDown, onUp, onPlus.takeIf { key == '0' }, Modifier.weight(1f).fillMaxHeight())
                }
            }
        }
    }
}

@Composable
private fun Key(key: Char, onKey: (Char) -> Unit, onDown: (Char) -> Unit, onUp: () -> Unit, onPlus: (() -> Unit)?, modifier: Modifier) {
    val view = LocalView.current
    var pressed by remember { mutableStateOf(false) }
    val tap by rememberUpdatedState(onKey)
    val down by rememberUpdatedState(onDown)
    val up by rememberUpdatedState(onUp)
    val plus by rememberUpdatedState(onPlus)
    val description = if (onPlus != null) stringResource(R.string.key_zero_plus) else key.toString()
    Box(
        modifier
            .graphicsLayer { val s = if (pressed) 0.96f else 1f; scaleX = s; scaleY = s }
            .clip(RoundedCornerShape(22.dp))
            .background(if (pressed) Slab.Cream else Slab.Cream.copy(alpha = 0.09f))
            .semantics(mergeDescendants = true) {
                contentDescription = description
                role = Role.Button
                onClick { down(key); tap(key); up(); true }
                if (onPlus != null) onLongClick { plus?.invoke(); true }
            }
            .pointerInput(key, onPlus != null) {
                detectTapGestures(
                    onPress = {
                        pressed = true
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        down(key)
                        try {
                            tryAwaitRelease()
                        } finally {
                            // Auch wenn die Geste abbricht, endet der Ton.
                            pressed = false
                            up()
                        }
                    },
                    onTap = { tap(key) },
                    onLongPress = if (onPlus == null) null else ({ _ -> plus?.invoke() }),
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        val ink = if (pressed) Slab.Black else Slab.Cream
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(key.toString(), color = ink, style = Type.Key)
            Letters[key]?.let { Text(it, color = ink.copy(alpha = 0.55f), style = Type.Label) }
        }
    }
}

/** Tastentöne beim Wählen, nur wenn sie in Android eingeschaltet sind. */
private class Tones(private val enabled: Boolean) {
    private var generator: ToneGenerator? = null

    fun start(key: Char) {
        if (!enabled) return
        val tone = when (key) {
            '*' -> ToneGenerator.TONE_DTMF_S
            '#' -> ToneGenerator.TONE_DTMF_P
            else -> ToneGenerator.TONE_DTMF_0 + key.digitToInt()
        }
        // Kein Tongenerator verfügbar → still bleiben, die Taste wirkt trotzdem.
        val g = generator ?: runCatching { ToneGenerator(AudioManager.STREAM_DTMF, 70) }.getOrNull()?.also { generator = it }
        g?.startTone(tone, 10_000)
    }

    fun stop() {
        generator?.stopTone()
    }

    fun release() {
        generator?.release()
        generator = null
    }
}

/** Wählfeld. Die Nummer bleibt genau so, wie sie getippt oder eingefügt wurde. */
@Composable
internal fun DialScreen(number: String, onNumber: (String) -> Unit, onCall: (String) -> Unit) {
    val context = LocalContext.current
    val current by rememberUpdatedState(number)
    val tones = remember {
        Tones(Settings.System.getInt(context.contentResolver, Settings.System.DTMF_TONE_WHEN_DIALING, 1) != 0)
    }
    DisposableEffect(tones) { onDispose { tones.release() } }

    // Unter der Mindesthöhe wird gescrollt, statt die Tasten zusammenzudrücken.
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val height = maxOf(maxHeight, DialMinHeight)
        Column(Modifier.verticalScroll(rememberScrollState()).height(height), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 60.dp, max = 112.dp), verticalAlignment = Alignment.CenterVertically) {
                if (number.isEmpty()) {
                    Pill(stringResource(R.string.paste), {
                        val clip = context.getSystemService(ClipboardManager::class.java)?.primaryClip
                        clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()?.let(onNumber)
                    }, icon = Icons.Rounded.ContentPaste)
                    Spacer(Modifier.weight(1f))
                } else {
                    RoundButton(Icons.Rounded.PersonAdd, stringResource(R.string.add_to_contacts), { context.openContacts(Contacts.addIntent(number)) })
                    // Immer die ganze Nummer, vom Anfang an: Vor dem Anrufen muss die Vorwahl zu sehen sein.
                    // Lange Nummern brechen kleiner um; ganz lange lassen sich scrollen.
                    val size = if (number.length > 12) 21.sp else 30.sp
                    Box(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                        Text(number, Modifier.fillMaxWidth(), style = Type.Key.copy(fontSize = size, lineHeight = size * 1.15f), center = true)
                    }
                    Backspace({ onNumber(current.dropLast(1)) }, { onNumber("") })
                }
            }
            KeyGrid(
                onKey = { onNumber(current + it) },
                modifier = Modifier.fillMaxWidth().weight(1f),
                onDown = tones::start,
                onUp = tones::stop,
                onPlus = { onNumber("$current+") },
            )
            Pill(
                stringResource(R.string.call),
                { onCall(current) },
                Modifier.fillMaxWidth().height(64.dp),
                icon = Icons.Rounded.Call,
                fill = Slab.Lime,
            )
        }
    }
}

/** Tipp löscht ein Zeichen, langes Drücken alles. */
@Composable
private fun Backspace(onOne: () -> Unit, onAll: () -> Unit) {
    val one by rememberUpdatedState(onOne)
    val all by rememberUpdatedState(onAll)
    val description = stringResource(R.string.delete_digit)
    Box(
        Modifier
            .size(52.dp)
            .semantics {
                contentDescription = description
                role = Role.Button
                onClick { one(); true }
                onLongClick { all(); true }
            }
            .pointerInput(Unit) { detectTapGestures(onTap = { one() }, onLongPress = { all() }) },
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.AutoMirrored.Rounded.Backspace, Slab.Cream, 26.dp) }
}
