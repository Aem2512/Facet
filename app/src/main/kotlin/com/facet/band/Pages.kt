package com.facet.band

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.suqi8.coui.kmp.basic.CardListPosition
import io.github.suqi8.coui.kmp.basic.DatePicker
import io.github.suqi8.coui.kmp.basic.DateValue
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.SearchBar
import io.github.suqi8.coui.kmp.basic.TabRow
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.basic.cardListPositionOf
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Add
import io.github.suqi8.coui.kmp.icon.extended.Background
import io.github.suqi8.coui.kmp.icon.extended.Copy
import io.github.suqi8.coui.kmp.icon.extended.Delete
import io.github.suqi8.coui.kmp.icon.extended.File
import io.github.suqi8.coui.kmp.icon.extended.Hide
import io.github.suqi8.coui.kmp.icon.extended.Image
import io.github.suqi8.coui.kmp.icon.extended.Info
import io.github.suqi8.coui.kmp.icon.extended.Layers
import io.github.suqi8.coui.kmp.icon.extended.Notes
import io.github.suqi8.coui.kmp.icon.extended.Ok
import io.github.suqi8.coui.kmp.icon.extended.Share
import io.github.suqi8.coui.kmp.icon.extended.Recent
import io.github.suqi8.coui.kmp.icon.extended.RotateLeft
import io.github.suqi8.coui.kmp.icon.extended.Show
import io.github.suqi8.coui.kmp.icon.extended.Theme
import io.github.suqi8.coui.kmp.icon.extended.Timer
import io.github.suqi8.coui.kmp.icon.extended.Tune
import io.github.suqi8.coui.kmp.icon.extended.Update
import io.github.suqi8.coui.kmp.icon.extended.VolumeOff
import io.github.suqi8.coui.kmp.icon.extended.Send
import io.github.suqi8.coui.kmp.icon.extended.Stopwatch
import io.github.suqi8.coui.kmp.preference.ArrowPreference
import io.github.suqi8.coui.kmp.preference.SliderPreference
import io.github.suqi8.coui.kmp.preference.SwitchPreference
import io.github.suqi8.coui.kmp.preference.WindowDropdownPreference
import io.github.suqi8.coui.kmp.squircle.SquircleShape
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.tianli0.coui17.patterns.ChoiceDialog
import io.github.tianli0.coui17.patterns.ChoiceEntry
import io.github.tianli0.coui17.patterns.ConfirmDialog
import io.github.tianli0.coui17.patterns.EmptyMessage
import io.github.tianli0.coui17.patterns.FormDialog
import io.github.tianli0.coui17.patterns.GlassMenu
import io.github.tianli0.coui17.patterns.GroupCard
import io.github.tianli0.coui17.patterns.KeyValueRow
import io.github.tianli0.coui17.patterns.LazyGroupRow
import io.github.tianli0.coui17.patterns.LocalOnPageColor
import io.github.tianli0.coui17.patterns.MenuEntry
import io.github.tianli0.coui17.patterns.Page
import io.github.tianli0.coui17.patterns.PageDefaults
import io.github.tianli0.coui17.patterns.SectionHeader
import io.github.tianli0.coui17.patterns.TextInput
import io.github.tianli0.coui17.patterns.ToolbarIcon
import io.github.tianli0.coui17.patterns.pageContainerColor
import io.github.tianli0.coui17.patterns.pageFlingBehavior
import io.github.tianli0.coui17.patterns.pageListPadding
import io.github.tianli0.coui17.patterns.pageScroll
import io.github.tianli0.coui17.patterns.rememberPageListState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

@Composable
private fun PageList(state: androidx.compose.foundation.lazy.LazyListState = rememberPageListState(), content: LazyListScope.() -> Unit) {
    LazyColumn(
        state = state,
        modifier = Modifier.fillMaxWidth().pageScroll(),
        contentPadding = pageListPadding(),
        flingBehavior = pageFlingBehavior(),
        content = content,
    )
}

private fun sym(id: String, color: Long): @Composable () -> Unit = { Box(Modifier.size(30.dp).background(Color(color), SquircleShape(8.dp)), contentAlignment = Alignment.Center) { Symbol(id, size = 18.dp, tint = Color.White) } }

