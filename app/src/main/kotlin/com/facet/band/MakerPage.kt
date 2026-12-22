package com.facet.band

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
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
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.suqi8.coui.kmp.basic.CardListPosition
import io.github.suqi8.coui.kmp.basic.Chip
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.TabRow
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.basic.cardListPositionOf
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Add
import io.github.suqi8.coui.kmp.icon.extended.ChevronBackward
import io.github.suqi8.coui.kmp.icon.extended.ChevronForward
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
import io.github.suqi8.coui.kmp.preference.SliderPreference
import io.github.suqi8.coui.kmp.preference.SwitchPreference
import io.github.suqi8.coui.kmp.preference.WindowDropdownPreference
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.tianli0.coui17.patterns.ActionTone
import io.github.tianli0.coui17.patterns.BackArrow
import io.github.tianli0.coui17.patterns.ConfirmDialog
import io.github.tianli0.coui17.patterns.EmptyMessage
import io.github.tianli0.coui17.patterns.FormDialog
import io.github.tianli0.coui17.patterns.GlassMenu
import io.github.tianli0.coui17.patterns.GroupCard
import io.github.tianli0.coui17.patterns.LocalOnPageColor
import io.github.tianli0.coui17.patterns.MenuEntry
import io.github.tianli0.coui17.patterns.PageDefaults
import io.github.tianli0.coui17.patterns.PanelSheet
import io.github.tianli0.coui17.patterns.SectionHeader
import io.github.tianli0.coui17.patterns.SmallButton
import io.github.tianli0.coui17.patterns.TextInput
import io.github.tianli0.coui17.patterns.ToolbarIcon
import io.github.tianli0.coui17.patterns.pageContainerColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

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
    data class Font(val row: MkRow) : Sheet
    data class Icons(val row: MkRow) : Sheet
    data class Many(val row: MkRow) : Sheet
}

/** Keeps touches on empty spots from reaching the face behind. */
private fun Modifier.solid() = pointerInput(Unit) { detectTapGestures { } }

