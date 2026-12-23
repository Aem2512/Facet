package com.facet.band

import android.content.Context
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.tianli0.coui17.patterns.TextInput
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

fun code(c: Color) = String.format("#%06x", c.toArgb() and 0xFFFFFF)
fun hex(v: Any?): Color? = try { (v as? String)?.let { Color(android.graphics.Color.parseColor(it)) } } catch (_: Exception) { null }

/** The colours the owner saved. The same ones everywhere, for every face. */
object Saved {
    private var l by mutableStateOf<List<String>?>(null)
    fun list(c: Context): List<String> = l ?: Prefs.str(c, "saved", "").split(",").filter { it.startsWith("#") }.also { l = it }
    private fun put(c: Context, n: List<String>) { l = n; Prefs.set(c, "saved", n.joinToString(",")) }
    fun add(c: Context, h: String) = put(c, (listOf(h) + list(c).filter { it != h }).take(35))
    fun drop(c: Context, h: String) = put(c, list(c) - h)
}

private val COLORS = listOf(
    0xFFFFFFFF, 0xFFC7CCD6, 0xFF8E8E93, 0xFF48484A, 0xFF2A2D33, 0xFF000000, 0xFFD8B98C,
    0xFFFF453A, 0xFFFF8D28, 0xFFFFD60A, 0xFFA4FF3C, 0xFF34D759, 0xFF00E4C8, 0xFF22D3EE,
    0xFF5AC8FA, 0xFF0A84FF, 0xFF5E5CE6, 0xFFBF5AF2, 0xFFFF4FD8, 0xFFFF375F, 0xFFA2845E,
).map { Color(it) }
private val HUES = listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Swatch(c: Color?, size: Int, on: Boolean = false, hold: (() -> Unit)? = null, pick: (() -> Unit)? = null) {
    val ring by animateFloatAsState(if (on) 1f else 0f, tween(180), label = "ring")
    val line = androidx.compose.ui.graphics.lerp(COUITheme.colorScheme.onSurface.copy(alpha = 0.18f), COUITheme.colorScheme.primary, ring)
    Box(
        Modifier.size(size.dp).clip(CircleShape).then(if (pick != null) Modifier.combinedClickable(onLongClick = hold, onClick = pick) else Modifier).semantics { contentDescription = c?.let { code(it) } ?: "None" }
            .border((1f + 2f * ring).dp, line, CircleShape).padding((2f + 3f * ring).dp).background(c ?: Color.Transparent, CircleShape),
        contentAlignment = Alignment.Center,
    ) { if (c == null) Symbol("empty", size = (size / 2).dp, tint = COUITheme.colorScheme.onSurfaceSecondary) }
}

@Composable
private fun Grid(l: List<Color?>, at: Color?, hold: ((Color) -> Unit)? = null, first: (@Composable () -> Unit)? = null, pick: (Color?) -> Unit) {
    val n = l.size + if (first != null) 1 else 0
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        (0 until n).chunked(7).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                row.forEach { i ->
                    if (first != null && i == 0) first() else { val x = l[i - if (first != null) 1 else 0]; Swatch(x, 38, x?.toArgb() == at?.toArgb(), if (hold != null && x != null) ({ hold(x) }) else null) { pick(x) } }
                }
                repeat(7 - row.size) { Spacer(Modifier.size(38.dp)) }
            }
        }
    }
}

