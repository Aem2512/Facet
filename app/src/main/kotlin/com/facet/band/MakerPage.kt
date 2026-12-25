package com.facet.band

import android.graphics.BitmapFactory
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.lazy.LazyListState
import io.github.suqi8.coui.kmp.basic.InfiniteProgressIndicator
import io.github.suqi8.coui.kmp.layout.DialogButtonBar
import io.github.suqi8.coui.kmp.layout.DialogButtonBarAction
import io.github.suqi8.coui.kmp.window.WindowDialog
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.suqi8.coui.kmp.basic.CardListPosition
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.basic.cardListPositionOf
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Add
import io.github.suqi8.coui.kmp.icon.extended.ChevronBackward
import io.github.suqi8.coui.kmp.icon.extended.Copy
import io.github.suqi8.coui.kmp.icon.extended.Delete
import io.github.suqi8.coui.kmp.icon.extended.Hide
import io.github.suqi8.coui.kmp.icon.extended.Layers
import io.github.suqi8.coui.kmp.icon.extended.Lock
import io.github.suqi8.coui.kmp.icon.extended.Notes
import io.github.suqi8.coui.kmp.icon.extended.Ok
import io.github.suqi8.coui.kmp.icon.extended.Redo
import io.github.suqi8.coui.kmp.icon.extended.Report
import io.github.suqi8.coui.kmp.icon.extended.Show
import io.github.suqi8.coui.kmp.icon.extended.Undo
import io.github.suqi8.coui.kmp.icon.extended.Unlock
import io.github.suqi8.coui.kmp.preference.ArrowPreference
import io.github.suqi8.coui.kmp.preference.CheckboxPreference
import io.github.suqi8.coui.kmp.preference.SwitchPreference
import io.github.suqi8.coui.kmp.preference.WindowDropdownPreference
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.tianli0.coui17.patterns.ConfirmDialog
import io.github.tianli0.coui17.patterns.EmptyMessage
import io.github.tianli0.coui17.patterns.FormDialog
import io.github.tianli0.coui17.patterns.GlassMenu
import io.github.tianli0.coui17.patterns.GroupCard
import io.github.tianli0.coui17.patterns.LocalOnPageColor
import io.github.tianli0.coui17.patterns.MenuEntry
import io.github.tianli0.coui17.patterns.PageDefaults
import io.github.tianli0.coui17.patterns.SectionHeader
import io.github.tianli0.coui17.patterns.TextInput
import io.github.tianli0.coui17.patterns.ToolbarIcon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

val Good = Color(0xFF34C759)
val Warn = Color(0xFFFF9F0A)

// ---------------------------------------------------------------- the Make part of the Faces page

private fun bitmap(b: ByteArray): ImageBitmap? = try { BitmapFactory.decodeByteArray(b, 0, b.size)?.asImageBitmap() } catch (_: Exception) { null }
private val Pill = RoundedCornerShape(50)