@Composable
fun MakerPage(host: MainActivity, band: Band, back: () -> Unit) {
    val m = band.maker
    val s = m.state
    val density = LocalDensity.current
    val screen = LocalConfiguration.current.screenHeightDp
    var big by rememberSaveable { mutableStateOf(false) }
    var part by rememberSaveable { mutableIntStateOf(0) }
    var group by remember { mutableStateOf("Content") }
    var sheet by remember { mutableStateOf<Sheet?>(null) }
    val tall by animateFloatAsState(if (big) 0.66f else 0.43f, spring(dampingRatio = 1f, stiffness = 320f), label = "panel")
    val scope = rememberCoroutineScope()
    var target by remember { mutableStateOf("asset") }
    val one = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u -> if (u != null) scope.launch { withContext(Dispatchers.IO) { m.takePictures(listOf(u)) }.firstOrNull()?.let { m.set(target, it) } ?: run { m.problem = "This picture could not be read." } } }
    val many = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(48)) { l -> if (l.isNotEmpty()) scope.launch { val p = withContext(Dispatchers.IO) { m.takePictures(l) }; if (p.isEmpty()) m.problem = "These pictures could not be read." else m.set(target, p) } }
    val font = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) scope.launch { val id = withContext(Dispatchers.IO) { m.takeFont(u) }; if (id == null) m.problem = "This isn't a font file (.ttf, .otf, .woff)." else { m.fontsChanged(); m.set("font", id) } } }
    val leave = { if (sheet != null) sheet = null else if (s?.sel != null) m.act("select") else back() }

    BackHandler { leave() }
    DisposableEffect(Unit) { onDispose { m.close() } }
    LaunchedEffect(s?.sel?.id) { val g = s?.sel?.groups.orEmpty(); if (g.none { it.name == group }) group = g.firstOrNull()?.name ?: "Content"; sheet = null }
    // closing the list of a group's parts selects the group
    var bonding by remember { mutableStateOf(false) }
    LaunchedEffect(sheet) { val b = (sheet as? Sheet.Many)?.row?.k == "@group"; if (bonding && !b) m.act("grouped"); bonding = b }
    LaunchedEffect(m.focus) { if (m.focus > 0) group = s?.sel?.groups?.firstOrNull()?.name ?: group }
    LaunchedEffect(m.problem) { if (m.problem != null) { kotlinx.coroutines.delay(5200); m.problem = null } }

    fun ask(r: MkRow) {
        when (r.t) {
            "color" -> sheet = Sheet.Colour(r)
            "font" -> sheet = Sheet.Font(r)
            "icon" -> sheet = Sheet.Icons(r)
            "multi" -> sheet = Sheet.Many(r)
            "image" -> { target = r.k; one.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
            "images" -> { target = r.k; many.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().solid().statusBarsPadding().height(56.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            BackArrow(back)
            Text(s?.name.orEmpty(), fontSize = 18.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = 10.dp))
            ToolbarIcon(COUIIcons.Undo, "Undo", { m.act("undo") }, enabled = s?.undo == true)
            ToolbarIcon(COUIIcons.Redo, "Redo", { m.act("redo") }, enabled = s?.redo == true)
            Spacer(Modifier.width(6.dp))
            SmallButton("Try It", { m.build() }, tone = ActionTone.Primary, loading = m.building, enabled = s != null)
        }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            TabRow(tabs = listOf("Wake", "Always-On"), selectedTabIndex = if (s?.aod == true) 1 else 0, onTabSelected = { m.show(it == 1) }, modifier = Modifier.width(230.dp))
        }
        // the face itself is on the page behind; this only leaves room for it
        Box(
            Modifier.weight(1f).fillMaxWidth().onGloballyPositioned { c ->
                val b = c.boundsInRoot()
                val h = c.parentLayoutCoordinates?.size?.height ?: 0
                m.insets(with(density) { b.top.toDp() }.value.roundToInt(), with(density) { (h - b.bottom).coerceAtLeast(0f).toDp() }.value.roundToInt())
            },
            contentAlignment = Alignment.BottomCenter,
        ) {
            androidx.compose.animation.AnimatedVisibility(m.problem != null, enter = fadeIn(tween(220)), exit = fadeOut(tween(220))) {
                Text(m.problem.orEmpty(), fontSize = 13.sp, textAlign = TextAlign.Center, color = Color.White, modifier = Modifier.padding(16.dp).background(Color(0xE6C23B30), RoundedCornerShape(16.dp)).padding(horizontal = 16.dp, vertical = 10.dp))
            }
        }
        val keys = with(density) { WindowInsets.ime.getBottom(density).toDp() }              // the panel stands on the keyboard
        Column(Modifier.fillMaxWidth().height(maxOf((screen * tall).dp, if (keys > 0.dp) minOf(keys + 200.dp, (screen * 0.72f).dp) else 0.dp)).solid().clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(pageContainerColor())) {
            Box(
                Modifier.fillMaxWidth().height(22.dp).clickable { big = !big }.pointerInput(Unit) { detectVerticalDragGestures { _, d -> if (d < -6) big = true else if (d > 6) big = false } },
                contentAlignment = Alignment.Center,
            ) { Box(Modifier.size(36.dp, 4.dp).background(COUITheme.colorScheme.onSurface.copy(alpha = 0.2f), CircleShape)) }
            CompositionLocalProvider(LocalOnPageColor provides true) {
                AnimatedContent(s?.sel?.id, transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(140)) }, label = "panel", modifier = Modifier.weight(1f).imePadding()) { id ->
                    val e = s?.sel?.takeIf { it.id == id }
                    if (id != null) { if (e != null) Element(m, s, e, group, { group = it }, ::ask) else Spacer(Modifier.fillMaxSize()) } else Overview(m, s, part, { part = it }, ::ask)
                }
            }
        }
    }
    Sheets(m, sheet, s, { sheet = null }) { font.launch(arrayOf("font/*", "application/x-font-ttf", "application/x-font-otf", "application/font-woff", "application/octet-stream", "*/*")) }
    // after Try It: what the maker noticed, if anything
}

