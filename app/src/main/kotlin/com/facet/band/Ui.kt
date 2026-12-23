package com.facet.band

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.suqi8.coui.kmp.basic.BottomFloatingNavigationBar
import io.github.suqi8.coui.kmp.basic.BottomFloatingNavigationBarItem
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.blur.LocalBackdrop
import io.github.suqi8.coui.kmp.blur.LocalBlurEnabled
import io.github.suqi8.coui.kmp.blur.isRuntimeShaderSupported
import io.github.suqi8.coui.kmp.blur.layerBackdrop
import io.github.suqi8.coui.kmp.blur.rememberLayerBackdrop
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Album
import io.github.suqi8.coui.kmp.icon.extended.Edit
import io.github.suqi8.coui.kmp.icon.extended.ChevronForward
import io.github.suqi8.coui.kmp.icon.extended.GridView
import io.github.suqi8.coui.kmp.icon.extended.Hide
import io.github.suqi8.coui.kmp.icon.extended.Image
import io.github.suqi8.coui.kmp.icon.extended.Import
import io.github.suqi8.coui.kmp.icon.extended.Info
import io.github.suqi8.coui.kmp.icon.extended.Layers
import io.github.suqi8.coui.kmp.icon.extended.Ok
import io.github.suqi8.coui.kmp.icon.extended.Recent
import io.github.suqi8.coui.kmp.icon.extended.Refresh
import io.github.suqi8.coui.kmp.icon.extended.Reset
import io.github.suqi8.coui.kmp.icon.extended.RotateLeft
import io.github.suqi8.coui.kmp.icon.extended.ScreenCapture
import io.github.suqi8.coui.kmp.icon.extended.Settings as SettingsIcon
import io.github.suqi8.coui.kmp.icon.extended.Send
import io.github.suqi8.coui.kmp.icon.extended.Share
import io.github.suqi8.coui.kmp.icon.extended.Show
import io.github.suqi8.coui.kmp.icon.extended.Stopwatch
import io.github.suqi8.coui.kmp.icon.extended.Timer
import io.github.suqi8.coui.kmp.icon.extended.Tune
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.tianli0.coui17.patterns.Accent
import io.github.tianli0.coui17.patterns.COUI17Theme
import io.github.tianli0.coui17.patterns.ChoiceDialog
import io.github.tianli0.coui17.patterns.ChoiceEntry
import io.github.tianli0.coui17.patterns.LocalBottomBarSpace
import io.github.tianli0.coui17.patterns.LocalIsDarkTheme
import io.github.tianli0.coui17.patterns.ThemeMode
import io.github.tianli0.coui17.patterns.floatingHalo
import io.github.tianli0.coui17.patterns.pageContainerColor

enum class Tab { Band, Faces, Data, Settings }
enum class Sub { Maker, MyBand, SignIn, Inspect, Look, Updates, Notes, Licenses }

/** Everything the one button on the Band page can do. */
enum class Act(val title: String, val icon: ImageVector) {
    Sleep("Wake / Always-On", COUIIcons.Show),
    Next("Next Face", COUIIcons.ChevronForward),
    Random("Random Face", COUIIcons.Album),
    Lapse("Time-Lapse", COUIIcons.Stopwatch),
    Hour("Add 1 Hour", COUIIcons.Recent),
    Ten("Add 10 Minutes", COUIIcons.Timer),
    Now("Back to Now", COUIIcons.Reset),
    Save("Save Picture", COUIIcons.ScreenCapture),
    SaveFace("Save Face Only", COUIIcons.Image),
    Share("Share Picture", COUIIcons.Share),
    Edit("Edit Face", COUIIcons.Edit),
    Spin("Spin the Band", COUIIcons.RotateLeft),
    Flat("3D / Flat View", COUIIcons.Layers),
    Data("Random Data", COUIIcons.Tune),
    Restart("Restart Face", COUIIcons.Refresh),
    Inspect("Inspect Face", COUIIcons.Info),
    Add("Import Faces", COUIIcons.Import),
    Install("Install on Band", COUIIcons.Send),
    None("Nothing", COUIIcons.Hide),
}

