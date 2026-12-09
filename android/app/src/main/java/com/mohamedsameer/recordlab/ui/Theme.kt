package com.mohamedsameer.recordlab.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mohamedsameer.recordlab.R

/** The PWA's "lab notebook" palette (app/globals.css :root), so the native app reads as the same product. */
object Palette {
    val paper = Color(0xFFFAF7F0)
    val canvas = Color(0xFFEFEDE7)
    val ink = Color(0xFF1C2B33)
    val inkSoft = Color(0xFF4B5A63)
    val line = Color(0xFFE5DECB)
    val caption = Color(0xFF9A8F77)
    val accent = Color(0xFFC2410C)
    val accentTop = Color(0xFFD4500F)
    val accentSoft = Color(0xFFFDE8D8)
    val accentInk = Color(0xFF7C2D12)
    val sage = Color(0xFFDFE9E6)
    val danger = Color(0xFFB42318)
    val slateTop = Color(0xFF2B4350)
    val slateBottom = Color(0xFF17252C)
}

fun hexColor(hex: String): Color = runCatching { Color(0xFF000000 or hex.removePrefix("#").toLong(16)) }.getOrDefault(Color(0xFF111827))
fun Color.hex(): String {
    fun c(v: Float) = (v.coerceIn(0f, 1f) * 255).toInt()
    return "#%02x%02x%02x".format(c(red), c(green), c(blue))
}

/** Source Serif 4 and Inter, as on the web; JetBrains Mono for code. */
object Typeface {
    val serif = FontFamily(
        Font(R.font.serif_regular, FontWeight.Normal), Font(R.font.serif_semibold, FontWeight.SemiBold),
        Font(R.font.serif_bold, FontWeight.Bold), Font(R.font.serif_italic, FontWeight.Normal, FontStyle.Italic),
    )
    val sans = FontFamily(
        Font(R.font.inter_regular, FontWeight.Normal), Font(R.font.inter_medium, FontWeight.Medium),
        Font(R.font.inter_semibold, FontWeight.SemiBold), Font(R.font.inter_bold, FontWeight.Bold),
    )
    val monoFamily = FontFamily(Font(R.font.mono_regular, FontWeight.Normal), Font(R.font.mono_semibold, FontWeight.SemiBold))

    fun display(size: Float, weight: FontWeight = FontWeight.Bold, tracking: Float = 0f) =
        TextStyle(fontFamily = serif, fontWeight = weight, fontSize = size.sp, letterSpacing = tracking.sp, lineHeight = (size * 1.18f).sp)
    fun text(size: Float, weight: FontWeight = FontWeight.Normal) =
        TextStyle(fontFamily = sans, fontWeight = weight, fontSize = size.sp, lineHeight = (size * 1.4f).sp)
    fun mono(size: Float, weight: FontWeight = FontWeight.Normal) =
        TextStyle(fontFamily = monoFamily, fontWeight = weight, fontSize = size.sp, lineHeight = (size * 1.45f).sp)
    fun italic(size: Float) = TextStyle(fontFamily = serif, fontStyle = FontStyle.Italic, fontSize = size.sp)
}

@Composable
fun RecordLabTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Palette.accent, onPrimary = Color.White, secondary = Palette.inkSoft, background = Palette.canvas,
            surface = Color.White, onSurface = Palette.ink, onBackground = Palette.ink, error = Palette.danger,
            surfaceContainer = Color.White, surfaceContainerLow = Color.White, surfaceContainerHigh = Color.White,
            surfaceContainerHighest = Palette.paper, outline = Palette.line, outlineVariant = Palette.line,
        ),
    ) {
        CompositionLocalProvider(LocalTextStyle provides Typeface.text(15f).copy(color = Palette.ink), content = content)
    }
}

// Surfaces

fun Modifier.softShadow(shape: Shape, radius: Dp, y: Dp, alpha: Float, color: Color = Palette.ink) =
    dropShadow(shape, Shadow(radius = radius, color = color.copy(alpha = alpha), offset = DpOffset(0.dp, y)))

/** `.ui-panel`: 28pt corners, white at 90%, hairline edge, long soft shadow. */
fun Modifier.panel(radius: Dp = 28.dp): Modifier {
    val shape = RoundedCornerShape(radius)
    return softShadow(shape, 22.dp, 14.dp, 0.16f).softShadow(shape, 1.dp, 1.dp, 0.04f)
        .clip(shape).background(Color.White.copy(alpha = 0.92f)).border(1.dp, Color.Black.copy(alpha = 0.06f), shape)
}

/** `.ui-card`: plainer white card used inside lists. */
fun Modifier.card(radius: Dp = 24.dp): Modifier {
    val shape = RoundedCornerShape(radius)
    return softShadow(shape, 14.dp, 8.dp, 0.1f).clip(shape).background(Color.White).border(1.dp, Color.Black.copy(alpha = 0.05f), shape)
}