@Composable
private fun Overview(m: Maker, s: MkState?, part: Int, setPart: (Int) -> Unit, ask: (MkRow) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        TabRow(tabs = listOf("Add", "Layers", "Face"), selectedTabIndex = part, onTabSelected = setPart, modifier = Modifier.fillMaxWidth().padding(horizontal = PageDefaults.CardGutter).padding(bottom = 8.dp))
        val pad = PaddingValues(bottom = 40.dp, top = 4.dp)
        when (part) {
            0 -> LazyColumn(Modifier.fillMaxSize(), contentPadding = pad) {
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
            1 -> LazyColumn(Modifier.fillMaxSize(), contentPadding = pad) {
                val l = s?.layers.orEmpty()
                if (l.isEmpty()) item { EmptyMessage(title = if (s?.aod == true) "Nothing here yet" else "The face is empty", subtitle = "Add something, and it shows up here.") }
                s?.bond?.let { b -> item { GroupCard { ArrowPreference(title = b.label, summary = "Then they move and resize together", startAction = { Icon(COUIIcons.Layers, contentDescription = null, tint = COUITheme.colorScheme.primary, modifier = Modifier.size(22.dp)) }, onClick = { ask(b) }, cardListPosition = cardListPositionOf(0, 1)) } } }
                item { if (l.isNotEmpty()) GroupCard { l.forEachIndexed { i, x -> LayerRow(m, x, cardListPositionOf(i, l.size)) } } }
                if (s?.aod == true) item { Text("Parts from Wake stay linked: move or change them there, and they follow here. The eye shows or hides a part.", fontSize = 13.sp, color = COUITheme.colorScheme.onSurfaceSecondary, modifier = Modifier.padding(horizontal = PageDefaults.TextGutter)) }
            }
            else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = pad) {
                item { Rows(m, "face", s?.face.orEmpty(), ask) }
                item { SectionHeader("Always-On") }
                item { Rows(m, "night", s?.night.orEmpty(), ask) }
                item { SectionHeader("Before You Install") }
                item {
                    LaunchedEffect(s?.aod, part) { m.check() }
                    val c = m.checks
                    GroupCard { Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (c == null) Text("Checking…", fontSize = 14.sp) else c.forEach { x ->
                            Row { Icon(if (x.ok) COUIIcons.Ok else COUIIcons.Report, contentDescription = null, tint = if (x.ok) Color(0xFF34C759) else Color(0xFFFF9F0A), modifier = Modifier.size(20.dp)); Text(x.msg, fontSize = 14.sp, modifier = Modifier.padding(start = 10.dp)) }
                        }
                    } }
                }
                item { Text("Try It builds the real file, puts it in your Library and opens it on the 3D band. From there you can share it to the app you install faces with.", fontSize = 13.sp, color = COUITheme.colorScheme.onSurfaceSecondary, modifier = Modifier.padding(horizontal = PageDefaults.TextGutter)) }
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
        startAction = { (if (x.group) COUIIcons.Layers else m.icon(x.icon)?.vector)?.let { Icon(it, contentDescription = null, tint = COUITheme.colorScheme.onSurface.copy(alpha = dim), modifier = Modifier.padding(start = if (x.inside) 18.dp else 0.dp).size(22.dp)) } },
        endActions = { ToolbarIcon(if (x.hidden) COUIIcons.Hide else COUIIcons.Show, if (x.hidden) "Show" else "Hide", { m.act("eye", x.id) }) },
        onClick = { if (x.hidden) m.act("eye", x.id) else m.act("select", x.id) }, cardListPosition = pos,
    )
}

