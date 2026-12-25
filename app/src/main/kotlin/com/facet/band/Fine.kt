package com.facet.band

import android.content.Context
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.suqi8.coui.kmp.basic.GradientStrokeStyle
import io.github.suqi8.coui.kmp.basic.HighlightedIconButtonDefaults
import io.github.suqi8.coui.kmp.basic.MaterialShadowEdgeDefaults
import io.github.suqi8.coui.kmp.basic.materialShadowEdge
import io.github.tianli0.coui17.patterns.floatingHalo
import io.github.suqi8.coui.kmp.basic.HighlightedIconButton
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.layout.SheetCloseCapsule
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.theme.LocalDismissState
import io.github.suqi8.coui.kmp.window.WindowBottomSheet
import io.github.tianli0.coui17.patterns.LocalIsDarkTheme
import io.github.tianli0.coui17.patterns.LocalOnPageColor
import io.github.tianli0.coui17.patterns.PageDefaults
import io.github.tianli0.coui17.patterns.pageContainerColor
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.roundToInt

// ---------------------------------------------------------------- symbols

/** Material Symbols for the settings (web/js/maker/ui.json), by the app's own names. */
object Symbols {
    private var paths: JSONObject? = null
    private val made = HashMap<String, ImageVector>()
    fun get(c: Context, id: String): ImageVector? = made[id] ?: run {
        val p = paths ?: JSONObject(c.assets.open("web/js/maker/ui.json").bufferedReader().use { it.readText() }).also { paths = it }
        p.optString(id).ifEmpty { null }?.let { d ->
            ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 960f, viewportHeight = 960f)
                .addGroup(translationY = 960f).addPath(addPathNodes(d), fill = SolidColor(Color.Black)).clearGroup().build().also { made[id] = it }
        }
    }
}

@Composable
fun Symbol(id: String?, modifier: Modifier = Modifier, size: Dp = 22.dp, tint: Color = COUITheme.colorScheme.onSurface) {
    val v = id?.let { Symbols.get(LocalContext.current, it) }
    if (v != null) Icon(v, contentDescription = null, tint = tint, modifier = modifier.size(size)) else Spacer(modifier.size(size))
}

// ---------------------------------------------------------------- surfaces

/** The grey of a panel that lies on a black page: the same as the app's cards and dialogs. */
@Composable
fun panelColor(): Color = if (LocalIsDarkTheme.current) COUITheme.colorScheme.background else pageContainerColor()

/** The library's bottom sheet on the grey of the app's cards; its own is black like the page behind it. */
@Composable
fun GreySheet(show: Boolean, title: String?, onDismissRequest: () -> Unit, content: @Composable () -> Unit) {
    val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    WindowBottomSheet(
        show = show, title = title,
        startAction = {
            val dismiss = LocalDismissState.current
            SheetCloseCapsule(onClick = { dismiss?.invoke() ?: onDismissRequest() }, modifier = Modifier.padding(start = PageDefaults.CardGutter))
        },
        backgroundColor = panelColor(), insideMargin = DpSize(0.dp, 0.dp), panelPaddingBottom = nav, headerBottomPadding = 8.dp, onDismissRequest = onDismissRequest,
    ) { Column(Modifier.fillMaxWidth()) { CompositionLocalProvider(LocalOnPageColor provides true) { content() } } }
}

// ---------------------------------------------------------------- buttons

