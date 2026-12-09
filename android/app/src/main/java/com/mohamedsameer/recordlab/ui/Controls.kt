package com.mohamedsameer.recordlab.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** iOS segmented picker: white thumb on a grey track. */
@Composable
fun <V> Segmented(options: List<Pair<V, String>>, selected: V, modifier: Modifier = Modifier, onSelect: (V) -> Unit) {
    Row(
        modifier.fillMaxWidth().height(36.dp).clip(RoundedCornerShape(10.dp)).background(Color.Black.copy(alpha = 0.06f)).padding(2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        options.forEach { (v, label) ->
            val on = v == selected
            val bg by animateColorAsState(if (on) Color.White else Color.Transparent, label = "seg")
            Box(
                Modifier.weight(1f).height(32.dp).then(if (on) Modifier.softShadow(RoundedCornerShape(8.dp), 4.dp, 1.dp, 0.12f) else Modifier)
                    .clip(RoundedCornerShape(8.dp)).background(bg).clickable { onSelect(v) },
                contentAlignment = Alignment.Center,
            ) { T(label, Typeface.text(13f, if (on) FontWeight.SemiBold else FontWeight.Medium), if (on) Palette.ink else Palette.inkSoft, maxLines = 1) }
        }
    }
}

/** iOS stepper: label plus − / + capsule. */
@Composable
fun Stepper(label: String, value: Int, range: IntRange, step: Int = 1, modifier: Modifier = Modifier, onChange: (Int) -> Unit) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        T(label, Typeface.text(13f, FontWeight.SemiBold), Palette.inkSoft, Modifier.weight(1f))
        Row(Modifier.clip(RoundedCornerShape(9.dp)).background(Color.Black.copy(alpha = 0.06f)), verticalAlignment = Alignment.CenterVertically) {
            val down = value - step >= range.first
            val up = value + step <= range.last
            Box(Modifier.size(44.dp, 32.dp).clickable(enabled = down) { onChange((value - step).coerceIn(range)) }, contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Remove, "Decrease", tint = Palette.ink.copy(alpha = if (down) 1f else 0.3f), modifier = Modifier.size(18.dp))
            }
            Box(Modifier.width(1.dp).height(18.dp).background(Palette.ink.copy(alpha = 0.15f)))
            Box(Modifier.size(44.dp, 32.dp).clickable(enabled = up) { onChange((value + step).coerceIn(range)) }, contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Add, "Increase", tint = Palette.ink.copy(alpha = if (up) 1f else 0.3f), modifier = Modifier.size(18.dp))
            }
        }
    }
}

/** Small grey caption above a control. */
@Composable
fun Labeled(label: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        T(label, Typeface.text(12f, FontWeight.SemiBold), Palette.inkSoft)
        content()
    }
}

@Composable
fun Note(text: String, modifier: Modifier = Modifier) = T(text, Typeface.text(11.5f), Palette.inkSoft.copy(alpha = 0.7f), modifier)

/** iOS `.pickerStyle(.menu)`: current value plus chevron, dropdown of options. */
@Composable
fun <V> MenuPicker(options: List<Pair<V, String>>, selected: V, modifier: Modifier = Modifier, onSelect: (V) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Row(
            Modifier.heightIn(min = 36.dp).clip(RoundedCornerShape(9.dp)).clickable { open = true }.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            T(options.firstOrNull { it.first == selected }?.second ?: "", Typeface.text(14f, FontWeight.Medium), Palette.ink, maxLines = 1)
            Icon(Icons.Outlined.ExpandMore, null, tint = Palette.inkSoft, modifier = Modifier.size(16.dp))
        }
        DropdownMenu(open, { open = false }, containerColor = Color.White) {
            options.forEach { (v, label) ->
                DropdownMenuItem({ Text(label, style = Typeface.text(14f, if (v == selected) FontWeight.SemiBold else FontWeight.Normal), color = if (v == selected) Palette.accent else Palette.ink) }, { open = false; onSelect(v) })
            }
        }
    }
}

/** Row with a label and an accent switch. */
@Composable
fun ToggleRow(label: String, checked: Boolean, modifier: Modifier = Modifier, note: String? = null, onChange: (Boolean) -> Unit) {
    Row(modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            T(label, Typeface.text(14.5f, FontWeight.Medium))
            note?.let { Note(it) }
        }
        Switch(checked, onChange, colors = SwitchDefaults.colors(checkedTrackColor = Palette.accent, checkedThumbColor = Color.White, uncheckedTrackColor = Color.Black.copy(alpha = 0.08f), uncheckedBorderColor = Color.Transparent, uncheckedThumbColor = Color.White))
    }
}

/** Labeled slider with a value readout. */
@Composable
fun SliderRow(label: String, value: Float, range: ClosedFloatingPointRange<Float>, readout: String, modifier: Modifier = Modifier, steps: Int = 0, onChange: (Float) -> Unit) {
    Column(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            T(label, Typeface.text(12f, FontWeight.SemiBold), Palette.inkSoft, Modifier.weight(1f))
            T(readout, Typeface.mono(11.5f, FontWeight.SemiBold), Palette.inkSoft)
        }
        Slider(value, onChange, valueRange = range, steps = steps, colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Palette.accent, inactiveTrackColor = Color.Black.copy(alpha = 0.08f), activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent))
    }
}

/** Accent chip used for choice lists (Suggested, presets). */
@Composable
fun Chip(text: String, modifier: Modifier = Modifier) =
    T(text, Typeface.text(10f, FontWeight.SemiBold), Palette.accentInk, modifier.clip(CircleShape).background(Palette.accentSoft).padding(horizontal = 6.dp, vertical = 2.dp))

/** Selectable white card with an accent ring when chosen. */
@Composable
fun ChoiceCard(on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier.fillMaxWidth().clip(shape).background(if (on) Palette.accentSoft.copy(alpha = 0.5f) else Color.White)
            .border(1.dp, if (on) Palette.accent else Palette.line, shape).pressable(onClick = onClick).padding(12.dp),
    ) { content() }
}