@Composable
private fun Element(m: Maker, s: MkState, e: MkSel, group: String, setGroup: (String) -> Unit, ask: (MkRow) -> Unit) {
    var more by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            ToolbarIcon(COUIIcons.ChevronBackward, "All Parts", { m.act("select") })
            Column(Modifier.weight(1f).padding(horizontal = 6.dp)) {
                Text(e.name, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val sub = when { e.linked && e.changed -> "Linked to Wake, changed here"; e.linked -> "Linked to Wake"; e.only -> "Only on Always-On"; e.lock -> "Locked"; else -> null }
                if (sub != null) Text(sub, fontSize = 11.sp, color = COUITheme.colorScheme.onSurfaceSecondary, maxLines = 1)
            }
            ToolbarIcon(COUIIcons.ChevronBackward, "To the Front", { m.act("up") }, Modifier.rotate(90f))
            ToolbarIcon(COUIIcons.ChevronForward, "To the Back", { m.act("down") }, Modifier.rotate(90f))
            ToolbarIcon(COUIIcons.Copy, "Duplicate", { m.act("dup") })
            ToolbarIcon(COUIIcons.Delete, "Delete", { m.act("del") })
        }
        if (e.type == "group") Spacer(Modifier.height(8.dp)) else LazyRow(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp), contentPadding = PaddingValues(horizontal = PageDefaults.CardGutter), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(e.groups, key = { it.name }) { g -> Chip(selected = g.name == group, onClick = { setGroup(g.name) }, label = g.name) }
        }
        val rows = (e.groups.firstOrNull { it.name == group } ?: e.groups.firstOrNull())?.rows.orEmpty()
        val list = rememberLazyListState()
        LaunchedEffect(group) { list.scrollToItem(0) }
        LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(bottom = 40.dp)) {
            item { Rows(m, e.id, rows, ask) }
            if (group == "Place" || e.groups.size == 1) item {
                val acts = buildList {
                    add(Triple(if (e.lock) "Unlock" else "Lock in Place", if (e.lock) COUIIcons.Unlock else COUIIcons.Lock, "lock"))
                    if (e.linked && e.changed) add(Triple("Same as on Wake Again", COUIIcons.Undo, "relink"))
                    if (e.linked) add(Triple("Unlink from Wake", COUIIcons.Copy, "unlink"))
                    if (e.only) add(Triple("Copy to Wake", COUIIcons.Copy, "toWake"))
                }
                GroupCard { acts.forEachIndexed { i, (t, ic, a) -> ArrowPreference(title = t, startAction = { Icon(ic, contentDescription = null, tint = COUITheme.colorScheme.onSurface, modifier = Modifier.size(20.dp)) }, onClick = { m.act(a) }, cardListPosition = cardListPositionOf(i, acts.size)) } }
            }
        }
    }
}

private fun number(v: Any?): Float = (v as? Number)?.toFloat() ?: 0f
private fun hex(v: Any?): Color? = try { (v as? String)?.let { Color(android.graphics.Color.parseColor(it)) } } catch (_: Exception) { null }
private fun strings(v: Any?): List<String> = (v as? org.json.JSONArray)?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty()

/** Settings as the editor describes them. */
@Composable
private fun Rows(m: Maker, owner: String, rows: List<MkRow>, ask: (MkRow) -> Unit) {
    if (rows.isEmpty()) return
    GroupCard {
        rows.forEachIndexed { i, r ->
            val pos = cardListPositionOf(i, rows.size)
            androidx.compose.runtime.key(owner, r.k, r.label) {
                when (r.t) {
                    "slider" -> {
                        var drag by remember { mutableFloatStateOf(Float.NaN) }
                        val v = if (drag.isNaN()) number(r.v) else drag
                        val text = if (r.step < 1f) String.format(Locale.US, "%.1f", v) else v.roundToInt().toString()
                        SliderPreference(
                            value = v.coerceIn(r.min, r.max), valueRange = r.min..r.max, title = r.label, valueText = text + r.unit,
                            onValueChange = { val x = ((it - r.min) / r.step).roundToInt() * r.step + r.min; if (x != v) { drag = x; m.set(r.k, x) } },
                            onValueChangeFinished = { drag = Float.NaN }, cardListPosition = pos,
                        )
                    }
                    "switch" -> SwitchPreference(checked = r.v == true, onCheckedChange = { m.set(r.k, it) }, title = r.label, summary = r.sub, cardListPosition = pos)
                    "pick" -> WindowDropdownPreference(items = r.opts.map { it.second }, selectedIndex = r.opts.indexOfFirst { it.first == r.v?.toString() }.coerceAtLeast(0), title = r.label, onSelectedIndexChange = { m.set(r.k, r.opts[it].first) }, cardListPosition = pos)
                    "text" -> {
                        val given = (r.v as? String).orEmpty()
                        var t by remember { mutableStateOf(given) }
                        var sent by remember { mutableStateOf(given) }
                        LaunchedEffect(given) { if (given != sent) { t = given; sent = given } }
                        TextInput(value = t, onValueChange = { t = it; sent = it; m.set(r.k, it) }, label = r.label, singleLine = !r.many, modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp))
                    }
                    "color" -> ArrowPreference(title = r.label, summary = r.sub, endActions = { Swatch(hex(r.v), 28) }, onClick = { ask(r) }, cardListPosition = pos)
                    "font" -> ArrowPreference(title = r.label, statusText = m.fonts.firstOrNull { it.id == r.v }?.name ?: "Google Sans Flex", onClick = { ask(r) }, cardListPosition = pos)
                    "icon" -> ArrowPreference(title = r.label, endActions = { m.icon(r.v as? String)?.let { Icon(it.vector, contentDescription = null, tint = COUITheme.colorScheme.onSurface, modifier = Modifier.size(24.dp)) } }, onClick = { ask(r) }, cardListPosition = pos)
                    "image" -> ArrowPreference(title = r.label, statusText = if (r.v == null) "Choose" else "Change", onClick = { ask(r) }, cardListPosition = pos)
                    "images" -> ArrowPreference(title = r.label, statusText = strings(r.v).size.let { if (it == 0) "Choose" else "$it pictures" }, onClick = { ask(r) }, cardListPosition = pos)
                    "multi" -> ArrowPreference(title = r.label, summary = r.sub, statusText = strings(r.v).let { l -> if (l.size == 1) r.opts.firstOrNull { it.first == l[0] }?.second ?: "1" else "${l.size}" }, onClick = { ask(r) }, cardListPosition = pos)
                    "nudge" -> Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 10.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(r.label, fontSize = 16.sp, modifier = Modifier.weight(1f))
                        ToolbarIcon(COUIIcons.ChevronBackward, "Left", { m.act("nudge", "l") }); ToolbarIcon(COUIIcons.ChevronForward, "Right", { m.act("nudge", "r") })
                        ToolbarIcon(COUIIcons.ChevronBackward, "Up", { m.act("nudge", "u") }, Modifier.rotate(90f)); ToolbarIcon(COUIIcons.ChevronForward, "Down", { m.act("nudge", "d") }, Modifier.rotate(90f))
                    }
                    "do" -> ArrowPreference(title = r.label, summary = r.sub, onClick = { m.act(r.k.removePrefix("@")) }, cardListPosition = pos)
                }
            }
        }
    }
}

