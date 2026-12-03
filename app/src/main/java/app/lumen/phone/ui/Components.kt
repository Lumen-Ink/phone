package app.lumen.phone.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Druck-Feedback ohne Ripple. Der Klick wirkt sofort; die Feder ist nur Zierde. */
@Composable
internal fun Modifier.pressable(onClick: () -> Unit): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, spring(dampingRatio = 0.55f, stiffness = 700f), label = "press")
    return graphicsLayer { scaleX = scale; scaleY = scale }
        .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
}

@Composable
internal fun Text(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Slab.Cream,
    style: TextStyle = Type.Body,
    maxLines: Int = Int.MAX_VALUE,
    center: Boolean = false,
) = BasicText(
    text, modifier,
    style.copy(color = color, textAlign = if (center) TextAlign.Center else TextAlign.Start),
    maxLines = maxLines, overflow = TextOverflow.Ellipsis,
)

@Composable
internal fun Icon(vector: ImageVector, color: Color, size: Dp = 22.dp) =
    Image(vector, contentDescription = null, colorFilter = ColorFilter.tint(color), modifier = Modifier.size(size))

/** Pille mit Text. Gefüllt = [fill] mit Tinte, sonst Kontur in [ink]. */
@Composable
internal fun Pill(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    fill: Color? = null,
    ink: Color = Slab.Cream,
) {
    val shape = RoundedCornerShape(16.dp)
    val content = if (fill != null) Slab.Black else ink
    Row(
        modifier
            .pressable(onClick)
            .clip(shape)
            .background(fill ?: Color.Transparent)
            .border(1.6.dp, fill ?: ink, shape)
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, content, 18.dp)
            Spacer(Modifier.width(8.dp))
        }
        Text(label, color = content, style = Type.Bold, center = true)
    }
}

/** Runder Knopf nur mit Symbol; [description] liest der Bildschirmleser vor. */
@Composable
internal fun RoundButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 52.dp,
    fill: Color? = null,
    ink: Color = Slab.Cream,
) {
    Box(
        modifier
            .size(size)
            .pressable(onClick)
            .semantics { contentDescription = description }
            .clip(CircleShape)
            .background(fill ?: Color.Transparent)
            .border(1.6.dp, fill ?: ink, CircleShape),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, if (fill != null) Slab.Black else ink, size * 0.45f) }
}

/** Karte mit Erklärung und Wegen weiter, z. B. wenn eine Berechtigung fehlt. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Notice(title: String, text: String, modifier: Modifier = Modifier, actions: @Composable () -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Slab.Cream.copy(alpha = 0.08f)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, style = Type.Title)
        Text(text, color = Slab.Cream.copy(alpha = 0.7f))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { actions() }
    }
}

/** Farbplatte als Kopf eines Bereichs. */
@Composable
internal fun HeaderPlate(label: String, title: String, color: Color) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(color).padding(horizontal = 20.dp, vertical = 14.dp)) {
        Text(label.uppercase(), color = Slab.Black.copy(alpha = 0.7f), style = Type.Label)
        Text(title, color = Slab.Black, style = Type.Headline, maxLines = 1)
    }
}
