package com.carleveller.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carleveller.level.Zone
import kotlin.math.roundToInt

object Palette {
    val background = Color(0xFF0B0F14)
    val surface = Color(0xFF18202A)
    val button = Color(0xFF2A3644)
    val text = Color(0xFFF2F6FA)
    val dim = Color(0xFFA9B8C6)
    val ok = Color(0xFF35D07F)
    val near = Color(0xFFFFB020)
    val out = Color(0xFFFF6B61)

    fun zone(zone: Zone?) = when (zone) {
        Zone.OK -> ok
        Zone.NEAR -> near
        Zone.OUT -> out
        null -> dim
    }
}

@Composable
fun AppTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = darkColorScheme(
        primary = Palette.ok,
        onPrimary = Palette.background,
        background = Palette.background,
        onBackground = Palette.text,
        surface = Palette.background,
        onSurface = Palette.text,
        onSurfaceVariant = Palette.dim,
    ),
    content = { Surface(color = Palette.background, contentColor = Palette.text, content = content) },
)

/** One decimal, without ever printing "-0.0". */
fun Double.oneDecimal(): String = "%.1f".format((this * 10).roundToInt() / 10.0 + 0.0)

/** One line of text that shrinks to fit, so nothing is cut off on small screens or with large fonts. */
@Composable
fun FitText(
    text: String,
    max: TextUnit,
    modifier: Modifier = Modifier,
    color: Color = Palette.text,
    weight: FontWeight = FontWeight.Bold,
    align: TextAlign = TextAlign.Center,
) = Text(
    text,
    modifier = modifier,
    color = color,
    fontWeight = weight,
    textAlign = align,
    maxLines = 1,
    softWrap = false,
    autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = max, stepSize = 1.sp),
)

@Composable
fun BigButton(
    text: String,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    enabled: Boolean = true,
    oneLine: Boolean = false,
    textSize: TextUnit = 20.sp,
    onClick: () -> Unit,
) = Button(
    onClick = onClick,
    modifier = modifier.heightIn(min = 64.dp),
    enabled = enabled,
    shape = RoundedCornerShape(16.dp),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
    colors = ButtonDefaults.buttonColors(
        containerColor = if (primary) Palette.ok else Palette.button,
        contentColor = if (primary) Palette.background else Palette.text,
    ),
) {
    if (oneLine) {
        FitText(text, textSize, color = LocalContentColor.current)
    } else {
        Text(text, fontSize = textSize, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    }
}

/** A scrolling page with a title and, when there is somewhere to go, a large Back button. */
@Composable
fun Page(title: String, modifier: Modifier = Modifier, onBack: (() -> Unit)?, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.padding(horizontal = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(
            Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) BigButton("Back", onClick = onBack)
            Text(title, Modifier.semantics { heading() }, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        }
        // Keyed by title so that each setup step opens at its top.
        val scroll = key(title) { rememberScrollState() }
        Column(
            Modifier.widthIn(max = 720.dp).fillMaxWidth().verticalScroll(scroll).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

@Composable
fun Section(title: String, content: @Composable ColumnScope.() -> Unit) = Surface(
    color = Palette.surface,
    shape = RoundedCornerShape(16.dp),
    modifier = Modifier.fillMaxWidth(),
) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, Modifier.semantics { heading() }, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        content()
    }
}

@Composable
fun Note(text: String, color: Color = Palette.dim) = Text(text, fontSize = 16.sp, color = color)

@Composable
fun Stepper(label: String, value: Double, unit: String, step: Double, range: ClosedRange<Double>, onChange: (Double) -> Unit) {
    fun moved(direction: Int) = ((value + direction * step) * 10).roundToInt() / 10.0
    Column {
        Text(label, fontSize = 18.sp)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            BigButton(
                "−", Modifier.size(80.dp, 64.dp).semantics { contentDescription = "$label, less" },
                enabled = value > range.start, textSize = 34.sp,
            ) { onChange(moved(-1).coerceIn(range)) }
            FitText("${value.oneDecimal()}$unit", 30.sp, Modifier.weight(1f))
            BigButton(
                "+", Modifier.size(80.dp, 64.dp).semantics { contentDescription = "$label, more" },
                enabled = value < range.endInclusive, textSize = 34.sp,
            ) { onChange(moved(1).coerceIn(range)) }
        }
    }
}

@Composable
fun Choice(
    text: String,
    selected: Boolean,
    detail: String? = null,
    picture: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) = Surface(
    color = if (selected) Palette.button else Color.Transparent,
    shape = RoundedCornerShape(12.dp),
    border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) Palette.ok else Palette.button),
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp)
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RadioButton(selected, onClick = null)
        Column(Modifier.weight(1f)) {
            Text(text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            if (detail != null) Note(detail)
        }
        picture?.invoke()
    }
}

@Composable
fun Toggle(text: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 64.dp)
        .toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange),
    verticalAlignment = Alignment.CenterVertically,
) {
    Text(text, Modifier.weight(1f), fontSize = 18.sp, color = if (enabled) Palette.text else Palette.dim)
    Switch(checked, onCheckedChange = null, enabled = enabled)
}