@Composable
private fun Swatch(c: Color?, size: Int, on: Boolean = false, pick: (() -> Unit)? = null) {
    val line = if (on) COUITheme.colorScheme.primary else COUITheme.colorScheme.onSurface.copy(alpha = 0.18f)
    Box(Modifier.size(size.dp).clip(CircleShape).then(if (pick != null) Modifier.clickable(onClick = pick) else Modifier).border(if (on) 3.dp else 1.dp, line, CircleShape).padding(if (on) 5.dp else 2.dp).background(c ?: Color.Transparent, CircleShape), contentAlignment = Alignment.Center) {
        if (c == null) Icon(COUIIcons.Hide, contentDescription = null, tint = COUITheme.colorScheme.onSurfaceSecondary, modifier = Modifier.size((size / 2).dp))
    }
}

private val HUES = listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)

/** A bar of colours with a knob; tap or drag it. */
@Composable
private fun ColourBar(name: String, at: Float, colors: List<Color>, knob: Color, change: (Float) -> Unit) {
    val set by rememberUpdatedState(change)
    BoxWithConstraints(Modifier.fillMaxWidth().height(32.dp).semantics { contentDescription = name }) {
        val px = with(LocalDensity.current) { maxWidth.toPx() }
        val r = with(LocalDensity.current) { 16.dp.toPx() }
        var x by remember { mutableFloatStateOf(0f) }
        fun to(p: Float) { x = p; set(((p - r) / (px - 2 * r)).coerceIn(0f, 1f)) }
        Box(
            Modifier.fillMaxSize().clip(CircleShape).background(Brush.horizontalGradient(colors, startX = r, endX = px - r))
                .draggable(rememberDraggableState { to(x + it) }, Orientation.Horizontal, startDragImmediately = true, onDragStarted = { to(it.x) }),
        )
        Box(Modifier.offset { IntOffset((at.coerceIn(0f, 1f) * (px - 2 * r)).roundToInt(), 0) }.size(32.dp).padding(2.dp).background(Color.Black.copy(alpha = 0.3f), CircleShape).padding(1.dp).background(Color.White, CircleShape).padding(3.dp).background(knob, CircleShape))
    }
}