/** A round button that leaves air to its neighbours. */
@Composable
fun RoundKey(icon: @Composable () -> Unit, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 36.dp, fill: Color? = null, enabled: Boolean = true) {
    // ColorOS 17's own glass key, only smaller; a filled one keeps its colour
    if (fill == null) {
        val seen by animateFloatAsState(if (enabled) 1f else 0.38f, tween(180), label = "enabled")
        HighlightedIconButton(onClick = onClick, modifier = modifier.graphicsLayer { alpha = seen }.semantics { contentDescription = label }, size = size, enabled = enabled) { icon() }
        return
    }
    val seen by animateFloatAsState(if (enabled) 1f else 0.38f, tween(180), label = "enabled")
    Box(
        modifier.size(size).graphicsLayer { alpha = seen }.clip(CircleShape).background(fill).clickable(enabled = enabled, onClickLabel = label, role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { icon() }
}

@Composable
fun RoundKey(symbol: String, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 36.dp, enabled: Boolean = true, tint: Color = COUITheme.colorScheme.onSurface) =
    RoundKey({ Symbol(symbol, size = size * 0.55f, tint = tint) }, label, onClick, modifier, size, enabled = enabled)

/**
 * ColorOS 17's glass for what floats over the band: the fill, the lit rim and the soft halo of the library's own round
 * keys, for any capsule. Nothing is blurred behind it: the band is drawn anew all the time, and recording it for a blur
 * made every frame of it heavy, while there is only plain background under these controls.
 */
@Composable
fun Modifier.glass(shape: Shape): Modifier {
    val dark = LocalIsDarkTheme.current
    return floatingHalo(shape).clip(shape)
        .background(Brush.verticalGradient(listOf(lerp(HighlightedIconButtonDefaults.fillEdge(dark), Color.White, if (dark) 0.05f else 0f), HighlightedIconButtonDefaults.fillCenter(dark))))
        .materialShadowEdge(HighlightedIconButtonDefaults.stroke(dark), cornerWeight = MaterialShadowEdgeDefaults.CapsuleCornerWeight, edgeStyle = GradientStrokeStyle.EDGE_STYLE_1)
}

/** Does something at once, and again and again, faster, while the finger stays. n counts the repeats. */
private fun Modifier.held(key: Any?, down: (Boolean) -> Unit, act: (Int) -> Unit) = pointerInput(key) {
    detectTapGestures(onPress = {
        down(true)
        act(0)
        kotlinx.coroutines.coroutineScope {
            val j = launch { delay(380); var n = 1; while (true) { act(n++); delay(maxOf(26L, 90L - n * 3)) } }
            tryAwaitRelease()
            j.cancel()
        }
        down(false)
    })
}

@Composable
private fun Hold(symbol: String, label: String, modifier: Modifier = Modifier, size: Dp = 37.dp, act: (Int) -> Unit) {
    val view = LocalView.current
    var down by remember { mutableStateOf(false) }
    val go by rememberUpdatedState(act)
    val lit by animateFloatAsState(if (down) 1f else 0f, tween(if (down) 60 else 260), label = "press")
    Box(
        modifier.size(size).clip(CircleShape).background(COUITheme.colorScheme.primary.copy(alpha = 0.28f * lit))
            .held(Unit, { down = it }) { n -> if (n == 0) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); go(n) }
            .semantics { role = Role.Button; contentDescription = label; onClick(label) { go(0); true } },
        contentAlignment = Alignment.Center,
    ) { Symbol(symbol, size = 21.dp) }
}

/**
 * Moves the chosen part: four arrows like on a compass, a pixel each (more while held), and a knob
 * in the middle that works like a slow trackpad.
 */
@Composable
fun MovePad(modifier: Modifier = Modifier, by: (Int, Int) -> Unit) {
    val scope = rememberCoroutineScope()
    val x = remember { Animatable(0f) }
    val y = remember { Animatable(0f) }
    val lim = with(LocalDensity.current) { 10.dp.toPx() }
    val unit = with(LocalDensity.current) { 3.4.dp.toPx() }                                   // finger travel for one pixel of the face
    val go by rememberUpdatedState(by)
    Box(modifier.size(110.dp).glass(CircleShape).pointerInput(Unit) { detectTapGestures { } }, contentAlignment = Alignment.Center) {
        fun n(k: Int) = if (k < 14) 1 else if (k < 40) 2 else 4
        Hold("up", "Up", Modifier.align(Alignment.TopCenter)) { go(0, -n(it)) }
        Hold("down", "Down", Modifier.align(Alignment.BottomCenter)) { go(0, n(it)) }
        Hold("left", "Left", Modifier.align(Alignment.CenterStart)) { go(-n(it), 0) }
        Hold("right", "Right", Modifier.align(Alignment.CenterEnd)) { go(n(it), 0) }
        Box(
            Modifier.size(34.dp).graphicsLayer { translationX = x.value; translationY = y.value }.clip(CircleShape).background(COUITheme.colorScheme.primary)
                .pointerInput(Unit) {
                    var rx = 0f; var ry = 0f
                    val home = { scope.launch { x.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 500f)) }; scope.launch { y.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 500f)) }; Unit }
                    detectDragGestures(onDragStart = { rx = 0f; ry = 0f }, onDragEnd = home, onDragCancel = home) { c, d ->
                        c.consume()
                        rx += d.x / unit; ry += d.y / unit
                        val ix = rx.toInt(); val iy = ry.toInt()
                        if (ix != 0 || iy != 0) { rx -= ix; ry -= iy; go(ix, iy) }
                        scope.launch { x.snapTo((x.value + d.x * 0.5f).coerceIn(-lim, lim)); y.snapTo((y.value + d.y * 0.5f).coerceIn(-lim, lim)) }
                    }
                }.semantics { contentDescription = "Move freely" },
            contentAlignment = Alignment.Center,
        ) { Symbol("place", size = 20.dp, tint = Color.White) }
    }
}