fun act(name: String, d: Act) = Act.entries.firstOrNull { it.name == name } ?: d

@Composable
fun FacetApp(host: MainActivity, band: Band) {
    var theme by remember { mutableStateOf(Prefs.str(host, "theme", "system")) }
    val mode = when (theme) { "dark" -> ThemeMode.Dark; "light" -> ThemeMode.Light; else -> ThemeMode.System }
    var own by remember { mutableStateOf(Prefs.str(host, "accent", "")) }
    val accent = remember(own, host.resumed) { hex(own)?.let { shades(it) } ?: phoneAccent(host) }
    COUI17Theme(mode = mode, accent = accent, platformMaterials = true) {
        Shell(host, band, theme, { theme = it; Prefs.set(host, "theme", it); host.bars(it) }, own) { own = it; Prefs.set(host, "accent", it) }
    }
}

/** The phone's own accent: Android's palette, else the one of the maker's theme. */
private fun phoneAccent(c: android.content.Context): Accent {
    try { return Accent(Color(c.getColor(android.R.color.system_accent1_600)), Color(c.getColor(android.R.color.system_accent1_300))) } catch (_: Throwable) { }
    return try {
        val v = android.util.TypedValue()
        if (android.view.ContextThemeWrapper(c, android.R.style.Theme_DeviceDefault).theme.resolveAttribute(android.R.attr.colorAccent, v, true)) shades(Color(v.data)) else Accent.Blue
    } catch (_: Throwable) {
        Accent.Blue
    }
}
/** One colour, dark enough for white letters on it by day and light enough to stand out at night. */
private fun shades(c: Color): Accent {
    val h = FloatArray(3)
    android.graphics.Color.colorToHSV(c.toArgb(), h)
    fun fit(ok: (Float) -> Boolean, step: () -> Unit): Color { var n = 0; while (!ok(Color(android.graphics.Color.HSVToColor(h)).luminance()) && n++ < 60) step(); return Color(android.graphics.Color.HSVToColor(h)) }
    val day = fit({ it < 0.42f }) { h[2] = (h[2] - 0.02f).coerceAtLeast(0f) }
    android.graphics.Color.colorToHSV(c.toArgb(), h)
    val night = fit({ it in 0.13f..0.62f }) { if (Color(android.graphics.Color.HSVToColor(h)).luminance() > 0.62f) h[2] -= 0.02f else if (h[2] < 1f) h[2] = minOf(1f, h[2] + 0.03f) else h[1] = (h[1] - 0.02f).coerceAtLeast(0f) }
    return Accent(day, night)
}