/** The leading glyph of a settings row: a white icon on a coloured squircle. */
private fun tile(icon: ImageVector, color: Long): @Composable () -> Unit = {
    Box(Modifier.size(30.dp).background(Color(color), SquircleShape(8.dp)), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun Note(text: String) {
    GroupCard { Text(text, fontSize = 14.sp, modifier = Modifier.padding(16.dp)) }
}

private fun size(b: Long) = if (b >= 1024 * 1024) String.format(Locale.US, "%.1f MB", b / 1048576.0) else "${(b + 512) / 1024} KB"

private fun copy(ctx: Context, text: String) = ctx.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Facet", text))

// ---------------------------------------------------------------- faces

/** The outline of a screen: a pill for bands, a rounded square for watches. */
private fun screenShape(f: Face) = GenericShape { s, _ ->
    val r = if (f.w > 0) s.width * f.r / f.w else s.width * 0.2f
    addRoundRect(RoundRect(0f, 0f, s.width, s.height, CornerRadius(r, r)))
}

@Composable
private fun rememberPreview(f: Face, version: Int): ImageBitmap? {
    val ctx = LocalContext.current
    val v by produceState<ImageBitmap?>(null, f.id, version) {
        value = withContext(Dispatchers.IO) { try { BitmapFactory.decodeFile(Library.preview(ctx, f.id).path)?.asImageBitmap() } catch (_: Exception) { null } }
    }
    return v
}

@Composable
fun FacesPage(host: MainActivity, band: Band, pick: () -> Unit, open: (String) -> Unit, design: (String) -> Unit, install: (Face) -> Unit, inspect: (String) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var part by rememberSaveable { mutableIntStateOf(0) }
    val shop = host.store
    if (part == 1) StoreLoader(shop)
    var asked by remember { mutableStateOf<Pair<Project, String>?>(null) }
    if (part == 2) LaunchedEffect(band.ready) { band.maker.load(); if (band.ready) band.maker.wantStarters() }
    var renaming by remember { mutableStateOf<Face?>(null) }
    var deleting by remember { mutableStateOf<Face?>(null) }
    var exporting by remember { mutableStateOf<Face?>(null) }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { u ->
        val f = exporting
        if (u != null && f != null) try {
            host.contentResolver.openOutputStream(u)!!.use { o -> Library.file(host, f.id).inputStream().use { it.copyTo(o) } }
            band.say("Exported")
        } catch (_: Exception) {
            band.say("The file could not be saved.")
        }
        exporting = null
    }
    val shown = band.faces.filter { query.isBlank() || it.name.contains(query.trim(), true) || it.file.contains(query.trim(), true) }
    // each part keeps its own place in its list
    val places = listOf(rememberLazyListState(), rememberLazyListState(), rememberLazyListState())
    val marks = band.mine.keys                                      // read, so the marks follow
    LaunchedEffect(host.resumed) { band.mine.look() }
    io.github.suqi8.coui.kmp.basic.BindScrollToTop(places[part])
    Page(title = "Faces", immersive = true, actions = { ToolbarIcon(COUIIcons.Add, "Import", pick) }) {
        PageList(places[part]) {
            item(key = "part") {
                TabRow(tabs = listOf("Library", "Store", "Make"), selectedTabIndex = part, onTabSelected = { part = it }, modifier = Modifier.fillMaxWidth().padding(horizontal = PageDefaults.CardGutter).padding(bottom = 6.dp))
            }
            item(key = "search") {
                SearchBar(
                    query = query, onQueryChange = { query = it }, onSearch = {}, onExpandedChange = {}, label = when (part) { 1 -> "Search the Store"; 2 -> "Search your designs"; else -> "Search faces" },
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                )
            }
            if (part == 1) {
                store(band, shop, query)
                return@PageList
            }
            if (part == 2) {
                make(band.maker, query, { p, what -> asked = p to what }, design)
                return@PageList
            }
            if (shown.isEmpty()) item(key = "empty") {
                EmptyMessage(
                    title = if (band.faces.isEmpty()) "No faces yet" else "Nothing found",
                    subtitle = if (band.faces.isEmpty()) "Get one in the Store, or tap + to import .bin, .face or zip files." else "Try another name.",
                    modifier = Modifier.animateItem(),
                )
            }
            items(shown.chunked(3), key = { r -> r.joinToString { it.id } }) { row ->
                Row(
                    Modifier.animateItem().fillMaxWidth().padding(horizontal = PageDefaults.CardGutter).padding(bottom = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    for (f in row) Box(Modifier.weight(1f)) {
                        FaceTile(
                            f, f.id == band.current, band.generationOfPics, remember(f, marks, band.mine.mac) { band.mine.mark(f) }, { install(f) }, { open(f.id) },
                            listOf(
                                MenuEntry("Install on Band", icon = COUIIcons.Send) { install(f) },
                                MenuEntry("Details", icon = COUIIcons.Info) { inspect(f.id) },
                                *(if (f.maker.isNotEmpty() && band.maker.projects.any { it.id == f.maker }) arrayOf(MenuEntry("Edit Design", icon = COUIIcons.Tune) { design(f.maker) }) else emptyArray()),
                                MenuEntry("Rename", icon = COUIIcons.Notes) { renaming = f },
                                MenuEntry("Duplicate", icon = COUIIcons.Copy) { band.duplicate(f) { e -> band.say(e ?: "Duplicated") } },
                                MenuEntry("Share", icon = COUIIcons.Share) { host.shareFace(f) },
                                MenuEntry("Export", icon = COUIIcons.File) { exporting = f; export.launch(f.file) },
                                MenuEntry("Delete", danger = true, icon = COUIIcons.Delete) { deleting = f },
                            ),
                        )
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
    StoreDetail(band, host, shop)
    LinkDetail(shop)
    MakeDialogs(band.maker, asked) { asked = null }
    var name by remember { mutableStateOf("") }
    LaunchedEffect(renaming) { renaming?.let { name = it.name } }
    Solid {
        FormDialog(
            show = renaming != null, title = "Rename", confirmText = "Save", confirmEnabled = name.isNotBlank(), cancelText = "Cancel",
            onConfirm = { renaming?.let { band.rename(it.id, name) }; renaming = null }, onDismiss = { renaming = null },
        ) { TextInput(value = name, onValueChange = { name = it }, label = "Name", showClearButton = true) }
    }
    var gone by remember { mutableStateOf("") }
    if (deleting != null) gone = deleting!!.name
    Solid {
        ConfirmDialog(
            show = deleting != null, title = "Delete $gone?", message = "The face is removed from Facet. The file you imported it from stays where it is.",
            confirmText = "Delete", cancelText = "Cancel", destructive = true,
            onConfirm = { deleting?.let { band.delete(it.id) }; deleting = null }, onDismiss = { deleting = null },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FaceTile(f: Face, on: Boolean, version: Int, mark: MyBand.Mark, apply: () -> Unit, open: () -> Unit, menu: List<MenuEntry>) {
    var more by remember { mutableStateOf(false) }
    val pic = rememberPreview(f, version)
    val shape = remember(f.id) { screenShape(f) }
    val ring by animateDpAsState(if (on) 2.dp else 0.dp, label = "ring")
    Box {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(COUITheme.colorScheme.surfaceContainer)
            .combinedClickable(onClick = open, onLongClick = { more = true }).padding(top = 14.dp, bottom = 12.dp, start = 10.dp, end = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.height(148.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier.aspectRatio(if (f.h > 0) f.w.toFloat() / f.h else 0.41f, matchHeightConstraintsFirst = f.h > f.w * 1.6f)
                    .border(ring, if (on) COUITheme.colorScheme.primary else Color.Transparent, shape).padding(4.dp).clip(shape).background(Color.Black),
            ) {
                AnimatedContent(pic, transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(160)) }, label = "preview") { p ->
                    if (p != null) Image(p, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) else Spacer(Modifier.fillMaxSize())
                }
            }
        }
        Text(f.name, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 10.dp))
        if (f.device.endsWith(" 7")) Text("Band 7", fontSize = 11.sp, maxLines = 1, color = COUITheme.colorScheme.onSurfaceSecondary)
        GlassMenu(show = more, entries = menu, onDismiss = { more = false })
    }
    // onto the real band: grey, green when it's there, orange when it's there in an older version
    val color by androidx.compose.animation.animateColorAsState(when (mark) { MyBand.Mark.New -> COUITheme.colorScheme.surfaceContainerHigh; MyBand.Mark.On -> Good; MyBand.Mark.Old -> Color(0xFFFF8D28) }, androidx.compose.animation.core.tween(300), label = "mark")
    RoundKey(
        { Fade(mark) { k -> Symbol(when (k) { MyBand.Mark.New -> "watch"; MyBand.Mark.On -> "watchok"; MyBand.Mark.Old -> "update" }, size = 17.dp, tint = if (k == MyBand.Mark.New) COUITheme.colorScheme.onSurface else Color.White) } },
        when (mark) { MyBand.Mark.New -> "Install on Band"; MyBand.Mark.On -> "On the Band. Install Again"; MyBand.Mark.Old -> "Changed. Update on Band" }, apply, Modifier.align(Alignment.TopEnd).padding(5.dp), size = 28.dp, fill = color,
    )
    }
}

// ---------------------------------------------------------------- data

@Composable
fun DataPage(band: Band, height: Dp) {
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(height)
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(panelColor()),
        ) { CompositionLocalProvider(LocalOnPageColor provides true) { SimData(band, rememberPageListState(), pageListPadding(), Modifier.pageScroll()) } }
    }
}

/** The time as the band here has it. */
@Composable
private fun simTime(band: Band): LocalDateTime {
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(500); tick++ } }
    return remember(tick, band.clockMs) { LocalDateTime.ofInstant(Instant.ofEpochMilli(band.now()), ZoneId.systemDefault()) }
}

/** Everything a face can be told: time, health, weather, the band itself. On the Data page and in the maker. */
@Composable
fun SimData(band: Band, state: androidx.compose.foundation.lazy.LazyListState, pad: androidx.compose.foundation.layout.PaddingValues, modifier: Modifier = Modifier) {
    val t = simTime(band)
    var askDate by remember { mutableStateOf(false) }
    val speeds = listOf(1 to "Real Time", 10 to "×10", 60 to "×60", 600 to "×600", 3600 to "×3600")
    LazyColumn(modifier.fillMaxWidth(), state, contentPadding = pad) {
        item {
            GroupCard {
                SwitchPreference(checked = band.live, onCheckedChange = { if (it) band.goLive() else band.addMinutes(0) }, title = "Phone's Time", startAction = sign("phone"), cardListPosition = cardListPositionOf(0, 4))
                val at = t.hour * 60 + t.minute
                SliderRow("h12", "Time", at.toFloat(), 0f, 1439f, 1f, text = { x -> val m = x.roundToInt(); String.format(Locale.US, "%02d:%02d", m / 60, m % 60) }) { val m = it.roundToInt(); band.time(m / 60, m % 60) }
                ArrowPreference(title = "Date", statusText = t.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)), startAction = sign("date"), onClick = { askDate = true }, cardListPosition = cardListPositionOf(2, 4))
                WindowDropdownPreference(items = speeds.map { it.second }, selectedIndex = speeds.indexOfFirst { it.first == band.speed }.coerceAtLeast(0), title = "Speed", startAction = sign("speed"), onSelectedIndexChange = { i -> band.speed(speeds[i].first) }, cardListPosition = cardListPositionOf(3, 4))
            }
        }
        item { SectionHeader("Health") }
        item {
            GroupCard {
                Num(band, "steps", "Steps", 0, 20000, step = 10)
                Num(band, "stepGoal", "Step Goal", 1000, 20000, step = 500)
                Num(band, "heart", "Heart Rate", 40, 200)
                Num(band, "calories", "Calories", 0, 1200)
                Num(band, "distance", "Distance", 0, 20000, " m", step = 10)
                Num(band, "sleep", "Sleep Score", 0, 100)
                Num(band, "stress", "Stress", 0, 100)
                Num(band, "spo2", "Blood Oxygen", 70, 100, "%")
                Num(band, "stand", "Standing Hours", 0, 12)
            }
        }
        item { SectionHeader("Weather") }
        item {
            GroupCard {
                WindowDropdownPreference(
                    items = Band.WEATHER.map { it.second }, selectedIndex = Band.WEATHER.indexOfFirst { it.first == band.values["weather"] }.coerceAtLeast(0), title = "Weather", startAction = sign("weather"),
                    onSelectedIndexChange = { i -> band.set("weather", Band.WEATHER[i].first) }, cardListPosition = cardListPositionOf(0, 7),
                )
                Num(band, "temp", "Temperature", -30, 50, "°")
                Num(band, "tempMax", "High", -30, 50, "°")
                Num(band, "tempMin", "Low", -30, 50, "°")
                Num(band, "humidity", "Humidity", 0, 100, "%")
                Num(band, "uv", "UV Index", 0, 11)
                Num(band, "aqi", "Air Quality", 0, 300)
            }
        }
        item { SectionHeader("Band") }
        item {
            GroupCard {
                Num(band, "battery", "Battery", 0, 100, "%")
                Flag(band, "charging", "Charging", 1, 5)
                Flag(band, "bt", "Phone Connected", 2, 5)
                Flag(band, "dnd", "Do Not Disturb", 3, 5)
                Flag(band, "lock", "Locked", 4, 5)
            }
        }
        item {
            GroupCard {
                ArrowPreference(title = "Random Values", startAction = sign("dice"), onClick = { band.randomData() }, cardListPosition = cardListPositionOf(0, 2))
                ArrowPreference(title = "Reset Values", startAction = sign("reset"), onClick = { band.setAll(Prefs.DEFAULTS) }, cardListPosition = cardListPositionOf(1, 2))
            }
        }
    }
    var date by remember { mutableStateOf(DateValue(2026, 1, 1)) }
    LaunchedEffect(askDate) { if (askDate) date = DateValue(t.year, t.monthValue, t.dayOfMonth) }
    Solid {
        FormDialog(
            show = askDate, title = "Date", confirmText = "Set", cancelText = "Cancel",
            onConfirm = { band.date(date.year, date.month, date.day); askDate = false }, onDismiss = { askDate = false },
        ) { DatePicker(value = date, onValueChange = { date = it }, yearRange = 2020..2045, modifier = Modifier.fillMaxWidth()) }
    }
}

/** The symbol in front of a row. */
private fun sign(id: String): @Composable () -> Unit = { Symbol(id, size = 21.dp, tint = COUITheme.colorScheme.primary) }

@Composable
private fun Num(band: Band, key: String, title: String, min: Int, max: Int, unit: String = "", step: Int = 1) =
    SliderRow("d_$key", title, (band.values[key] ?: min).toFloat(), min.toFloat(), max.toFloat(), step.toFloat(), unit) { band.set(key, it.roundToInt()) }

@Composable
private fun Flag(band: Band, key: String, title: String, i: Int, n: Int) {
    SwitchPreference(checked = band.values[key] == 1, onCheckedChange = { band.set(key, if (it) 1 else 0) }, title = title, startAction = sign("d_$key"), cardListPosition = cardListPositionOf(i, n))
}

// ---------------------------------------------------------------- settings

@Composable
private fun PrefSwitch(title: String, key: String, d: Boolean, pos: CardListPosition, icon: @Composable () -> Unit, summary: String? = null, change: (Boolean) -> Unit) {
    val ctx = LocalContext.current
    var v by remember(key) { mutableStateOf(Prefs.on(ctx, key, d)) }
    SwitchPreference(checked = v, onCheckedChange = { v = it; Prefs.set(ctx, key, it); change(it) }, title = title, summary = summary, startAction = icon, cardListPosition = pos)
}

@Composable
fun SettingsPage(host: MainActivity, band: Band, theme: String, setTheme: (String) -> Unit, accent: String, setAccent: (String) -> Unit, go: (Sub) -> Unit) {
    var tinting by remember { mutableStateOf(false) }
    var tap by remember { mutableStateOf(act(Prefs.str(host, "act", ""), Act.Sleep)) }
    var twice by remember { mutableStateOf(act(Prefs.str(host, "act2", ""), Act.None)) }
    var ask by remember { mutableIntStateOf(0) }
    var sleep by remember { mutableIntStateOf(Prefs.int(host, "sleep", 0)) }
    val sleeps = listOf(0 to "Never", 5 to "5 Seconds", 10 to "10 Seconds", 20 to "20 Seconds", 60 to "1 Minute")
    val themes = listOf("system" to "Follow System", "light" to "Light", "dark" to "Dark")
    val body = Prefs.str(host, "body", "black")
    val strap = Prefs.str(host, "strap", "loop")
    Page(title = "Settings", immersive = true) {
        PageList {
            item { GroupCard { ArrowPreference(title = "My Band", summary = "Install faces on the real one", onClick = { go(Sub.MyBand) }, startAction = tile(COUIIcons.Stopwatch, 0xFF18A999), cardListPosition = cardListPositionOf(0, 1)) } }
            item { SectionHeader("Action Button") }
            item {
                GroupCard {
                    ArrowPreference(title = "Tap", statusText = tap.title, onClick = { ask = 1 }, startAction = tile(tap.icon, 0xFF2F7DF6), cardListPosition = cardListPositionOf(0, 2))
                    ArrowPreference(title = "Double Tap", statusText = twice.title, onClick = { ask = 2 }, startAction = tile(twice.icon, 0xFF7A5CF0), cardListPosition = cardListPositionOf(1, 2))
                }
            }
            item { SectionHeader("Look") }
            item {
                GroupCard {
                    ArrowPreference(
                        title = "Case and Strap", statusText = "${BODIES.first { it.key == body }.name}, ${STRAPS.first { it.key == strap }.name}",
                        onClick = { go(Sub.Look) }, startAction = tile(COUIIcons.Theme, 0xFFF2682A), cardListPosition = cardListPositionOf(0, 5),
                    )
                    WindowDropdownPreference(
                        items = themes.map { it.second }, selectedIndex = themes.indexOfFirst { it.first == theme }.coerceAtLeast(0), title = "Theme",
                        onSelectedIndexChange = { setTheme(themes[it].first) }, startAction = tile(COUIIcons.Background, 0xFF3C4657), cardListPosition = cardListPositionOf(1, 5),
                    )
                    SwitchPreference(
                        checked = accent.isEmpty(), onCheckedChange = { setAccent(if (it) "" else Prefs.str(host, "accentOwn", "#ff8d28")) }, title = "Phone's Accent Colour", summary = "The colour your phone uses, if it tells apps",
                        startAction = sym("phone", 0xFF2F7DF6), cardListPosition = cardListPositionOf(2, 5),
                    )
                    ArrowPreference(title = "Own Accent Colour", startAction = sym("accent", 0xFFE0457B), endActions = { Swatch(hex(accent.ifEmpty { Prefs.str(host, "accentOwn", "#ff8d28") }), 28, accent.isNotEmpty()) }, onClick = { if (accent.isEmpty()) setAccent(Prefs.str(host, "accentOwn", "#ff8d28")); tinting = true }, cardListPosition = cardListPositionOf(2, 5))
                    SwitchPreference(
                        checked = band.flat, onCheckedChange = { band.flat(it) }, title = "Flat View", summary = "Always from the front",
                        startAction = tile(COUIIcons.Layers, 0xFF18A999), cardListPosition = cardListPositionOf(2, 5),
                    )
                    PrefSwitch("Move with the Phone", "tilt", true, cardListPositionOf(3, 5), tile(COUIIcons.RotateLeft, 0xFF12A150), "The band leans as you tilt") { band.setting("motion($it)") }
                    PrefSwitch("Sharp Pixels", "sharp", false, cardListPositionOf(4, 5), tile(COUIIcons.Image, 0xFFE0457B), "Every pixel as it is, not smoothed") { band.setting("raw($it)") }
                }
            }
            item { SectionHeader("Behaves Like the Band") }
            item {
                GroupCard {
                    WindowDropdownPreference(
                        items = sleeps.map { it.second }, selectedIndex = sleeps.indexOfFirst { it.first == sleep }.coerceAtLeast(0), title = "Always-On After",
                        onSelectedIndexChange = { i -> sleep = sleeps[i].first; Prefs.set(host, "sleep", sleep); band.setting("sleep($sleep)") },
                        startAction = tile(COUIIcons.Timer, 0xFF7A5CF0), cardListPosition = cardListPositionOf(0, 4),
                    )
                    PrefSwitch("Late Time After Waking", "late", true, cardListPositionOf(1, 4), tile(COUIIcons.Recent, 0xFF2F7DF6), "The real band wakes with the old time for a moment") { band.setting("late($it)") }
                    PrefSwitch("Vibration", "haptics", true, cardListPositionOf(2, 4), tile(COUIIcons.VolumeOff, 0xFFE5903B), "When a face asks for it") {}
                    PrefSwitch("Keep Screen On", "awake", false, cardListPositionOf(3, 4), tile(COUIIcons.Show, 0xFFD9A400)) { host.awake(it) }
                }
            }
            item { SectionHeader("For Face Makers") }
            item {
                GroupCard {
                    SwitchPreference(
                        checked = band.marks, onCheckedChange = { band.marks(it) }, title = "Show Touch Areas", summary = "Frames what can be tapped",
                        startAction = tile(COUIIcons.Tune, 0xFFE5483B), cardListPosition = cardListPositionOf(0, 2),
                    )
                    ArrowPreference(
                        title = "Inspect Face", summary = "Load, console, files and script", onClick = { go(Sub.Inspect) }, enabled = band.face != null,
                        startAction = tile(COUIIcons.Info, 0xFF3C4657), cardListPosition = cardListPositionOf(1, 2),
                    )
                }
            }
            item { SectionHeader("About") }
            item {
                GroupCard {
                    val update = remember(host.resumed) { Updater.available(host) }
                    ArrowPreference(
                        title = "Updates", statusText = if (update) Updater.label(Updater.latest(host)) else Updater.current(host), showRedDot = update,
                        onClick = { go(Sub.Updates) }, startAction = tile(COUIIcons.Update, 0xFF2F7DF6), cardListPosition = cardListPositionOf(0, 3),
                    )
                    ArrowPreference(title = "Version History", onClick = { go(Sub.Notes) }, startAction = tile(COUIIcons.Notes, 0xFF12A150), cardListPosition = cardListPositionOf(1, 3))
                    ArrowPreference(title = "Licenses", onClick = { go(Sub.Licenses) }, startAction = tile(COUIIcons.File, 0xFF6B7280), cardListPosition = cardListPositionOf(2, 3))
                }
            }
            item { Credits() }
        }
    }
    Solid {
        ChoiceDialog(
            show = ask != 0, title = if (ask == 2) "Double Tap" else "Tap", selected = if (ask == 2) twice else tap,
            entries = Act.entries.filter { ask != 1 || it != Act.None }.map { ChoiceEntry(it, it.title, icon = it.icon) },
            onSelect = { if (ask == 2) { twice = it; Prefs.set(host, "act2", it.name) } else { tap = it; Prefs.set(host, "act", it.name) } },
            onDismiss = { ask = 0 },
        )
    }
    Solid {
        GreySheet(show = tinting, title = "Accent Colour", onDismissRequest = { tinting = false }) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = PageDefaults.CardGutter).padding(bottom = 20.dp)) {
                ColourPicker(hex(accent.ifEmpty { "#ff8d28" })) { c -> if (c != null) { Prefs.set(host, "accentOwn", code(c)); setAccent(code(c)) } }
            }
        }
    }
}