fun LazyListScope.make(m: Maker, query: String, menu: (Project, String) -> Unit, open: (String) -> Unit) {
    val q = query.trim()
    if (q.isEmpty()) {
        item(key = "newhead") { SectionHeader("Start a New Face") }
        item(key = "new") {
            LazyRow(Modifier.fillMaxWidth().height(232.dp).padding(bottom = 14.dp), contentPadding = PaddingValues(horizontal = PageDefaults.CardGutter), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(m.starters, key = { it.id }) { s -> Starter(s) { m.create(s.id) } }
            }
        }
        item(key = "minehead") { SectionHeader("Your Designs") }
    }
    val l = m.projects.filter { q.isEmpty() || it.name.contains(q, true) }
    if (l.isEmpty()) item(key = "nodesign") { EmptyMessage(title = if (q.isEmpty()) "No designs yet" else "Nothing found", subtitle = if (q.isEmpty()) "Pick a design above. You can change everything about it." else "Try another name.", modifier = Modifier.animateItem()) }
    items(l.chunked(3), key = { r -> "m" + r.joinToString { it.id } }) { row ->
        Row(Modifier.animateItem().fillMaxWidth().padding(horizontal = PageDefaults.CardGutter).padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            for (p in row) Box(Modifier.weight(1f)) { Design(m, p, menu) { open(p.id) } }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun Starter(s: MkStarter, pick: () -> Unit) {
    val pic = remember(s.id) { bitmap(s.png) }
    val aod = remember(s.id) { bitmap(s.aod) }
    Column(Modifier.width(if (s.id == "blank") 104.dp else 156.dp).clip(RoundedCornerShape(24.dp)).background(COUITheme.colorScheme.surfaceContainer).clickable(onClick = pick).padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.height(150.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for (p in if (s.id == "blank") listOf(null) else listOf(pic, aod)) Box(Modifier.aspectRatio(212f / 520f, matchHeightConstraintsFirst = true).clip(Pill).background(Color.Black), contentAlignment = Alignment.Center) {
                if (p != null) Image(p, contentDescription = null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize()) else Icon(COUIIcons.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(26.dp))
            }
        }
        Text(s.name, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, modifier = Modifier.padding(top = 8.dp))
        Text(s.about, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = COUITheme.colorScheme.onSurfaceSecondary)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Design(m: Maker, p: Project, menu: (Project, String) -> Unit, open: () -> Unit) {
    var more by remember { mutableStateOf(false) }
    val pic by produceState<ImageBitmap?>(null, p.id, m.pics) { value = withContext(Dispatchers.IO) { try { BitmapFactory.decodeFile(m.picture(p.id).path)?.asImageBitmap() } catch (_: Exception) { null } } }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(COUITheme.colorScheme.surfaceContainer).combinedClickable(onClick = open, onLongClick = { more = true }).padding(vertical = 14.dp, horizontal = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.height(148.dp).aspectRatio(212f / 520f, matchHeightConstraintsFirst = true).clip(Pill).background(Color.Black)) {
            AnimatedContent(pic, transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(160)) }, label = "design") { b -> if (b != null) Image(b, contentDescription = null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize()) else Spacer(Modifier.fillMaxSize()) }
        }
        Text(p.name, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 10.dp))
        GlassMenu(
            show = more, onDismiss = { more = false },
            entries = listOf(MenuEntry("Rename", icon = COUIIcons.Notes) { menu(p, "rename") }, MenuEntry("Duplicate", icon = COUIIcons.Copy) { m.duplicate(p.id) }, MenuEntry("Delete", danger = true, icon = COUIIcons.Delete) { menu(p, "delete") }),
        )
    }
}

/** The questions behind the menu of a design. */
@Composable
fun MakeDialogs(m: Maker, ask: Pair<Project, String>?, done: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var last by remember { mutableStateOf("") }
    LaunchedEffect(ask) { ask?.let { name = it.first.name; last = it.first.name } }
    Solid {
        FormDialog(show = ask?.second == "rename", title = "Rename", confirmText = "Save", confirmEnabled = name.isNotBlank(), cancelText = "Cancel", onConfirm = { ask?.let { m.rename(it.first.id, name) }; done() }, onDismiss = done) {
            TextInput(value = name, onValueChange = { name = it }, label = "Name", showClearButton = true)
        }
    }
    Solid {
        ConfirmDialog(show = ask?.second == "delete", title = "Delete $last?", message = "The design is gone for good. Faces you already made from it stay in the Library.", confirmText = "Delete", cancelText = "Cancel", destructive = true, onConfirm = { ask?.let { m.delete(it.first.id) }; done() }, onDismiss = done)
    }
}

// ---------------------------------------------------------------- the editor

private sealed interface Sheet {
    data class Colour(val row: MkRow) : Sheet
    data class Stops(val row: MkRow) : Sheet
    data class Font(val row: MkRow) : Sheet
    data class Icons(val row: MkRow) : Sheet
    data class Many(val row: MkRow) : Sheet
}

/** Keeps touches on empty spots from reaching the face behind. */
private fun Modifier.solid() = pointerInput(Unit) { detectTapGestures { } }

/** Where each list of the editor was left, so coming back to it changes nothing. */
private class Places { private val m = HashMap<String, LazyListState>(); fun of(k: String) = m.getOrPut(k) { LazyListState() } }

/** The symbol of a setting, by its key in the editor (js/maker/parts.js). */
private fun symbolOf(k: String, type: String): String? = when (k) {
    "size" -> if (type in setOf("time", "date", "ampm", "text", "value", "dial")) "size" else "big"
    "dia", "len" -> "big"; "weight" -> "weight"; "track" -> if (type in setOf("ring", "bar", "spot")) "empty" else "track"; "italic" -> "italic"; "font" -> "font"
    "w" -> "width"; "h" -> "height"; "wid", "w1", "w2" -> "width"; "l1", "l2", "tail" -> "height"; "thick" -> "thick"; "corner" -> "corner"; "line" -> "line"; "lineC" -> "lineC"
    "c1" -> "colour"; "cm", "unitC", "c2nd", "glowC", "face.color" -> "colour"; "paint" -> "gradient"; "grad" -> "palette"; "grad.a" -> "angle"; "grad.x", "x" -> "x"; "grad.y", "y" -> "y"; "grad.m" -> "mirror"; "grad.h" -> "stripes"
    "op", "op2", "plate" -> "opacity"; "look", "night.look", "face.look" -> "outline"; "inside" -> "inside"; "glow" -> "glow"; "rot" -> "rot"; "curve" -> "curve"; "bend" -> "curve"
    "src", "what" -> "shows"; "start" -> "start"; "sweep" -> "sweep"; "seg" -> "seg"; "gap" -> "gap"; "round" -> "round"; "dir" -> "dir"; "align" -> "align"; "unit", "unitSize" -> "unit"; "pad", "zero" -> "zero"
    "layout" -> "layers"; "h12" -> "h12"; "sec" -> "time"; "sep" -> "sep"; "blink" -> "blink"; "fmt" -> "format"; "lang" -> "lang"; "long" -> "long"; "caps" -> "caps"; "ownD", "ownM", "text", "am", "pm" -> "words"
    "kind" -> if (type == "bg") "plain" else if (type == "hand") "hands" else "shape"; "hub" -> "hub"; "smooth" -> "smooth"; "spin" -> "cw"; "at" -> "angle"; "mark", "n1", "n2" -> "marks"; "nums" -> "numbers"; "numIn" -> "gap"; "upright" -> "upright"
    "asset", "assets" -> "picture"; "zoom" -> "zoom"; "blur" -> "blur"; "dim" -> "dim"; "ms", "fxMs" -> "time"; "fps" -> "speed"; "rest" -> "rest"; "fx" -> "fx"; "tint" -> "tint"; "icon" -> "picture"; "when" -> "eye"; "opts" -> "choices"; "style" -> "style"
    "deep", "@byOrder" -> "deep"; "solid" -> "solid"; "solidC" -> "colour"; "cast" -> "cast"; "face.deep.power" -> "strength"; "face.deep.swing" -> "swing"; "@flatten" -> "reset"
    "face.name" -> "name"; "face.dev" -> "device"; "face.own", "night.on" -> "night"; "face.follow" -> "follow"; "face.line" -> "line"; "face.ghost" -> "ghost"; "@copyWake", "@nightCopy" -> "copy"; "@ungroup" -> "ungroup"; "@group" -> "group"; "@align" -> "align"
    else -> null
}
private val GROUPS = mapOf("Content" to "content", "Font" to "font", "Numbers" to "numbers", "Colour" to "colour", "Outline" to "outline", "Motion" to "motion", "Depth" to "deep", "Place" to "place", "Always-On" to "night", "Group" to "group", "Style" to "style")
private val PARTS_OF = listOf(SymbolTab("Add", "add"), SymbolTab("Layers", "layers"), SymbolTab("Face", "face"), SymbolTab("Data", "data"))

private fun accentOf(id: String) = when (id) { "centerX" -> "cx"; "centerY" -> "cy"; "edgeTop" -> "top"; else -> "bottom" }

@Composable
fun MakerPage(host: MainActivity, band: Band, back: () -> Unit) {
    val m = band.maker
    val s = m.state
    val density = LocalDensity.current
    val screen = LocalConfiguration.current.screenHeightDp
    val scope = rememberCoroutineScope()
    var part by rememberSaveable { mutableIntStateOf(0) }
    val places = remember { Places() }
    val tabs = remember { HashMap<String, String>() }               // the tab each part's settings were left on
    var group by remember { mutableStateOf("Content") }
    var sheet by remember { mutableStateOf<Sheet?>(null) }
    var sure by remember { mutableStateOf<Pair<String, String>?>(null) }                     // what happens after a yes, and the question
    var saving by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    var naming by remember { mutableStateOf(false) }
    // the panel follows the finger and settles at one of three heights
    val tall = remember { Animatable(0.43f) }
    var target by remember { mutableStateOf("asset") }
    val one = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u -> if (u != null) scope.launch { withContext(Dispatchers.IO) { m.takePictures(listOf(u)) }.firstOrNull()?.let { m.set(target, it) } ?: run { m.problem = "This picture could not be read." } } }
    val many = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(48)) { l -> if (l.isNotEmpty()) scope.launch { val p = withContext(Dispatchers.IO) { m.takePictures(l) }; if (p.isEmpty()) m.problem = "These pictures could not be read." else m.set(target, p) } }
    val font = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) scope.launch { val id = withContext(Dispatchers.IO) { m.takeFont(u) }; if (id == null) m.problem = "This isn't a font file (.ttf, .otf, .woff)." else { m.fontsChanged(); m.set("font", id) } } }
    val close = { if (s?.edited == true && !m.building) leaving = true else back() }
    val leave = { if (sheet != null) sheet = null else if (s?.sel != null) m.act("select") else close() }

    BackHandler { leave() }
    DisposableEffect(Unit) { onDispose { m.close() } }
    LaunchedEffect(s?.sel?.id) {
        val e = s?.sel
        val g = e?.groups.orEmpty()
        if (e != null) { val was = tabs[e.id] ?: group; group = if (g.any { it.name == was }) was else g.firstOrNull()?.name ?: "Content" }
        sheet = null
    }
    val pickGroup = { n: String -> group = n; s?.sel?.let { tabs[it.id] = n }; Unit }
    // closing the list of a group's parts selects the group
    var bonding by remember { mutableStateOf(false) }
    LaunchedEffect(sheet) { val b = (sheet as? Sheet.Many)?.row?.k == "@group"; if (bonding && !b) m.act("grouped"); bonding = b }
    LaunchedEffect(m.problem) { if (m.problem != null) { kotlinx.coroutines.delay(5200); m.problem = null } }

    fun ask(r: MkRow) {
        when (r.t) {
            "color" -> sheet = Sheet.Colour(r)
            "stops" -> sheet = Sheet.Stops(r)
            "font" -> sheet = Sheet.Font(r)
            "icon" -> sheet = Sheet.Icons(r)
            "multi" -> sheet = Sheet.Many(r)
            "image" -> { target = r.k; one.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
            "images" -> { target = r.k; many.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
            "do" -> if (r.ask != null) sure = r.k.removePrefix("@") to r.ask else m.act(r.k.removePrefix("@"))
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().solid().statusBarsPadding().height(56.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            RoundKey({ Icon(COUIIcons.ChevronBackward, contentDescription = null, tint = COUITheme.colorScheme.onSurface, modifier = Modifier.size(20.dp)) }, "Back", close)
            Text(s?.name.orEmpty(), fontSize = 18.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = 2.dp))
            RoundKey({ Icon(COUIIcons.Undo, contentDescription = null, tint = COUITheme.colorScheme.onSurface, modifier = Modifier.size(20.dp)) }, "Undo", { m.act("undo") }, enabled = s?.undo == true)
            RoundKey({ Icon(COUIIcons.Redo, contentDescription = null, tint = COUITheme.colorScheme.onSurface, modifier = Modifier.size(20.dp)) }, "Redo", { m.act("redo") }, enabled = s?.redo == true)
            RoundKey({ Fade(m.building) { b -> if (b) InfiniteProgressIndicator(color = Color.White, size = 20.dp) else Symbol("save", size = 22.dp, tint = Color.White) } }, "Save", { if (s?.edited == true) saving = true else m.build() }, size = 40.dp, fill = COUITheme.colorScheme.primary, enabled = s != null && !m.building)
        }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Segments(listOf(SymbolTab("Wake", "towake"), SymbolTab("Always-On", "night")), if (s?.aod == true) 1 else 0, Modifier.width(236.dp)) { m.show(it == 1) }
        }
        // the face itself is on the page behind; this only leaves room for it
        Box(
            Modifier.weight(1f).fillMaxWidth().onGloballyPositioned { c ->
                val b = c.boundsInRoot()
                val h = c.parentLayoutCoordinates?.size?.height ?: 0
                m.insets(with(density) { b.top.toDp() }.value.roundToInt(), with(density) { (h - b.bottom).coerceAtLeast(0f).toDp() }.value.roundToInt())
            },
        ) {
            val e = s?.sel
            var angle by remember { mutableIntStateOf(0) }
            if (e != null) angle = e.rot
            androidx.compose.animation.AnimatedVisibility(e != null && !e.lock, enter = fadeIn(tween(200)), exit = fadeOut(tween(160)), modifier = Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = 8.dp)) { MovePad { x, y -> m.act("by", "$x,$y") } }
            androidx.compose.animation.AnimatedVisibility(e != null && !e.lock && e.turn, enter = fadeIn(tween(200)), exit = fadeOut(tween(160)), modifier = Modifier.align(Alignment.BottomStart).padding(start = 8.dp, bottom = 8.dp)) { TurnPad(angle) { m.act("turn", "$it") } }
            androidx.compose.animation.AnimatedVisibility(m.problem != null, enter = fadeIn(tween(220)), exit = fadeOut(tween(220)), modifier = Modifier.align(Alignment.TopCenter)) {
                var last by remember { mutableStateOf("") }
                m.problem?.let { last = it }
                Text(last, fontSize = 13.sp, textAlign = TextAlign.Center, color = Color.White, modifier = Modifier.padding(16.dp).background(Color(0xE6C23B30), RoundedCornerShape(16.dp)).padding(horizontal = 16.dp, vertical = 10.dp))
            }
        }
        val keys = with(density) { WindowInsets.ime.getBottom(density).toDp() }              // the panel stands on the keyboard
        Column(Modifier.fillMaxWidth().height(maxOf((screen * tall.value).dp, if (keys > 0.dp) minOf(keys + 200.dp, (screen * 0.72f).dp) else 0.dp)).solid().clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(panelColor())) {
            Box(
                Modifier.fillMaxWidth().height(24.dp).semantics { contentDescription = "Panel" }.pointerInput(Unit) {
                    val v = androidx.compose.ui.input.pointer.util.VelocityTracker()
                    val stops = listOf(0.28f, 0.43f, 0.68f)
                    fun settle(y: Float) { val now = tall.value - y * 0.12f / (screen * density.density); scope.launch { tall.animateTo(stops.minByOrNull { kotlin.math.abs(it - now) }!!, spring(dampingRatio = 1f, stiffness = 320f)) } }
                    detectVerticalDragGestures(onDragStart = { v.resetTracking() }, onDragEnd = { settle(v.calculateVelocity().y) }, onDragCancel = { settle(0f) }) { c, d ->
                        v.addPosition(c.uptimeMillis, androidx.compose.ui.geometry.Offset(0f, -tall.value * screen * density.density))
                        scope.launch { tall.snapTo((tall.value - d / (screen * density.density)).coerceIn(0.24f, 0.72f)) }
                    }
                }.pointerInput(Unit) { detectTapGestures { scope.launch { tall.animateTo(if (tall.value > 0.55f) 0.43f else 0.68f, spring(dampingRatio = 1f, stiffness = 320f)) } } },
                contentAlignment = Alignment.Center,
            ) { Box(Modifier.size(36.dp, 4.dp).background(COUITheme.colorScheme.onSurface.copy(alpha = 0.22f), CircleShape)) }
            CompositionLocalProvider(LocalOnPageColor provides true) {
                AnimatedContent(s?.sel?.id, transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(140)) }, label = "panel", modifier = Modifier.weight(1f).imePadding()) { id ->
                    val e = s?.sel?.takeIf { it.id == id }
                    if (id != null) { if (e != null) Element(m, e, group, pickGroup, places, { naming = true }, ::ask) else Spacer(Modifier.fillMaxSize()) } else Overview(m, band, s, part, { part = it }, places, ::ask)
                }
            }
        }
    }
    Sheets(m, sheet, s, { sheet = null }) { font.launch(arrayOf("font/*", "application/x-font-ttf", "application/x-font-otf", "application/font-woff", "application/octet-stream", "*/*")) }

    // ------------------------------------------------------------ questions
    Solid { ConfirmDialog(show = saving, title = "Save this face?", message = "It goes into your Library and onto the band here, in place of its last version.", confirmText = "Save", cancelText = "Cancel", onConfirm = { saving = false; m.build() }, onDismiss = { saving = false }) }
    Solid {
        WindowDialog(show = leaving, title = "Save your changes?", onDismissRequest = { leaving = false }) {
            Column(Modifier.fillMaxWidth()) {
                Text("Without saving, everything since you opened this design is lost.", fontSize = 14.sp, textAlign = TextAlign.Center, color = COUITheme.colorScheme.onSurfaceSecondary, modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 10.dp))
                DialogButtonBar(
                    neutral = DialogButtonBarAction(text = "Save", onClick = { leaving = false; m.build() }, recommended = true),
                    positive = DialogButtonBarAction(text = "Don't Save", onClick = { leaving = false; back() }),
                    negative = DialogButtonBarAction(text = "Keep Editing", onClick = { leaving = false }),
                )
            }
        }
    }
    var question by remember { mutableStateOf("") }
    var again by remember { mutableStateOf(true) }
    sure?.let { question = it.second; again = it.first in setOf("copyWake", "nightCopy") }
    Solid { ConfirmDialog(show = sure != null, title = if (again) "Copy again?" else "Are you sure?", message = question, confirmText = if (again) "Copy" else "Yes", cancelText = "Cancel", onConfirm = { sure?.let { m.act(it.first) }; sure = null }, onDismiss = { sure = null }) }
    var name by remember { mutableStateOf("") }
    LaunchedEffect(naming) { if (naming) name = s?.sel?.name.orEmpty() }
    Solid {
        FormDialog(show = naming, title = "Rename", confirmText = "Save", cancelText = "Cancel", onConfirm = { m.set("name", name); naming = false }, onDismiss = { naming = false }) {
            TextInput(value = name, onValueChange = { name = it.take(40) }, label = "Name, empty for the usual one", showClearButton = true)
        }
    }
}