@Composable
private fun Shell(host: MainActivity, band: Band, theme: String, setTheme: (String) -> Unit, accent: String, setAccent: (String) -> Unit) {
    var tab by rememberSaveable { mutableStateOf(Tab.Band) }
    var sub by rememberSaveable { mutableStateOf<Sub?>(null) }
    val dark = LocalIsDarkTheme.current
    val page = pageContainerColor()
    val conf = LocalConfiguration.current
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val panel = conf.screenHeightDp.dp * 0.56f                      // the Data page's list; the band sits above it
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { host.import(it) }
    val pick = { picker.launch(arrayOf("*/*")) }

    LaunchedEffect(dark, band.ready) { band.theme(dark) }
    LaunchedEffect(band.ready) { if (band.ready) host.next() }
    LaunchedEffect(Unit) {
        if (band.maker.state == null) band.maker.tidy()
        band.maker.load()
        band.mine.library = { band.faces }
        band.maker.openNew = { id -> if (band.maker.open(id)) sub = Sub.Maker }
        // a finished face goes straight onto the band
        band.maker.built = { f -> sub = null; tab = Tab.Band; band.open(f.id); band.say(band.maker.checks?.firstOrNull { !it.ok }?.msg ?: "Built and in your Library", 5000) }
    }
    LaunchedEffect(host.goHome) { if (host.goHome > 0) { sub = null; tab = Tab.Band } }
    LaunchedEffect(host.toUpdates) { if (host.toUpdates > 0) { tab = Tab.Settings; sub = Sub.Updates } }
    LaunchedEffect(tab, sub, top, nav) {
        if (tab == Tab.Data && sub == null) band.layout("peek", (top + 6.dp).value.toInt(), (panel + 6.dp).value.toInt())
        else if (tab == Tab.Band) band.layout("home", (top + 84.dp).value.toInt(), (nav + 176.dp).value.toInt())
        if (tab != Tab.Band && band.editing) band.edit(false)
        // inspecting keeps the face running, so its numbers are real
        band.showing((sub == null && (tab == Tab.Band || tab == Tab.Data)) || sub == Sub.Inspect || sub == Sub.Maker || !band.shown || sub == Sub.Look)
    }
    BackHandler(enabled = (sub != null && sub != Sub.Maker) || tab != Tab.Band || band.editing) {
        when {
            sub == Sub.SignIn -> sub = Sub.MyBand
            sub != null -> { band.mine.pending = null; sub = null }
            band.editing -> band.edit(false)
            else -> tab = Tab.Band
        }
    }

    /** Sends a face to the real band, after setting that up if needed. */
    fun install(f: Face) {
        band.mine.look()
        val b = band.mine.bandFor(f)
        if (band.mine.allowed && b != null && band.mine.hasKey(b.mac)) band.mine.install(f) else { band.mine.pending = f; if (b != null) band.mine.choose(b); sub = Sub.MyBand }
    }
    fun run(a: Act) {
        when (a) {
            Act.Sleep -> band.toggleScreen()
            Act.Next -> band.step(1)
            Act.Random -> band.random()
            Act.Lapse -> if (band.speed > 1) band.goLive() else { band.speed(600); band.say("10 minutes a second") }
            Act.Hour -> band.addMinutes(60)
            Act.Ten -> band.addMinutes(10)
            Act.Now -> band.goLive()
            Act.Save -> band.shot("band")
            Act.SaveFace -> band.shot("face")
            Act.Share -> { host.sharePicture = true; band.shot("band") }
            Act.Edit -> if (band.slots.isEmpty()) band.say("This face has nothing to edit") else band.edit(!band.editing)
            Act.Spin -> band.spin()
            Act.Flat -> band.flat(!band.flat)
            Act.Data -> band.randomData()
            Act.Restart -> band.restart()
            Act.Inspect -> sub = Sub.Inspect
            Act.Add -> pick()
            Act.Install -> band.face?.let { install(it) } ?: band.say("Open a face first")
            Act.None -> {}
        }
    }

    val backdrop = if (isRuntimeShaderSupported()) rememberLayerBackdrop { drawRect(page); drawContent() } else null
    Box(Modifier.fillMaxSize().background(page)) {
        // the 3D page stays alive under every tab
        val seen by animateFloatAsState(if (band.shown) 1f else 0f, tween(500), label = "band")
        key(band.generation) {
            AndroidView(factory = { band.view(it) }, onRelease = { band.release(it) }, modifier = Modifier.fillMaxSize().graphicsLayer { alpha = seen })
        }
        Box(Modifier.fillMaxSize().then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier)) {
            CompositionLocalProvider(LocalBlurEnabled provides true, LocalBottomBarSpace provides if (sub == null) nav + 96.dp else 0.dp) {
                // every page is found again the way it was left
                val kept = rememberSaveableStateHolder()
                AnimatedContent(
                    targetState = sub to tab,
                    transitionSpec = {
                        if (initialState.first != targetState.first) {
                            val push = targetState.first != null
                            val o = spring<IntOffset>(dampingRatio = 1f, stiffness = 380f)
                            (slideInHorizontally(o) { if (push) it / 4 else -it / 4 } + fadeIn()) togetherWith
                                (slideOutHorizontally(o) { if (push) -it / 4 else it / 4 } + fadeOut())
                        } else {
                            fadeIn(tween(240)) togetherWith fadeOut(tween(180))
                        }
                    },
                    label = "page",
                ) { (s, t) ->
                    kept.SaveableStateProvider(if (s != null) "sub $s" else "tab $t") { when (s) {
                        Sub.Maker -> MakerPage(host, band) { sub = null }
                        Sub.MyBand -> MyBandPage(host, band.mine, { sub = Sub.SignIn }) { sub = null }
                        Sub.SignIn -> SignInPage(band.mine, { sub = Sub.MyBand }) { sub = Sub.MyBand }
                        Sub.Inspect -> InspectPage(host, band) { sub = null }
                        Sub.Look -> LookPage(band) { sub = null }
                        Sub.Updates -> UpdatesPage(host) { sub = null }
                        Sub.Notes -> NotesPage { sub = null }
                        Sub.Licenses -> LicensesPage { sub = null }
                        null -> when (t) {
                            Tab.Band -> BandPage(band, { sub = Sub.Inspect }, pick, ::run)
                            Tab.Faces -> FacesPage(host, band, pick, { id -> if (id != band.current) band.open(id); tab = Tab.Band }, { id -> if (band.maker.open(id)) sub = Sub.Maker }, ::install) { id ->
                                if (id != band.current) band.open(id)
                                sub = Sub.Inspect
                            }
                            Tab.Data -> DataPage(band, panel)
                            Tab.Settings -> SettingsPage(host, band, theme, setTheme, accent, setAccent) { sub = it }
                        }
                    } }
                }
            }
        }
        AnimatedVisibility(
            visible = sub == null,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Box(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars).padding(bottom = 12.dp), contentAlignment = Alignment.Center) {
                CompositionLocalProvider(LocalBackdrop provides backdrop, LocalBlurEnabled provides true) {
                    BottomFloatingNavigationBar {
                        BottomFloatingNavigationBarItem(tab == Tab.Band, { tab = Tab.Band }, COUIIcons.Stopwatch, "Band")
                        BottomFloatingNavigationBarItem(tab == Tab.Faces, { tab = Tab.Faces }, COUIIcons.GridView, "Faces")
                        BottomFloatingNavigationBarItem(tab == Tab.Data, { tab = Tab.Data }, COUIIcons.Tune, "Data")
                        BottomFloatingNavigationBarItem(tab == Tab.Settings, { tab = Tab.Settings }, COUIIcons.SettingsIcon, "Settings")
                    }
                }
            }
        }
        InstallSheet(band.mine) { sub = Sub.MyBand }
        // editing a face like on the band: tap a frame, choose what it shows
        val asked = band.slots.firstOrNull { it.ref == band.askSlot }
        var last by remember { mutableStateOf<Slot?>(null) }
        if (asked != null) last = asked
        last?.let { s ->
            Solid {
                ChoiceDialog(
                    show = asked != null,
                    title = "Show Here",
                    entries = s.options.mapIndexed { i, n -> ChoiceEntry(i, OPTION[n] ?: n) },
                    selected = s.sel,
                    onSelect = { band.slot(s.ref, it) },
                    onDismiss = { band.askSlot = null },
                )
            }
        }
    }
}