@Composable
private fun Credits() {
    val ctx = LocalContext.current
    val dim = COUITheme.colorScheme.onSurfaceSecondary
    val version = remember { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }
    Column(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            Modifier.clip(RoundedCornerShape(50)).clickable {
                try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/Aem2512"))) } catch (_: Exception) {}
            }.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Image(painterResource(R.drawable.ic_github), contentDescription = "GitHub", modifier = Modifier.size(20.dp), colorFilter = ColorFilter.tint(COUITheme.colorScheme.onSurface))
            Text("Made by Emre", fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Text("@Aem2512", fontSize = 15.sp, color = dim)
        }
        Text("Facet $version · GPL-3.0", fontSize = 12.sp, color = dim)
        Text("Goes online only for the Store, updates and, if you sign in, your band's key. Faces never can. Not made by or for Xiaomi.", fontSize = 12.sp, color = dim, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 32.dp))
    }
}

// ---------------------------------------------------------------- case and strap

class Finish(val key: String, val name: String, val color: Long)

val BODIES = listOf(
    Finish("black", "Black", 0xFF26272A),
    Finish("graphite", "Graphite", 0xFF5B5E66), Finish("silver", "Silver", 0xFFD2D5DA), Finish("gold", "Gold", 0xFFD8B98C),
    Finish("rose", "Rose", 0xFFD9A79B), Finish("ceramic", "Ceramic", 0xFFF4F3F0), Finish("midnight", "Midnight", 0xFF2A3A60),
)
val STRAPS = listOf(
    Finish("loop", "Woven Black", 0xFF3A3B40), Finish("loopgrey", "Woven Grey", 0xFF8C8F96), Finish("loopnavy", "Woven Navy", 0xFF3B4B75),
    Finish("loopgreen", "Woven Green", 0xFF566B50), Finish("looporange", "Woven Orange", 0xFFC0632B), Finish("loopsand", "Woven Sand", 0xFFB5A17A),
    Finish("black", "Black", 0xFF17181B), Finish("white", "White", 0xFFE9E8E4), Finish("orange", "Orange", 0xFFF2682A), Finish("navy", "Navy", 0xFF24365F),
    Finish("green", "Green", 0xFF5D7A5C), Finish("pink", "Pink", 0xFFE7A9B4), Finish("sand", "Sand", 0xFFCDB892), Finish("purple", "Purple", 0xFF7A68B8), Finish("none", "No Strap", 0x00000000),
)