/** Turns the chosen part, a degree at a time, more while held. */
@Composable
fun TurnPad(angle: Int, modifier: Modifier = Modifier, by: (Int) -> Unit) {
    fun n(k: Int) = if (k < 16) 1 else 3
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("$angle°", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = COUITheme.colorScheme.onSurfaceSecondary)
        Row(Modifier.glass(CircleShape).pointerInput(Unit) { detectTapGestures { } }.padding(4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Hold("ccw", "Turn Left") { by(-n(it)) }
            Hold("cw", "Turn Right") { by(n(it)) }
        }
    }
}

// ---------------------------------------------------------------- tabs with symbols

/** name, symbol. The symbol may also be drawn by the caller (icon), for a part's own one. */
class SymbolTab(val name: String, val symbol: String, val icon: ImageVector? = null)

/** Tabs as a symbol with a small name below. They share the width, or scroll when there are many. */
@Composable
fun SymbolTabs(tabs: List<SymbolTab>, selected: Int, modifier: Modifier = Modifier, pick: (Int) -> Unit) {
    val many = tabs.size > 5
    Row(modifier.fillMaxWidth().then(if (many) Modifier.horizontalScroll(rememberScrollState()) else Modifier).padding(horizontal = 10.dp), horizontalArrangement = if (many) Arrangement.spacedBy(2.dp) else Arrangement.SpaceEvenly) {
        tabs.forEachIndexed { i, t ->
            val on = i == selected
            val tint by animateColorAsState(if (on) COUITheme.colorScheme.primary else COUITheme.colorScheme.onSurfaceSecondary, tween(200), label = "tint")
            val fill by animateFloatAsState(if (on) 0.2f else 0f, tween(200), label = "fill")
            Column(
                Modifier.then(if (many) Modifier.width(64.dp) else Modifier.weight(1f)).clip(RoundedCornerShape(16.dp)).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Tab) { pick(i) }
                    .semantics { this.selected = on; contentDescription = t.name }.padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Box(Modifier.size(50.dp, 28.dp).clip(CircleShape).background(COUITheme.colorScheme.primary.copy(alpha = fill)), contentAlignment = Alignment.Center) {
                    if (t.icon != null) Icon(t.icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp)) else Symbol(t.symbol, size = 20.dp, tint = tint)
                }
                Text(t.name, fontSize = 11.sp, lineHeight = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = tint, fontWeight = if (on) FontWeight.Medium else FontWeight.Normal)
            }
        }
    }
}