/** Settings cards: white, hairline, soft drop. */
fun Modifier.settingsCard(radius: Dp = 16.dp): Modifier {
    val shape = RoundedCornerShape(radius)
    return softShadow(shape, 16.dp, 12.dp, 0.14f).clip(shape).background(Color.White).border(1.dp, Palette.line, shape)
}

/** `.app-canvas`: warm peach wash top-left, sage wash bottom-right, over the canvas grey. */
@Composable
fun AppCanvas(modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxSize()) {
        drawRect(Palette.canvas)
        val r = maxOf(size.width, size.height)
        drawRect(Brush.radialGradient(listOf(Palette.accentSoft.copy(alpha = 0.75f), Color.Transparent), Offset(size.width * 0.08f, -size.height * 0.1f), r * 0.9f))
        drawRect(Brush.radialGradient(listOf(Palette.sage.copy(alpha = 0.8f), Color.Transparent), Offset(size.width, size.height), r * 0.8f))
    }
}

/** `.editor-surface` / Settings screen: paper with a faint 22pt graph-paper grid. */
@Composable
fun GraphPaper(modifier: Modifier = Modifier, spacing: Dp = 22.dp, alpha: Float = 0.04f) {
    Canvas(modifier.fillMaxSize()) {
        drawRect(Palette.paper)
        val step = spacing.toPx()
        val c = Palette.ink.copy(alpha = alpha)
        var x = 0f
        while (x <= size.width) { drawLine(c, Offset(x, 0f), Offset(x, size.height), 1f); x += step }
        var y = 0f
        while (y <= size.height) { drawLine(c, Offset(0f, y), Offset(size.width, y), 1f); y += step }
    }
}

// Buttons

/** Shrinks a touch on press, like `active:scale-[0.98]`. */
@Composable
fun Modifier.pressable(enabled: Boolean = true, scaleTo: Float = 0.98f, onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) scaleTo else 1f, label = "press")
    return scale(s).clickable(interactionSource = source, indication = null, enabled = enabled, onClick = onClick)
}

/** `.ui-primary`: terracotta pill with a top-lit gradient and a warm drop shadow. */
@Composable
fun PrimaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    radius: Dp = 999.dp,
    enabled: Boolean = true,
    padding: PaddingValues = PaddingValues(horizontal = 18.dp),
    content: @Composable RowScope.() -> Unit,
) {
    val shape = RoundedCornerShape(radius)
    Row(
        modifier
            .softShadow(shape, 10.dp, 6.dp, if (enabled) 0.55f else 0f, Palette.accent)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Palette.accentTop, Palette.accent)))
            .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.25f), Color.Transparent)), shape)
            .pressable(enabled, 0.985f, onClick)
            .then(if (enabled) Modifier else Modifier.background(Color.White.copy(alpha = 0.35f)))
            .heightIn(min = 44.dp)
            .padding(padding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        CompositionLocalProvider(LocalTextStyle provides Typeface.text(15f, FontWeight.SemiBold).copy(color = Color.White)) {
            androidx.compose.material3.ProvideTextStyle(Typeface.text(15f, FontWeight.SemiBold).copy(color = Color.White)) {
                androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides Color.White) { content() }
            }
        }
    }
}

/** `.ui-input`: soft grey well that turns white with an accent ring on focus. */
@Composable
fun InputField(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    keyboard: KeyboardType = KeyboardType.Text,
    password: Boolean = false,
    singleLine: Boolean = true,
    minLines: Int = 1,
    style: TextStyle = Typeface.text(16f),
) {
    var focused by remember { mutableStateOf(false) }
    val bg by animateColorAsState(if (focused) Color.White else Color.Black.copy(alpha = 0.04f), label = "field")
    val shape = RoundedCornerShape(14.dp)
    BasicTextField(
        value = value,
        onValueChange = onChange,
        singleLine = singleLine,
        minLines = minLines,
        textStyle = style.copy(color = Palette.ink),
        cursorBrush = SolidColor(Palette.accent),
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        modifier = modifier
            .onFocusChanged { focused = it.isFocused }
            .then(if (focused) Modifier.border(4.dp, Palette.accent.copy(alpha = 0.15f), RoundedCornerShape(18.dp)).padding(0.dp) else Modifier)
            .clip(shape)
            .background(bg)
            .border(1.dp, if (focused) Palette.accent.copy(alpha = 0.5f) else Color.Transparent, shape)
            .padding(12.dp),
        decorationBox = { inner ->
            Box {
                if (value.isEmpty()) Text(placeholder, style = style.copy(color = Palette.inkSoft.copy(alpha = 0.55f)))
                inner()
            }
        },
    )
}

@Composable
fun T(text: String, style: TextStyle, color: Color = Palette.ink, modifier: Modifier = Modifier, maxLines: Int = Int.MAX_VALUE, size: TextUnit = TextUnit.Unspecified) {
    Text(text, modifier = modifier, style = style, color = color, maxLines = maxLines, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, fontSize = size)
}

@Composable
fun Centered(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) = Box(modifier, contentAlignment = Alignment.Center, content = content)