@Composable
fun LookPage(band: Band, back: () -> Unit) {
    val ctx = LocalContext.current
    var body by remember { mutableStateOf(Prefs.str(ctx, "body", "black")) }
    var strap by remember { mutableStateOf(Prefs.str(ctx, "strap", "loop")) }
    Page(title = "Case and Strap", onBack = back, immersive = true) {
        PageList {
            item { SectionHeader("Case") }
            item { GroupCard { Swatches(BODIES, body) { body = it; band.look(body, strap) } } }
            item { SectionHeader("Strap") }
            item { GroupCard { Swatches(STRAPS, strap) { strap = it; band.look(body, strap) } } }
        }
    }
}

@Composable
private fun Swatches(all: List<Finish>, on: String, pick: (String) -> Unit) {
    Column(Modifier.padding(vertical = 10.dp, horizontal = 8.dp)) {
        for (row in all.chunked(3)) Row(Modifier.fillMaxWidth()) {
            for (f in row) {
                val ring by animateDpAsState(if (f.key == on) 3.dp else 1.dp, label = "ring")
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).clickable { pick(f.key) }.padding(vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        Modifier.size(54.dp).border(ring, if (f.key == on) COUITheme.colorScheme.primary else COUITheme.colorScheme.onSurface.copy(alpha = 0.12f), CircleShape)
                            .padding(6.dp).background(Color(f.color), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { if (f.key == "none") Icon(COUIIcons.Hide, contentDescription = null, tint = COUITheme.colorScheme.onSurfaceSecondary, modifier = Modifier.size(20.dp)) }
                    Text(f.name, fontSize = 13.sp)
                }
            }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

// ---------------------------------------------------------------- inspect

@Composable
fun InspectPage(host: MainActivity, band: Band, back: () -> Unit) {
    var part by rememberSaveable { mutableIntStateOf(0) }
    val f = band.face
    val open = band.openFile
    DisposableEffect(Unit) { band.wantStats(true); onDispose { band.wantStats(false); band.openFile = null } }
    LaunchedEffect(band.current, band.shown) { band.loadFiles() }
    BackHandler(enabled = open != null) { band.openFile = null }
    Page(title = open?.name?.substringAfterLast('/') ?: f?.name ?: "Inspect", onBack = { if (open != null) band.openFile = null else back() }, immersive = true, actions = {
        if (open?.text != null) ToolbarIcon(COUIIcons.Copy, "Copy", { copy(host, open.text) })
        else if (part == 1 && open == null && band.logs.isNotEmpty()) {
            ToolbarIcon(COUIIcons.Copy, "Copy", { copy(host, band.logs.joinToString("\n") { "${it.level}: ${it.msg}" }) })
            ToolbarIcon(COUIIcons.Delete, "Clear", { band.logs.clear() })
        }
    }) {
        AnimatedContent(open, transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) }, label = "file") { file ->
            if (file != null) FileView(file) else PageList {
                item(key = "tabs") {
                    TabRow(tabs = listOf("Face", "Console", "Files"), selectedTabIndex = part, onTabSelected = { part = it }, modifier = Modifier.fillMaxWidth().padding(horizontal = PageDefaults.CardGutter).padding(bottom = 14.dp))
                }
                if (f == null) return@PageList
                when (part) {
                    0 -> about(f, band.stats)
                    1 -> console(band)
                    else -> packed(band)
                }
            }
        }
    }
}

private fun LazyListScope.about(f: Face, s: Stats) {
    fun rows(header: String, l: List<Pair<String, String>>) {
        item { SectionHeader(header) }
        item { GroupCard { l.forEachIndexed { i, (a, b) -> KeyValueRow(a, b, cardListPosition = cardListPositionOf(i, l.size)) } } }
    }
    val live = mutableListOf("Frames Drawn" to "${s.fps} a second", "Time per Frame" to "${s.ms} ms", "Longest" to "${s.peak} ms", "Pixels Drawn" to "×${s.overdraw} of the screen", "Pictures" to "${s.pics}", "Objects" to "${s.objects}")
    if (f.lua) live += listOf("Timers" to "${s.timers}", "Animations" to "${s.anims}", "Lua Memory" to "${s.luaKb} KB")
    rows("Right Now", live)
    item { Text("Time is this phone's, not the band's. Pixels Drawn and Lua Memory are what slow the real band down: keep them low.", fontSize = 13.sp, modifier = Modifier.padding(horizontal = PageDefaults.TextGutter).padding(bottom = 16.dp)) }
    rows("Face", listOf(
        "Made For" to f.device, "Screen" to "${f.w} × ${f.h}", "Kind" to if (f.lua) "Lua script" else "Native", "Always-On" to if (f.aod) "Its own" else "The band's",
        "Editable Parts" to "${f.slots}", "Pictures" to "${f.pics}", "Files" to "${f.files}", "Size" to size(f.bytes), "Face ID" to f.faceId, "File" to f.file,
    ))
}

private fun LazyListScope.console(band: Band) {
    if (band.lua) item(key = "run") {
        var line by rememberSaveable { mutableStateOf("") }
        val run = { if (line.isNotBlank()) { band.eval(line); line = "" } }
        TextInput(
            value = line, onValueChange = { line = it }, label = "Run Lua in the face",
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send, autoCorrectEnabled = false), keyboardActions = KeyboardActions(onSend = { run() }),
            modifier = Modifier.padding(horizontal = PageDefaults.CardGutter).padding(bottom = 14.dp),
        )
    }
    if (band.logs.isEmpty()) item(key = "quiet") { EmptyMessage(title = "Nothing here", subtitle = "Errors and print() from the face show up here.") }
    else item(key = "log") {
        GroupCard {
            SelectionContainer {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (l in band.logs.takeLast(200)) Text(
                        l.msg, fontSize = 12.sp, fontFamily = FontFamily.Monospace,
                        color = when (l.level) { "error" -> Color(0xFFE5483B); "warn" -> Color(0xFFD98A00); "result" -> COUITheme.colorScheme.primary; else -> COUITheme.colorScheme.onSurface },
                    )
                }
            }
        }
    }
}