/** Hue, strength and brightness, and the colour's code to type or copy. */
@Composable
private fun Mixer(color: Color, change: (Color) -> Unit) {
    fun parts(c: Color) = FloatArray(3).also { android.graphics.Color.colorToHSV(c.toArgb(), it) }
    fun code(c: Color) = String.format("#%06X", c.toArgb() and 0xFFFFFF)
    val first = remember { parts(color) }
    var h by remember { mutableFloatStateOf(first[0]) }
    var s by remember { mutableFloatStateOf(first[1]) }
    var v by remember { mutableFloatStateOf(first[2]) }
    var text by remember { mutableStateOf(code(color)) }
    val mine = Color.hsv(h.coerceIn(0f, 360f), s.coerceIn(0f, 1f), v.coerceIn(0f, 1f))
    // a colour picked elsewhere moves the sliders; grey and black keep the hue they came from
    LaunchedEffect(color) { if (color.toArgb() != mine.toArgb()) { val p = parts(color); if (p[1] > 0f && p[2] > 0f) h = p[0]; s = p[1]; v = p[2] }; if (hex(text)?.toArgb() != color.toArgb()) text = code(color) }
    fun send() = change(Color.hsv(h.coerceIn(0f, 360f), s.coerceIn(0f, 1f), v.coerceIn(0f, 1f)))
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        val hue = Color.hsv(h.coerceIn(0f, 360f), 1f, 1f)
        ColourBar("Hue", h / 360f, HUES, hue) { h = it * 360f; send() }
        ColourBar("Strength", s, listOf(Color.White, hue), Color.hsv(h.coerceIn(0f, 360f), s.coerceIn(0f, 1f), 1f)) { s = it; send() }
        ColourBar("Brightness", v, listOf(Color.Black, Color.hsv(h.coerceIn(0f, 360f), s.coerceIn(0f, 1f), 1f)), mine) { v = it; send() }
        TextInput(value = text, onValueChange = { t -> text = t.trim().take(7); val x = text.removePrefix("#"); if (x.length == 6) hex("#$x")?.let { change(it) } }, label = "Colour Code", singleLine = true, modifier = Modifier.fillMaxWidth())
    }
}

private val COLORS = listOf(
    0xFFFFFFFF, 0xFFC7CCD6, 0xFF8E8E93, 0xFF2A2D33, 0xFF000000, 0xFFFF453A, 0xFFFF8D28, 0xFFFFD60A, 0xFF34D759, 0xFF00E4C8, 0xFF5AC8FA, 0xFF0A84FF, 0xFF5E5CE6, 0xFFBF5AF2, 0xFFFF375F, 0xFFD8B98C,
)

@Composable
private fun Sheets(m: Maker, sheet: Sheet?, s: MkState?, close: () -> Unit, addFont: () -> Unit) {
    val ctx = LocalContext.current
    var kept by remember { mutableStateOf<Sheet?>(null) }
    if (sheet != null) kept = sheet
    val k = kept ?: return
    // the row as it is now: the editor answers while the sheet is open
    val all = s?.let { it.face + it.night + it.sel?.groups.orEmpty().flatMap { g -> g.rows } }.orEmpty()
    fun now(r: MkRow) = all.firstOrNull { it.k == r.k } ?: r
    Solid {
        PanelSheet(show = sheet != null, title = when (k) { is Sheet.Colour -> k.row.label; is Sheet.Font -> "Font"; is Sheet.Icons -> "Icon"; is Sheet.Many -> k.row.label }, onDismissRequest = close) {
            when (k) {
                is Sheet.Colour -> {
                    val r = now(k.row)
                    var c by remember(k) { mutableStateOf(hex(r.v)) }
                    var recent by remember { mutableStateOf(Prefs.str(ctx, "colors", "").split(",").filter { it.startsWith("#") }) }
                    val send = { x: Color? -> c = x; m.set(r.k, x?.let { String.format("#%06x", it.toArgb() and 0xFFFFFF) }) }
                    DisposableEffect(k) { onDispose { c?.let { x -> val h = String.format("#%06x", x.toArgb() and 0xFFFFFF); Prefs.set(ctx, "colors", (listOf(h) + recent.filter { it != h }).take(8).joinToString(",")) } } }
                    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = PageDefaults.CardGutter).padding(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        val base = COLORS.map { Color(it) }
                        val old = recent.mapNotNull { hex(it) }.filter { x -> base.none { it.toArgb() == x.toArgb() } }
                        val l = (if (r.none) listOf<Color?>(null) else emptyList()) + base + old
                        l.chunked(7).forEach { row -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { row.forEach { x -> Swatch(x, 42, x?.toArgb() == c?.toArgb()) { send(x) } }; repeat(7 - row.size) { Spacer(Modifier.size(42.dp)) } } }
                        Mixer(c ?: Color.White) { send(it) }
                    }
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