@Composable
private fun Overview(m: Maker, band: Band, s: MkState?, part: Int, setPart: (Int) -> Unit, places: Places, ask: (MkRow) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        SymbolTabs(PARTS_OF, part, Modifier.padding(bottom = 8.dp), setPart)
        val pad = PaddingValues(bottom = 40.dp, top = 4.dp)
        Fade(part, Modifier.fillMaxSize()) { p ->
            when (p) {
                0 -> LazyColumn(Modifier.fillMaxSize(), places.of("add"), contentPadding = pad) {
                    Maker.PARTS.forEach { (name, l) ->
                        item(key = "h$name") { SectionHeader(name) }
                        items(l.chunked(4), key = { it.first().first }) { row ->
                            Row(Modifier.fillMaxWidth().padding(horizontal = PageDefaults.CardGutter).padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                for ((what, label, icon) in row) AddTile(Modifier.weight(1f), m.icon(icon)?.vector, label) { m.add(what) }
                                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
                1 -> LazyColumn(Modifier.fillMaxSize(), places.of(if (s?.aod == true) "layersA" else "layers"), contentPadding = pad) {
                    val l = s?.layers.orEmpty()
                    if (l.isEmpty()) item { EmptyMessage(title = if (s?.aod == true) "Nothing here yet" else "The face is empty", subtitle = "Add something, and it shows up here.") }
                    s?.bond?.let { b -> item { GroupCard { ArrowPreference(title = b.label, summary = "Then they move and resize together", startAction = { Symbol("group", tint = COUITheme.colorScheme.primary) }, onClick = { ask(b) }, cardListPosition = cardListPositionOf(0, 1)) } } }
                    item { if (l.isNotEmpty()) GroupCard { l.forEachIndexed { i, x -> LayerRow(m, x, cardListPositionOf(i, l.size)) } } }
                    if (s?.aod == true) item { Text("Parts from Wake stay linked: move or change them there, and they follow here. The eye shows or hides a part.", fontSize = 13.sp, color = COUITheme.colorScheme.onSurfaceSecondary, modifier = Modifier.padding(horizontal = PageDefaults.TextGutter)) }
                }
                2 -> LazyColumn(Modifier.fillMaxSize(), places.of("face"), contentPadding = pad) {
                    item { Rows(m, "face", "face", s?.face.orEmpty(), ask) }
                    item { SectionHeader("Always-On") }
                    item { Rows(m, "night", "face", s?.night.orEmpty(), ask) }
                    item { SectionHeader("Before You Install") }
                    item {
                        LaunchedEffect(s?.aod) { m.check() }
                        val c = m.checks
                        GroupCard { Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (c == null) Text("Checking…", fontSize = 14.sp) else c.forEach { x ->
                                Row { Icon(if (x.ok) COUIIcons.Ok else COUIIcons.Report, contentDescription = null, tint = if (x.ok) Good else Warn, modifier = Modifier.size(20.dp)); Text(x.msg, fontSize = 14.sp, modifier = Modifier.padding(start = 10.dp)) }
                            }
                        } }
                    }
                    item { Text("Save builds the real file, puts it in your Library and shows it on the 3D band. From the Library it goes onto your own band.", fontSize = 13.sp, color = COUITheme.colorScheme.onSurfaceSecondary, modifier = Modifier.padding(horizontal = PageDefaults.TextGutter)) }
                }
                else -> SimData(band, places.of("data"), pad)
            }
        }
    }
}

@Composable
private fun AddTile(modifier: Modifier, icon: ImageVector?, label: String, add: () -> Unit) {
    Column(modifier.clip(RoundedCornerShape(18.dp)).background(COUITheme.colorScheme.surfaceContainer).clickable(onClick = add).padding(vertical = 12.dp, horizontal = 4.dp).heightIn(min = 58.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (icon != null) Icon(icon, contentDescription = null, tint = COUITheme.colorScheme.primary, modifier = Modifier.size(24.dp))
        Text(label, fontSize = 11.sp, lineHeight = 13.sp, textAlign = TextAlign.Center, maxLines = 2)
    }
}

@Composable
private fun LayerRow(m: Maker, x: MkLayer, pos: CardListPosition) {
    val dim = if (x.hidden) 0.4f else 1f
    ArrowPreference(
        title = x.name, summary = if (x.group) x.sub else if (x.linked) (if (x.changed) "Linked to Wake, changed here" else "Linked to Wake") else null,
        startAction = { val at = Modifier.padding(start = if (x.inside) 18.dp else 0.dp); val c = COUITheme.colorScheme.onSurface.copy(alpha = dim); if (x.group) Symbol("group", at, tint = c) else m.icon(x.icon)?.vector?.let { Icon(it, contentDescription = null, tint = c, modifier = at.size(22.dp)) } },
        endActions = { RoundKey({ Icon(if (x.hidden) COUIIcons.Hide else COUIIcons.Show, contentDescription = null, tint = COUITheme.colorScheme.onSurface.copy(alpha = dim), modifier = Modifier.size(19.dp)) }, if (x.hidden) "Show" else "Hide", { m.act("eye", x.id) }, size = 34.dp, fill = Color.Transparent) },
        onClick = { if (x.hidden) m.act("eye", x.id) else m.act("select", x.id) }, cardListPosition = pos,
    )
}

@Composable
private fun Element(m: Maker, e: MkSel, group: String, setGroup: (String) -> Unit, places: Places, rename: () -> Unit, ask: (MkRow) -> Unit) {
    var more by remember { mutableStateOf(false) }
    val icon = m.icon(e.icon)?.vector
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp).padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            RoundKey({ Icon(COUIIcons.ChevronBackward, contentDescription = null, tint = COUITheme.colorScheme.onSurface, modifier = Modifier.size(19.dp)) }, "All Parts", { m.act("select") })
            // the name is also the way to change it; the symbol stays
            Row(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).clickable(onClickLabel = "Rename", onClick = rename).padding(vertical = 4.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (e.type == "group") Symbol("group", tint = COUITheme.colorScheme.primary) else if (icon != null) Icon(icon, contentDescription = null, tint = COUITheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                Column(Modifier.weight(1f, fill = false).padding(start = 8.dp)) {
                    Text(e.name, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val sub = when { e.linked && e.changed -> "Linked to Wake, changed here"; e.linked -> "Linked to Wake"; e.only -> "Only on Always-On"; e.lock -> "Locked"; else -> null }
                    if (sub != null) Text(sub, fontSize = 11.sp, color = COUITheme.colorScheme.onSurfaceSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Symbol("pencil", Modifier.padding(start = 6.dp), size = 14.dp, tint = COUITheme.colorScheme.onSurfaceSecondary)
            }
            RoundKey("copy", "Duplicate", { m.act("dup") })
            RoundKey("trash", "Delete", { m.act("del") }, tint = Color(0xFFFF5A4F))
            Box {
                RoundKey("sep", "More", { more = true })
                GlassMenu(show = more, onDismiss = { more = false }, entries = buildList {
                    val v = { id: String -> Symbols.get(m.context, id)!! }
                    add(MenuEntry("Bring Forward", icon = v("front")) { m.act("up") })
                    add(MenuEntry("Send Backward", icon = v("back")) { m.act("down") })
                    add(MenuEntry(if (e.lock) "Unlock" else "Lock in Place", icon = v(if (e.lock) "unlock" else "lock")) { m.act("lock") })
                    if (e.linked && e.changed) add(MenuEntry("Same as on Wake Again", icon = v("relink")) { m.act("relink") })
                    if (e.linked) add(MenuEntry("Unlink from Wake", icon = v("unlink")) { m.act("unlink") })
                    if (e.only) add(MenuEntry("Copy to Wake", icon = v("towake")) { m.act("toWake") })
                })
            }
        }
        val at = e.groups.indexOfFirst { it.name == group }.coerceAtLeast(0)
        if (e.groups.size > 1) SymbolTabs(e.groups.map { SymbolTab(it.name, GROUPS[it.name] ?: "content", if (it.name == "Content") icon else null) }, at, Modifier.padding(bottom = 8.dp)) { setGroup(e.groups[it].name) }
        Fade(e.groups.getOrNull(at)?.name.orEmpty(), Modifier.fillMaxSize()) { n ->
            LazyColumn(Modifier.fillMaxSize(), places.of(e.id + n), contentPadding = PaddingValues(bottom = 40.dp)) { item { Rows(m, e.id, e.type, e.groups.firstOrNull { it.name == n }?.rows.orEmpty(), ask) } }
        }
    }
}

private fun number(v: Any?): Float = (v as? Number)?.toFloat() ?: 0f
private fun strings(v: Any?): List<String> = (v as? org.json.JSONArray)?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty()
private fun stops(v: Any?): List<Pair<Color, Float>> = (v as? org.json.JSONArray)?.let { a -> (0 until a.length()).map { a.getJSONArray(it) }.map { (hex(it.getString(0)) ?: Color.White) to it.getDouble(1).toFloat() } }.orEmpty()

/** Settings as the editor describes them, each with its symbol. */
@Composable
private fun Rows(m: Maker, owner: String, type: String, rows: List<MkRow>, ask: (MkRow) -> Unit) {
    if (rows.isEmpty()) return
    GroupCard {
        rows.forEachIndexed { i, r ->
            val pos = cardListPositionOf(i, rows.size)
            val sym = symbolOf(r.k, type)
            val start: (@Composable () -> Unit)? = if (sym != null) ({ Symbol(sym, size = 21.dp, tint = COUITheme.colorScheme.primary) }) else null
            androidx.compose.runtime.key(owner, r.k, r.label) {
                when (r.t) {
                    "slider" -> SliderRow(sym, r.label, number(r.v), r.min, r.max, r.step, r.unit) { m.set(r.k, it) }
                    "switch" -> SwitchPreference(checked = r.v == true, onCheckedChange = { m.set(r.k, it) }, title = r.label, summary = r.sub, startAction = start, cardListPosition = pos)
                    "pick" -> WindowDropdownPreference(items = r.opts.map { it.second }, selectedIndex = r.opts.indexOfFirst { it.first == r.v?.toString() }.coerceAtLeast(0), title = r.label, onSelectedIndexChange = { m.set(r.k, r.opts[it].first) }, startAction = start, cardListPosition = pos)
                    "text" -> {
                        val given = (r.v as? String).orEmpty()
                        var t by remember { mutableStateOf(given) }
                        var sent by remember { mutableStateOf(given) }
                        LaunchedEffect(given) { if (given != sent) { t = given; sent = given } }
                        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (start != null) { start(); Spacer(Modifier.width(12.dp)) }
                            CompositionLocalProvider(LocalOnPageColor provides true) { TextInput(value = t, onValueChange = { t = it; sent = it; m.set(r.k, it) }, label = r.label, singleLine = !r.many, cornerRadius = 14.dp, modifier = Modifier.weight(1f)) }
                        }
                    }
                    "color" -> ArrowPreference(title = r.label, summary = r.sub, startAction = start, endActions = { Swatch(hex(r.v), 28) }, onClick = { ask(r) }, cardListPosition = pos)
                    "stops" -> ArrowPreference(title = r.label, summary = r.sub, startAction = start, endActions = { val l = stops(r.v); if (l.size > 1) Box(Modifier.size(72.dp, 22.dp).clip(CircleShape).background(Brush.horizontalGradient(*l.map { it.second / 100f to it.first }.toTypedArray()))) }, onClick = { ask(r) }, cardListPosition = pos)
                    "font" -> ArrowPreference(title = r.label, statusText = m.fonts.firstOrNull { it.id == r.v }?.name ?: "Google Sans Flex", startAction = start, onClick = { ask(r) }, cardListPosition = pos)
                    "icon" -> ArrowPreference(title = r.label, startAction = start, endActions = { m.icon(r.v as? String)?.let { Icon(it.vector, contentDescription = null, tint = COUITheme.colorScheme.onSurface, modifier = Modifier.size(24.dp)) } }, onClick = { ask(r) }, cardListPosition = pos)
                    "image" -> ArrowPreference(title = r.label, statusText = if (r.v == null) "Choose" else "Change", startAction = start, onClick = { ask(r) }, cardListPosition = pos)
                    "images" -> ArrowPreference(title = r.label, statusText = strings(r.v).size.let { if (it == 0) "Choose" else "$it pictures" }, startAction = start, onClick = { ask(r) }, cardListPosition = pos)
                    "multi" -> ArrowPreference(title = r.label, summary = r.sub, startAction = start, statusText = strings(r.v).let { l -> if (l.size == 1) r.opts.firstOrNull { it.first == l[0] }?.second ?: "1" else "${l.size}" }, onClick = { ask(r) }, cardListPosition = pos)
                    "acts" -> Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for ((id, label) in r.opts) Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(COUITheme.colorScheme.surfaceContainer).clickable { m.act(id) }.padding(vertical = 10.dp, horizontal = 2.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Symbol(accentOf(id), size = 21.dp, tint = COUITheme.colorScheme.primary); Text(label, fontSize = 11.sp, lineHeight = 13.sp, textAlign = TextAlign.Center, maxLines = 2)
                        }
                    }
                    "do" -> ArrowPreference(title = r.label, summary = r.sub, startAction = start, onClick = { ask(r) }, cardListPosition = pos)
                }
            }
        }
    }
}

@Composable
private fun Sheets(m: Maker, sheet: Sheet?, s: MkState?, close: () -> Unit, addFont: () -> Unit) {
    var kept by remember { mutableStateOf<Sheet?>(null) }
    if (sheet != null) kept = sheet
    val k = kept ?: return
    // the row as it is now: the editor answers while the sheet is open
    val all = s?.let { it.face + it.night + it.sel?.groups.orEmpty().flatMap { g -> g.rows } }.orEmpty()
    fun now(r: MkRow) = all.firstOrNull { it.k == r.k } ?: r
    Solid {
        GreySheet(show = sheet != null, title = when (k) { is Sheet.Colour -> k.row.label; is Sheet.Stops -> k.row.label; is Sheet.Font -> "Font"; is Sheet.Icons -> "Icon"; is Sheet.Many -> k.row.label }, onDismissRequest = close) {
            when (k) {
                is Sheet.Colour -> {
                    val r = now(k.row)
                    var c by remember(k) { mutableStateOf(hex(r.v)) }
                    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = PageDefaults.CardGutter).padding(bottom = 20.dp)) { ColourPicker(c, r.none) { x -> c = x; m.set(r.k, x?.let { code(it) }) } }
                }
                is Sheet.Stops -> androidx.compose.runtime.key(k) {
                    val first = remember { stops(now(k.row).v) }
                    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = PageDefaults.CardGutter).padding(bottom = 20.dp)) { if (first.size > 1) GradientEditor(first) { l -> m.set(k.row.k, l.map { listOf(code(it.first), it.second) }) } }
                }
                is Sheet.Font -> {
                    val r = now(k.row)
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 520.dp), contentPadding = PaddingValues(bottom = 20.dp)) {
                        item { GroupCard { ArrowPreference(title = "Add Your Own Font", summary = "A .ttf, .otf or .woff file", startAction = { Icon(COUIIcons.Add, contentDescription = null, tint = COUITheme.colorScheme.primary, modifier = Modifier.size(22.dp)) }, onClick = addFont, cardListPosition = cardListPositionOf(0, 1)) } }
                        m.fonts.groupBy { it.cat }.forEach { (cat, l) ->
                            item(key = "f$cat") { SectionHeader(cat) }
                            item(key = "l$cat") { GroupCard { l.forEachIndexed { i, f -> FontRow(m, f, f.id == r.v, cardListPositionOf(i, l.size)) { m.set("font", f.id) } } } }
                        }
                    }
                }
                is Sheet.Icons -> {
                    val r = now(k.row)
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 520.dp), contentPadding = PaddingValues(bottom = 20.dp)) {
                        m.icons.groupBy { it.cat }.forEach { (cat, l) ->
                            item(key = "i$cat") { SectionHeader(cat) }
                            itemsIndexed(l.chunked(6), key = { n, _ -> "$cat$n" }) { _, row ->
                                Row(Modifier.fillMaxWidth().padding(horizontal = PageDefaults.CardGutter).padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    for (x in row) Box(Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(16.dp)).background(if (x.id == r.v) COUITheme.colorScheme.primary else COUITheme.colorScheme.surfaceContainer).clickable(onClickLabel = x.name) { m.set(r.k, x.id) }, contentAlignment = Alignment.Center) { Icon(x.vector, contentDescription = x.name, tint = if (x.id == r.v) Color.White else COUITheme.colorScheme.onSurface, modifier = Modifier.size(26.dp)) }
                                    repeat(6 - row.size) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                        }
                    }
                }
                is Sheet.Many -> {
                    val r = now(k.row)
                    var on by remember(k) { mutableStateOf(strings(r.v)) }
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 520.dp), contentPadding = PaddingValues(bottom = 20.dp)) {
                        r.sub?.let { t -> item { Text(t, fontSize = 13.sp, color = COUITheme.colorScheme.onSurfaceSecondary, modifier = Modifier.padding(horizontal = PageDefaults.TextGutter).padding(bottom = 12.dp)) } }
                        item { GroupCard { r.opts.forEachIndexed { i, (id, name) -> CheckboxPreference(title = name, summary = if (r.k != "@group" && on.firstOrNull() == id) "First" else null, checked = id in on, onCheckedChange = { x -> val n = if (x) on + id else on - id; if (n.isNotEmpty()) { on = n; m.set(r.k, n) } }, cardListPosition = cardListPositionOf(i, r.opts.size)) } } }
                    }
                }
            }
        }
    }
}

@Composable
private fun FontRow(m: Maker, f: MkFont, on: Boolean, pos: CardListPosition, pick: () -> Unit) {
    val ctx = LocalContext.current
    val family = remember(f.id) {
        try {
            val b = if (f.file == null) android.graphics.Typeface.Builder(ctx.assets, "web/fonts/${f.id}.ttf") else if (f.file.extension in setOf("ttf", "otf")) android.graphics.Typeface.Builder(f.file) else null
            val t = b?.setFontVariationSettings("'wght' 600")?.build()
            if (t != null) FontFamily(t) else null
        } catch (_: Exception) {
            null
        }
    }
    ArrowPreference(
        title = f.name, cardListPosition = pos, onClick = pick,
        endActions = {
            Text("12:34", fontSize = 20.sp, fontFamily = family, maxLines = 1, color = if (on) COUITheme.colorScheme.primary else COUITheme.colorScheme.onSurface)
            if (f.own) ToolbarIcon(COUIIcons.Delete, "Delete Font", { m.deleteFont(f) })
        },
    )
}