private fun LazyListScope.packed(band: Band) {
    if (band.files.isEmpty()) item { EmptyMessage(title = "No packed files", subtitle = "Native faces keep their pictures inside the face itself.") }
    else itemsIndexed(band.files, key = { _, p -> p.name }) { i, p ->
        val pos = cardListPositionOf(i, band.files.size)
        LazyGroupRow(pos) {
            ArrowPreference(
                title = p.name.substringAfterLast('/'), summary = p.name.substringBeforeLast('/', "").ifEmpty { null }, statusText = size(p.size.toLong()),
                onClick = { band.loadFile(p.name) }, cardListPosition = pos,
            )
        }
    }
}

@Composable
private fun FileView(f: OpenFile) {
    val pic = remember(f) { f.png?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() } }
    // chunks of lines, and packed data tables cut short, so opening a big file stays instant (Copy gives all of it)
    val parts = remember(f) { f.text.orEmpty().lines().map { if (it.length > 300) it.take(300) + " … (${it.length} characters)" else it }.chunked(40).map { it.joinToString("\n") } }
    if (pic != null) {
        PageList {
            item {
                GroupCard {
                    Image(pic, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth().background(Color(0xFF2A2C31)).padding(16.dp).aspectRatio(pic.width.toFloat() / pic.height))
                    Text(f.size, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(12.dp))
                }
            }
        }
        return
    }
    SelectionContainer {
        PageList {
            items(parts) {
                Text(it, fontSize = 12.sp, fontFamily = FontFamily.Monospace, softWrap = false, modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp))
            }
        }
    }
}

