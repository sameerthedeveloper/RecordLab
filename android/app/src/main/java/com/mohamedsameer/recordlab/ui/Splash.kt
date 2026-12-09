package com.mohamedsameer.recordlab.ui

import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

val SlateTop = Color(0xFF2B4350)
val SlateBottom = Color(0xFF17252C)

/**
 * Launch sequence built from the app icon: the record sheet lands on the slate, its ruled lines write themselves in,
 * the orange check stamps it done, then the wordmark settles underneath. The system splash is the same slate.
 */
@Composable
fun SplashScreen(onFinish: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val sheet = remember { Animatable(0f) }
    val lines = remember { List(4) { Animatable(0f) } }
    val badge = remember { Animatable(0f) }
    val tick = remember { Animatable(0f) }
    val words = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        val reduce = Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        if (reduce) {
            sheet.snapTo(1f); lines.forEach { it.snapTo(1f) }; badge.snapTo(1f); tick.snapTo(1f); words.snapTo(1f)
            delay(700); onFinish(); return@LaunchedEffect
        }
        coroutineScope {
            delay(120)
            launch { sheet.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 110f)) }
            delay(380)
            for (l in lines) { launch { l.animateTo(1f, tween(220, easing = FastOutSlowInEasing)) }; delay(110) }
            launch { badge.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 220f)) }
            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
            delay(140)
            launch { tick.animateTo(1f, tween(300, easing = FastOutSlowInEasing)) }
            val w = async { delay(100); words.animateTo(1f, spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessLow)) }
            delay(750)
            w.cancel()
        }
        onFinish()
    }

    Box(Modifier.fillMaxSize().clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(Brush.verticalGradient(listOf(SlateTop, SlateBottom)))
            // Faint graph paper, fading out from the centre.
            val step = 24.dp.toPx()
            val c = Offset(size.width / 2, size.height / 2)
            val reach = 420.dp.toPx()
            var x = 0f
            while (x <= size.width) {
                var y = 0f
                while (y < size.height) {
                    val a = (1f - (Offset(x, y + step / 2) - c).getDistance() / reach).coerceIn(0f, 1f)
                    if (a > 0f) drawLine(Color.White.copy(alpha = 0.045f * a), Offset(x, y), Offset(x, y + step), 1f)
                    y += step
                }
                x += step
            }
            var y = 0f
            while (y <= size.height) {
                var xx = 0f
                while (xx < size.width) {
                    val a = (1f - (Offset(xx + step / 2, y) - c).getDistance() / reach).coerceIn(0f, 1f)
                    if (a > 0f) drawLine(Color.White.copy(alpha = 0.045f * a), Offset(xx, y), Offset(xx + step, y), 1f)
                    xx += step
                }
                y += step
            }
        }
        Column(Modifier.offset(y = (-20).dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(34.dp)) {
            Mark(sheet.value, lines.map { it.value }, badge.value, tick.value, Modifier.size(220.dp))
            Column(
                Modifier.graphicsLayer { alpha = words.value.coerceIn(0f, 1f); translationY = (1 - words.value) * 14.dp.toPx() },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                T("Record Lab", Typeface.display(38f, tracking = -0.8f), Color.White)
                T("Lab records, written and printed", Typeface.text(14f, FontWeight.Medium), Color.White.copy(alpha = 0.55f))
            }
        }
    }
}

/** The icon mark drawn in its 512 grid. */
@Composable
private fun Mark(sheetIn: Float, lines: List<Float>, badge: Float, tick: Float, modifier: Modifier) {
    Canvas(modifier) {
        val s = size.width / 512f
        val margin = Color(0xFFE2563B).copy(alpha = 0.85f)
        // Sheet: lands from below, turning from +6° to −7°.
        val rot = 6f + (-7f - 6f) * sheetIn
        translate(top = (1 - sheetIn) * 160 * s) {
            rotate(rot, Offset(size.width * 0.5f, size.height * 0.49f)) {
                val alpha = sheetIn.coerceIn(0f, 1f)
                drawRoundRect(Color.Black.copy(alpha = 0.18f * alpha), Offset(138 * s, 106 * s), Size(236 * s, 304 * s), CornerRadius(26 * s))
                drawRoundRect(Color.Black.copy(alpha = 0.12f * alpha), Offset(134 * s, 98 * s), Size(244 * s, 312 * s), CornerRadius(30 * s))
                translate(132 * s, 86 * s) {
                    drawPath(pagePath(236 * s, 304 * s, 26 * s), Brush.verticalGradient(listOf(Color.White, Color(0xFFF3EFE4)), 0f, 304 * s), alpha = alpha)
                }
                translate(308 * s, 86 * s) {
                    drawPath(foldPath(60 * s), Color(0xFFE4DCC8), alpha = alpha)
                }
                // Margin rule grows with the sheet.
                val h = 212 * s * sheetIn.coerceIn(0f, 1f)
                if (h > 0) drawRoundRect(margin, Offset(176 * s, 112 * s), Size(4 * s, h), CornerRadius(2 * s), alpha = alpha)
                lines.forEachIndexed { i, p ->
                    val w = (if (i % 2 == 0) 120f else 94f) * s * p
                    if (w > 0) drawRoundRect(Color(0xFFCFD8E8), Offset(196 * s, (150 + 38 * i) * s), Size(w, 9 * s), CornerRadius(4.5f * s))
                }
            }
        }
        // Badge pops in; the check draws itself.
        if (badge > 0.001f) {
            val center = Offset((272 + 80) * s, (272 + 80) * s)
            scale(0.2f + 0.8f * badge, center) {
                val a = badge.coerceIn(0f, 1f)
                drawCircle(Color.Black.copy(alpha = 0.22f * a), 80 * s, center + Offset(0f, 8 * s))
                drawCircle(Brush.verticalGradient(listOf(Color(0xFFEC6A2B), Palette.accent), center.y - 80 * s, center.y + 80 * s), 80 * s, center, alpha = a)
                if (tick > 0f) {
                    val full = Path().apply {
                        moveTo((272 + 46) * s, (272 + 82) * s); lineTo((272 + 72) * s, (272 + 108) * s); lineTo((272 + 122) * s, (272 + 52) * s)
                    }
                    val m = PathMeasure().apply { setPath(full, false) }
                    val part = Path().also { m.getSegment(0f, m.length * tick, it, true) }
                    drawPath(part, Color.White, style = Stroke(21 * s, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
        }
    }
}

/** Sheet with the top-right corner cut for the fold (236 × 304 page). */
private fun pagePath(w: Float, h: Float, c: Float): Path {
    val sx = w / 236f; val sy = h / 304f
    return Path().apply {
        moveTo(c, 0f); lineTo(176 * sx, 0f); lineTo(w, 60 * sy); lineTo(w, h - c)
        quadraticTo(w, h, w - c, h); lineTo(c, h); quadraticTo(0f, h, 0f, h - c); lineTo(0f, c); quadraticTo(0f, 0f, c, 0f); close()
    }
}

private fun foldPath(s: Float): Path = Path().apply {
    moveTo(0f, 0f); lineTo(s, s); lineTo(s * 0.43f, s); quadraticTo(0f, s, 0f, s * 0.57f); close()
}