private val OPTION = mapOf("NOOP" to "Nothing", "Heartrate" to "Heart Rate", "StandUp" to "Standing", "SpO2" to "Blood Oxygen", "Calorie" to "Calories", "Sport" to "Workout")

/** Dialogs get a solid panel: always readable over the moving band, and no blur to redraw behind them. */
@Composable
fun Solid(content: @Composable () -> Unit) = CompositionLocalProvider(LocalBlurEnabled provides false, content = content)

// ---------------------------------------------------------------- the Band page

@Composable
private fun BandPage(band: Band, inspect: () -> Unit, pick: () -> Unit, run: (Act) -> Unit) {
    val ctx = LocalView.current.context
    var tap by remember { mutableStateOf(act(Prefs.str(ctx, "act", ""), Act.Sleep)) }
    val twice = remember { act(Prefs.str(ctx, "act2", ""), Act.None) }
    var choose by remember { mutableStateOf(false) }
    val hint = remember { val n = Prefs.int(ctx, "opened", 0); Prefs.set(ctx, "opened", n + 1); n < 3 }
    val dim = COUITheme.colorScheme.onSurfaceSecondary
    val empty = band.ready && band.faces.isEmpty() && !band.loading

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxWidth().statusBarsPadding().padding(top = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // the name is also the way into the face's details
            AnimatedContent(
                band.face?.name.orEmpty(),
                transitionSpec = { fadeIn(tween(300)) togetherWith fadeOut(tween(220)) },
                label = "name",
                modifier = Modifier.clip(RoundedCornerShape(50)).clickable(enabled = band.face != null, onClick = inspect).padding(horizontal = 18.dp, vertical = 5.dp),
            ) { Text(it, fontSize = 20.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            val line = band.note ?: when {
                band.editing -> "Tap a frame to change it"
                band.state == "AOD" -> "Always-on display"
                band.speed > 1 -> "×${band.speed}"
                !band.live -> "Set time"
                hint && band.shown -> "Hold the button to change what it does"
                else -> ""
            }
            AnimatedContent(line, transitionSpec = { fadeIn(tween(300)) togetherWith fadeOut(tween(300)) }, label = "note") {
                Text(it, fontSize = 13.sp, color = dim, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(horizontal = 32.dp))
            }
        }
        AnimatedVisibility(empty, enter = fadeIn(tween(400)), exit = fadeOut(tween(250)), modifier = Modifier.align(Alignment.Center)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("No faces yet", fontSize = 20.sp, fontWeight = FontWeight.Medium)
                Text("Import a .bin or .face file, or a zip with faces inside", fontSize = 14.sp, color = dim)
            }
        }
        Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 98.dp)) {
            val a = when { empty -> Act.Add; band.editing -> null; else -> tap }
            ActionButton(
                label = when {
                    a == null -> "Done"
                    a == Act.Sleep -> if (band.state == "ON") "Always-On" else "Wake"
                    a == Act.Lapse && band.speed > 1 -> "Back to Now"
                    a == Act.Flat -> if (band.flat) "3D View" else "Flat View"
                    else -> a.title
                },
                icon = a?.icon ?: COUIIcons.Ok,
                twice = twice != Act.None && a != null && !empty,
                onTap = { if (a == null) band.edit(false) else if (empty) pick() else run(a) },
                onTwice = { run(twice) },
                onHold = { choose = true },
            )
        }
    }
    Solid {
        ChoiceDialog(
            show = choose,
            title = "Action Button",
            entries = Act.entries.filter { it != Act.None }.map { ChoiceEntry(it, it.title, icon = it.icon) },
            selected = tap,
            onSelect = { tap = it; Prefs.set(ctx, "act", it.name) },
            onDismiss = { choose = false },
        )
    }
}