// ---------------------------------------------------------------- about

@Composable
fun NotesPage(back: () -> Unit) {
    val ctx = LocalContext.current
    val notes = remember {
        try {
            ctx.assets.open("CHANGELOG.md").bufferedReader().use { it.readText() }.split("\n## ").drop(1).map { s ->
                s.lines().first().trim() to s.lines().drop(1).filter { it.isNotBlank() }.joinToString("\n") { it.trim().replace("`", "").replaceFirst("- ", "• ") }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
    Page(title = "Version History", onBack = back, immersive = true) {
        PageList { notes.forEach { (v, t) -> item { SectionHeader(v) }; item { Note(t) } } }
    }
}

@Composable
fun LicensesPage(back: () -> Unit) {
    Page(title = "Licenses", onBack = back, immersive = true) {
        PageList {
            item { Note("Facet is free software under the GNU GPL 3.0.") }
            item { SectionHeader("Built With") }
            item { Note("COUI17 by TIANLI0 and contributors (Apache-2.0): the ColorOS 17 interface.") }
            item { Note("three.js by its authors (MIT): the 3D band.") }
            item { Note("wasmoon by Gabriel Francisco and Lua 5.4 by Lua.org, PUC-Rio (MIT): runs the faces' scripts.") }
            item { Note("Maker fonts: 31 open fonts, each under the SIL Open Font License 1.1 (Google Fonts and DSEG by keshikan). Their licenses are in the app's source.") }
            item { Note("Material Symbols by Google (Apache-2.0): the maker's icons.") }
            item { Note("Talking to the band: worked out by the people of Gadgetbridge (AGPL-3.0), AstroBox (AGPL-3.0) and huami-token (MIT). Facet's own code for it is under the AGPL-3.0.") }
            item { Note("Smart Band 7 faces: how Zepp OS behaves was learned from ZeppPlayer and zmake by melianmiko (GPL-3.0).") }
            item { Note("band-face-viewer by hassan-xsf (MIT): its LVGL model was the starting point of Facet's.") }
            item { Note("Store faces: Hassan Shakil, Norulab, Chiaki Chen and kris-atelier (MIT), Emre and Facet (GPL-3.0). Each face names its maker and license. Community faces come from the OpenMemeBand Store by TouchTechClub, shown with their consent; they belong to the makers named with them. The AstroBox page links to free faces in their makers' own repositories and shows the makers' preview pictures from there.") }
            item { Note("Xiaomi, Mi Band and ColorOS are trademarks of their owners. Facet has no connection to them. Watch faces belong to the people who made them.") }
        }
    }
}