/** A colour from the palette, from sliders or from the circle, and the saved ones below all three. */
@Composable
fun ColourPicker(color: Color?, none: Boolean = false, send: (Color?) -> Unit) {
    val ctx = LocalContext.current
    val view = LocalView.current
    var tab by remember { mutableIntStateOf(Prefs.int(ctx, "colorTab", 0)) }
    fun parts(c: Color) = FloatArray(3).also { android.graphics.Color.colorToHSV(c.toArgb(), it) }
    val first = remember { parts(color ?: Color.White) }
    var h by remember { mutableFloatStateOf(first[0]) }
    var s by remember { mutableFloatStateOf(first[1]) }
    var v by remember { mutableFloatStateOf(first[2]) }
    fun made() = Color.hsv(h.coerceIn(0f, 360f), s.coerceIn(0f, 1f), v.coerceIn(0f, 1f))
    // a colour picked elsewhere moves the sliders; grey and black keep the hue they came from
    LaunchedEffect(color) { if (color != null && color.toArgb() != made().toArgb()) { val p = parts(color); if (p[1] > 0f && p[2] > 0f) h = p[0]; if (p[2] > 0f) s = p[1]; v = p[2] } }
    val mix = { send(made()) }
    val full = Color.hsv(h.coerceIn(0f, 360f), 1f, 1f)
    val lit = Color.hsv(h.coerceIn(0f, 360f), s.coerceIn(0f, 1f), 1f)
    val pct = { x: Float -> "${x.roundToInt()}%" }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Segments(listOf(SymbolTab("Palette", "palette"), SymbolTab("Sliders", "sliders"), SymbolTab("Circle", "wheel")), tab, Modifier.fillMaxWidth()) { tab = it; Prefs.set(ctx, "colorTab", it) }
        Fade(tab) { t ->
            when (t) {
                0 -> Grid((if (none) listOf<Color?>(null) else emptyList()) + COLORS, color) { send(it) }
                1 -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FineSlider(h, 0f, 360f, 1f, { "${it.roundToInt()}°" }, "Hue", bar = Brush.horizontalGradient(HUES), knob = full) { h = it; mix() }
                    FineSlider(s * 100, 0f, 100f, 1f, pct, "Strength", bar = Brush.horizontalGradient(listOf(Color.White, full)), knob = lit) { s = it / 100; mix() }
                    FineSlider(v * 100, 0f, 100f, 1f, pct, "Brightness", bar = Brush.horizontalGradient(listOf(Color.Black, lit)), knob = made()) { v = it / 100; mix() }
                    var text by remember { mutableStateOf(code(color ?: Color.White).uppercase()) }
                    LaunchedEffect(color) { if (color != null && hex(text)?.toArgb() != color.toArgb()) text = code(color).uppercase() }
                    TextInput(value = text, onValueChange = { x -> text = x.trim().take(7); val y = text.removePrefix("#"); if (y.length == 6) hex("#$y")?.let { send(it) } }, label = "Colour Code", singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                else -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Wheel(h, s, v, made()) { a, b -> h = a; s = b; if (v < 0.05f) v = 1f; mix() }
                    FineSlider(v * 100, 0f, 100f, 1f, pct, "Brightness", bar = Brush.horizontalGradient(listOf(Color.Black, lit)), knob = made()) { v = it / 100; mix() }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Symbol("saved", size = 16.dp, tint = COUITheme.colorScheme.onSurfaceSecondary)
            Text(if (Saved.list(ctx).isEmpty()) "Saved: tap + to keep this colour for all your faces" else "Saved. Hold one to remove it", fontSize = 12.sp, color = COUITheme.colorScheme.onSurfaceSecondary, modifier = Modifier.padding(start = 6.dp))
        }
        Grid(Saved.list(ctx).map { hex(it) }, color, { Saved.drop(ctx, code(it)); view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS) }, { RoundKey("add", "Save This Colour", { color?.let { Saved.add(ctx, code(it)) } }, size = 38.dp, enabled = color != null, tint = COUITheme.colorScheme.primary) }) { send(it) }
    }
}

/** All hues around, white in the middle. */
@Composable
private fun Wheel(h: Float, s: Float, v: Float, at: Color, set: (Float, Float) -> Unit) {
    val go by rememberUpdatedState(set)
    Box(Modifier.size(212.dp).semantics { contentDescription = "Colour Circle" }.pointerInput(Unit) {
        awaitEachGesture {
            fun to(p: Offset) {
                val r = size.width / 2f - 12.dp.toPx()
                val dx = p.x - size.width / 2f
                val dy = p.y - size.height / 2f
                go(((atan2(dy, dx) * 180 / PI).toFloat() + 360f) % 360f, (hypot(dx, dy) / r).coerceIn(0f, 1f))
            }
            val d = awaitFirstDown()
            d.consume(); to(d.position)
            while (true) { val c = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break; c.consume(); if (!c.pressed) break; to(c.position) }
        }
    }) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.width / 2 - 12.dp.toPx()
            drawCircle(Brush.sweepGradient(HUES), r)
            drawCircle(Brush.radialGradient(listOf(Color.White, Color.White.copy(alpha = 0f)), radius = r), r)
            drawCircle(Color.Black.copy(alpha = (1f - v) * 0.85f), r)
            val a = h * PI / 180
            val p = center + Offset((cos(a) * s * r).toFloat(), (sin(a) * s * r).toFloat())
            drawCircle(Color.Black.copy(alpha = 0.3f), 13.dp.toPx(), p); drawCircle(Color.White, 12.dp.toPx(), p); drawCircle(at, 9.dp.toPx(), p)
        }
    }
}