/** Two states side by side, each with its symbol. */
@Composable
fun Segments(tabs: List<SymbolTab>, selected: Int, modifier: Modifier = Modifier, pick: (Int) -> Unit) {
    val at by animateFloatAsState(selected.toFloat(), spring(dampingRatio = 1f, stiffness = 600f), label = "segment")
    BoxWithConstraints(modifier.height(38.dp).glass(CircleShape).padding(3.dp)) {
        val w = maxWidth / tabs.size
        Box(Modifier.offset(x = w * at).size(w, 32.dp).clip(CircleShape).background(COUITheme.colorScheme.onSurface.copy(alpha = if (LocalIsDarkTheme.current) 0.17f else 0.09f)))
        Row(Modifier.fillMaxSize()) {
            tabs.forEachIndexed { i, t ->
                Row(
                    Modifier.weight(1f).fillMaxSize().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Tab) { pick(i) }.semantics { this.selected = i == selected; contentDescription = t.name },
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
                ) {
                    val c = if (i == selected) COUITheme.colorScheme.onSurface else COUITheme.colorScheme.onSurfaceSecondary
                    Symbol(t.symbol, size = 17.dp, tint = c)
                    Text(t.name, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = c, maxLines = 1)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- the slider

/** iOS's ease-out curve. */
val EaseOut = CubicBezierEasing(0f, 0f, 0.58f, 1f)

/**
 * A slider with its value above the knob. Moving the finger away from it, up or down, makes it slower
 * step by step, down to a twelfth, for exact values. Then every change of the value lights it up:
 * single steps with a small bounce, a quick run of them as one steady glow.
 */
@Composable
fun FineSlider(
    value: Float, min: Float, max: Float, step: Float, text: (Float) -> String, name: String, modifier: Modifier = Modifier,
    bar: Brush? = null, knob: Color? = null, done: () -> Unit = {}, change: (Float) -> Unit,
) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val set by rememberUpdatedState(change)
    val end by rememberUpdatedState(done)
    val given by rememberUpdatedState(value)
    var mine by remember { mutableFloatStateOf(Float.NaN) }                                  // while the finger holds it
    var slow by remember { mutableFloatStateOf(0f) }                                         // 0 normal, 1 as fine as it gets
    val glow = remember { Animatable(0f) }
    val bounce = remember { Animatable(1f) }
    val v = (if (mine.isNaN()) value else mine).coerceIn(min, max)
    val fine by animateFloatAsState(if (slow > 0.05f) 1f else 0f, tween(220, easing = EaseOut), label = "fine")
    val hold by animateFloatAsState(if (mine.isNaN()) 0f else 1f, tween(180), label = "hold")
    val main = COUITheme.colorScheme.primary
    val text0 = COUITheme.colorScheme.onSurface
    val light = if (LocalIsDarkTheme.current) Color.White else main
    val rail = COUITheme.colorScheme.onSurface.copy(alpha = 0.14f)
    fun snap(x: Float) = (((x - min) / step).roundToInt() * step + min).coerceIn(min, max)

    BoxWithConstraints(
        modifier.fillMaxWidth().height(50.dp).semantics {
            contentDescription = name
            progressBarRangeInfo = ProgressBarRangeInfo(v, min..max)
            setProgress { x -> set(snap(x)); end(); true }
        },
    ) {
        val den = LocalDensity.current
        val w = with(den) { maxWidth.toPx() }
        val r = with(den) { 11.dp.toPx() }
        val run = (w - 2 * r).coerceAtLeast(1f)
        val near = with(den) { 44.dp.toPx() }
        val far = with(den) { 150.dp.toPx() }
        val part = if (max > min) (v - min) / (max - min) else 0f
        Box(
            Modifier.fillMaxSize().pointerInput(min, max, step, w) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var over = 0f
                    val first = awaitHorizontalTouchSlopOrCancellation(down.id) { c, o -> c.consume(); over = o }
                    if (first == null) {                                                     // a tap brings the knob there
                        val up = currentEvent.changes.firstOrNull { it.id == down.id }
                        if (up != null && !up.pressed && !up.isConsumed && up.uptimeMillis - down.uptimeMillis < 350) { val x = snap(min + (up.position.x - r) / run * (max - min)); if (x != given) { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); set(x); end() } }
                        return@awaitEachGesture
                    }
                    var raw = given.coerceIn(min, max)
                    var last = snap(raw)
                    var lastAt = 0L
                    var off: Job? = null
                    mine = raw
                    fun move(dx: Float) {
                        val rate = 1f - 0.92f * slow
                        raw = (raw + dx / run * (max - min) * rate).coerceIn(min, max)
                        val x = snap(raw)
                        mine = if (slow > 0.05f) x else raw
                        if (x == last) return
                        last = x
                        set(x)
                        if (slow <= 0.05f) return
                        val now = android.os.SystemClock.uptimeMillis()
                        val single = now - lastAt > 130
                        lastAt = now
                        if (single) { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); scope.launch { bounce.snapTo(1.2f); bounce.animateTo(1f, tween(300, easing = EaseOut)) } }
                        off?.cancel()
                        off = scope.launch { glow.animateTo(1f, tween(50, easing = EaseOut)); delay(170); glow.animateTo(0f, tween(460, easing = EaseOut)) }
                    }
                    move(over)
                    while (true) {
                        val e = awaitPointerEvent()
                        val c = e.changes.firstOrNull { it.id == down.id } ?: break
                        if (!c.pressed) { c.consume(); break }
                        val away = abs(c.position.y - size.height * 0.6f)
                        val q = ((away - near) / (far - near)).coerceIn(0f, 1f)
                        slow = 1f - (1f - q) * (1f - q)
                        move(c.positionChange().x)
                        c.consume()
                    }
                    mine = Float.NaN
                    slow = 0f
                    end()
                }
            }.drawBehind {
                val y = size.height - r - 1.dp.toPx()
                val x = r + part * run
                if (bar != null) {
                    val t = 14.dp.toPx() - 6.dp.toPx() * fine
                    drawRoundRect(bar, Offset(0f, y - t / 2), Size(size.width, t), CornerRadius(t / 2))
                } else {
                    val t = 5.dp.toPx() - 2.dp.toPx() * fine
                    drawRoundRect(rail, Offset(r, y - t / 2), Size(run, t), CornerRadius(t / 2))
                    val zero = r + (if (min < 0 && max > 0) -min / (max - min) else 0f) * run
                    val a = minOf(zero, x)
                    val b = maxOf(zero, x)
                    if (b > a) drawRoundRect(main, Offset(a, y - t / 2), Size(b - a, t), CornerRadius(t / 2))
                }
                if (glow.value > 0.01f) drawCircle(Brush.radialGradient(listOf(light.copy(alpha = 0.75f * glow.value), Color.Transparent), Offset(x, y), r * 2.4f), r * 2.4f, Offset(x, y))
                val k = r * (0.82f + 0.18f * hold)
                drawCircle(Color.Black.copy(alpha = 0.28f), k + 1.dp.toPx(), Offset(x, y + 0.7.dp.toPx()))
                drawCircle(Color.White, k, Offset(x, y))
                if (knob != null) drawCircle(knob, k * 0.72f, Offset(x, y)) else if (fine > 0f) drawCircle(main, k * 0.42f * fine, Offset(x, y))
            },
        )
        // the value rides on the knob
        Text(
            text(if (mine.isNaN()) value else snap(mine)), maxLines = 1, softWrap = false,
            style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, color = lerp(text0, light, glow.value), shadow = if (glow.value > 0.01f) Shadow(light.copy(alpha = glow.value), Offset.Zero, 26f * glow.value) else null),
            modifier = Modifier.layout { m, c ->
                val p = m.measure(c.copy(minWidth = 0))
                val x = (r + part * run - p.width / 2f).coerceIn(0f, (w - p.width).coerceAtLeast(0f))
                layout(p.width, p.height) { p.placeRelative(x.roundToInt(), 0) }
            }.graphicsLayer { val s = bounce.value * (1f + 0.12f * fine); scaleX = s; scaleY = s; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f) },
        )
    }
}

/** A row of a card: symbol, name, slider. */
@Composable
fun SliderRow(
    symbol: String?, name: String, value: Float, min: Float, max: Float, step: Float, unit: String = "", text: ((Float) -> String)? = null,
    bar: Brush? = null, knob: Color? = null, done: () -> Unit = {}, change: (Float) -> Unit,
) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 14.dp, top = 5.dp, bottom = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        if (symbol != null) { Symbol(symbol, size = 21.dp, tint = COUITheme.colorScheme.primary); Spacer(Modifier.width(12.dp)) }
        Text(name, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(98.dp))
        Spacer(Modifier.width(8.dp))
        FineSlider(value, min, max, step, text ?: { x -> (if (step < 1f) String.format(java.util.Locale.US, "%.1f", x) else String.format(java.util.Locale.US, "%,d", x.roundToInt())) + unit }, name, Modifier.weight(1f), bar, knob, done, change)
    }
}

/** Something that changes without popping: used for small notes and buttons. */
@Composable
fun <T> Fade(state: T, modifier: Modifier = Modifier, content: @Composable (T) -> Unit) =
    AnimatedContent(state, transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) }, label = "fade", modifier = modifier) { content(it) }