@Composable
private fun ActionButton(label: String, icon: ImageVector, twice: Boolean, onTap: () -> Unit, onTwice: () -> Unit, onHold: () -> Unit) {
    val view = LocalView.current
    var down by remember { mutableStateOf(false) }
    val press by animateFloatAsState(if (down) 0.94f else 1f, spring(dampingRatio = 0.62f, stiffness = 520f), label = "press")
    val tap by rememberUpdatedState(onTap)
    val dbl by rememberUpdatedState(onTwice)
    val hold by rememberUpdatedState(onHold)
    val shape = RoundedCornerShape(50)
    Row(
        Modifier
            .graphicsLayer { scaleX = press; scaleY = press }
            .floatingHalo(shape)
            .clip(shape)
            .background(COUITheme.colorScheme.surfaceContainer)
            .pointerInput(twice) {
                detectTapGestures(
                    onPress = { down = true; tryAwaitRelease(); down = false },
                    onTap = { view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK); tap() },
                    onDoubleTap = if (twice) ({ view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK); dbl() }) else null,
                    onLongPress = { view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); hold() },
                )
            }
            .semantics { role = Role.Button; onClick(label) { tap(); true } }
            .padding(horizontal = 24.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AnimatedContent(icon to label, transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) }, label = "action") { (i, l) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(i, contentDescription = null, tint = COUITheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Text(l, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}