/** The colours of a gradient on a bar: drag the knobs, tap a free place for another colour. */
@Composable
fun GradientEditor(start: List<Pair<Color, Float>>, send: (List<Pair<Color, Float>>) -> Unit) {
    var l by remember { mutableStateOf(start) }
    var on by remember { mutableIntStateOf(0) }
    val view = LocalView.current
    fun put(n: List<Pair<Color, Float>>) { l = n; send(n.sortedBy { it.second }) }
    fun at(p: Float): Color { val q = l.sortedBy { it.second }; val b = q.firstOrNull { it.second >= p } ?: return q.last().first; val a = q.lastOrNull { it.second <= p } ?: return q.first().first; return if (b.second <= a.second) a.first else lerp(a.first, b.first, (p - a.second) / (b.second - a.second)) }
    fun plus(p: Float) { if (l.size < 10) { on = l.size; put(l + (at(p) to p)); view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) } }
    val live by rememberUpdatedState(l)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(46.dp).semantics { contentDescription = "Colours" }) {
            val w = with(androidx.compose.ui.platform.LocalDensity.current) { maxWidth.toPx() }
            val r = with(androidx.compose.ui.platform.LocalDensity.current) { 15.dp.toPx() }
            val q = l.sortedBy { it.second }
            Box(Modifier.fillMaxSize().padding(vertical = 7.dp).clip(CircleShape).background(Brush.horizontalGradient(*q.map { (it.second / 100f * (w - 2 * r) + r) / w to it.first }.toTypedArray())))
            Canvas(Modifier.fillMaxSize().pointerInput(w) {
                awaitEachGesture {
                    val d = awaitFirstDown()
                    d.consume()
                    fun pos(x: Float) = ((x - r) / (w - 2 * r) * 100).coerceIn(0f, 100f)
                    val near = live.indices.minByOrNull { kotlin.math.abs(live[it].second - pos(d.position.x)) + if (it == on) -0.5f else 0f } ?: 0
                    if (kotlin.math.abs(live[near].second - pos(d.position.x)) / 100 * (w - 2 * r) > r * 1.5f) plus(pos(d.position.x).roundToInt().toFloat()) else on = near
                    while (true) { val c = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break; c.consume(); if (!c.pressed) break; if (kotlin.math.abs(c.position.x - d.position.x) > 6) { val x = pos(c.position.x).roundToInt().toFloat(); if (on < live.size && live[on].second != x) put(live.mapIndexed { i, s -> if (i == on) s.first to x else s }) } }
                }
            }) {
                l.forEachIndexed { i, (c, p) ->
                    val o = Offset(r + p / 100 * (size.width - 2 * r), size.height / 2)
                    drawCircle(Color.Black.copy(alpha = 0.35f), r + 1.dp.toPx(), o); drawCircle(Color.White, if (i == on) r else r * 0.78f, o); drawCircle(c, if (i == on) r * 0.72f else r * 0.6f, o)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Colour ${on + 1} of ${l.size}", fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            RoundKey("add", "Add a Colour", { val q = l.sortedBy { it.second }; val gap = q.zipWithNext().maxByOrNull { (a, b) -> b.second - a.second }; plus(gap?.let { (a, b) -> ((a.second + b.second) / 2).roundToInt().toFloat() } ?: 50f) }, enabled = l.size < 10)
            RoundKey("trash", "Remove This Colour", { val n = l.filterIndexed { i, _ -> i != on }; on = 0; put(n) }, enabled = l.size > 2)
            RoundKey("mirror", "Turn Around", { put(l.map { it.first to 100f - it.second }) })
            RoundKey("track", "Even Distances", { val q = l.indices.sortedBy { l[it].second }; put(l.mapIndexed { i, s -> s.first to (100f * q.indexOf(i) / (l.size - 1)).roundToInt().toFloat() }) })
        }
        androidx.compose.runtime.key(on) { ColourPicker(l.getOrNull(on)?.first) { c -> if (c != null) put(l.mapIndexed { i, s -> if (i == on) c to s.second else s }) } }
    }
}
