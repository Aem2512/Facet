package com.facet.band

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.BitmapFactory
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.facet.band.link.Cloud
import com.facet.band.link.Keys
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.LinearProgressIndicator
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.basic.cardListPositionOf
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Copy
import io.github.suqi8.coui.kmp.icon.extended.Delete
import io.github.suqi8.coui.kmp.icon.extended.Lock
import io.github.suqi8.coui.kmp.icon.extended.Notes
import io.github.suqi8.coui.kmp.icon.extended.Ok
import io.github.suqi8.coui.kmp.icon.extended.Refresh
import io.github.suqi8.coui.kmp.icon.extended.Report
import io.github.suqi8.coui.kmp.icon.extended.SearchDevice
import io.github.suqi8.coui.kmp.icon.extended.Send
import io.github.suqi8.coui.kmp.icon.extended.Stopwatch
import io.github.suqi8.coui.kmp.icon.extended.Unlock
import io.github.suqi8.coui.kmp.preference.ArrowPreference
import io.github.suqi8.coui.kmp.squircle.SquircleShape
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.tianli0.coui17.patterns.ActionTone
import io.github.tianli0.coui17.patterns.BackArrow
import io.github.tianli0.coui17.patterns.ConfirmDialog
import io.github.tianli0.coui17.patterns.FormDialog
import io.github.tianli0.coui17.patterns.GroupCard
import io.github.tianli0.coui17.patterns.Page
import io.github.tianli0.coui17.patterns.PageDefaults
import io.github.tianli0.coui17.patterns.PanelSheet
import io.github.tianli0.coui17.patterns.SectionHeader
import io.github.tianli0.coui17.patterns.SmallButton
import io.github.tianli0.coui17.patterns.TextInput
import io.github.tianli0.coui17.patterns.ToolbarIcon
import io.github.tianli0.coui17.patterns.pageContainerColor
import io.github.tianli0.coui17.patterns.pageFlingBehavior
import io.github.tianli0.coui17.patterns.pageListPadding
import io.github.tianli0.coui17.patterns.pageScroll
import io.github.tianli0.coui17.patterns.rememberPageListState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private fun mark(icon: ImageVector, color: Long): @Composable () -> Unit = {
    Box(Modifier.size(30.dp).background(Color(color), SquircleShape(8.dp)), contentAlignment = Alignment.Center) { Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp)) }
}

/** The owner's band: choosing it, its key, and what's on it. */
@Composable
fun MyBandPage(host: MainActivity, my: MyBand, signIn: () -> Unit, back: () -> Unit) {
    var asked by remember { mutableStateOf(0) }
    val allow = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { asked++; my.look() }
    val turnOn = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { my.look() }
    var typing by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }
    var forgetting by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<OnBand?>(null) }
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(host.resumed) { my.look() }
    // whoever has a Band 7 gets the faces made for it
    LaunchedEffect(my.paired) { if (my.paired.any { it.seven }) host.samples7() }
    val bandOf = my.pending?.let { my.bandFor(it) }
    val allowed = remember(host.resumed, my.paired, asked) { my.allowed }
    val has = remember(my.keys, my.mac) { my.hasKey(my.mac) }
    val working = my.job is Job.Working

    Page(title = "My Band", onBack = { my.pending = null; back() }, immersive = true) {
        LazyColumn(state = rememberPageListState(), modifier = Modifier.fillMaxWidth().pageScroll(), contentPadding = pageListPadding(), flingBehavior = pageFlingBehavior()) {
            my.pending?.let { f ->
                item(key = "pending") {
                    GroupCard(Modifier.animateItem()) {
                        ArrowPreference(
                            title = "Install ${f.name}", enabled = bandOf != null && my.hasKey(bandOf.mac) && !working && allowed,
                            summary = if (bandOf == null && allowed && my.paired.isNotEmpty()) "It's made for ${f.device.ifEmpty { "another band" }}, which isn't paired here." else if (bandOf != null && my.hasKey(bandOf.mac) && allowed) "On ${bandOf.short}" else "First set up your band below. Once.",
                            startAction = mark(COUIIcons.Send, 0xFF2F7DF6), onClick = { my.pending = null; my.install(f) }, cardListPosition = cardListPositionOf(0, 1),
                        )
                    }
                }
            }
            item(key = "h1") { SectionHeader("Band") }
            item(key = "bands") {
                GroupCard {
                    when {
                        !allowed -> ArrowPreference(title = "Allow Nearby Devices", summary = "So Facet can talk to your band over Bluetooth", startAction = mark(COUIIcons.SearchDevice, 0xFF2F7DF6), onClick = { allow.launch("android.permission.BLUETOOTH_CONNECT") }, cardListPosition = cardListPositionOf(0, 1))
                        !my.bluetoothOn -> ArrowPreference(title = "Turn On Bluetooth", startAction = mark(COUIIcons.SearchDevice, 0xFF2F7DF6), onClick = { try { turnOn.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) } catch (_: Exception) { } }, cardListPosition = cardListPositionOf(0, 1))
                        my.paired.isEmpty() -> ArrowPreference(title = "No Band Found", summary = "Pair it with this phone in Mi Fitness first, then tap here.", startAction = mark(COUIIcons.SearchDevice, 0xFF6B7280), onClick = { my.look() }, cardListPosition = cardListPositionOf(0, 1))
                        else -> my.paired.forEachIndexed { i, b ->
                            ArrowPreference(
                                title = b.short, summary = if (b.works) null else "Not yet: Band 7, 9, 10 and 11 work so far", statusText = if (b.mac == my.mac && b.works) "Selected" else null, enabled = b.works,
                                startAction = mark(COUIIcons.Stopwatch, if (b.works) 0xFF18A999 else 0xFF6B7280), onClick = { my.choose(b) }, cardListPosition = cardListPositionOf(i, my.paired.size),
                            )
                        }
                    }
                }
            }
            item(key = "h2") { SectionHeader("Pairing Key") }
            item(key = "key") {
                GroupCard {
                    ArrowPreference(title = "Sign In with Xiaomi", summary = if (has) "Done. The key is saved encrypted on this phone, so you don't sign in again." else "On Xiaomi's own page, once. Facet gets the band's key and forgets the account.", statusText = if (has) "Key saved" else null, startAction = mark(if (has) COUIIcons.Unlock else COUIIcons.Lock, 0xFFF2682A), onClick = signIn, cardListPosition = cardListPositionOf(0, if (has) 3 else 2))
                    ArrowPreference(title = "Enter the Key", summary = "32 digits, if you already have it", startAction = mark(COUIIcons.Notes, 0xFF7A5CF0), enabled = my.current != null, onClick = { text = ""; typing = true }, cardListPosition = cardListPositionOf(1, if (has) 3 else 2))
                    if (has) ArrowPreference(title = "Forget the Key", startAction = mark(COUIIcons.Delete, 0xFFE5483B), onClick = { forgetting = true }, cardListPosition = cardListPositionOf(2, 3))
                }
            }
            item(key = "h3") { SectionHeader("On the Band") }
            item(key = "faces") {
                val l = my.faces.orEmpty()
                GroupCard {
                    ArrowPreference(
                        title = if (my.faces == null) "Show Its Faces" else "Read Again", summary = my.info?.let { "Battery ${it.battery}%, software ${it.firmware}" }, enabled = my.ready && !working, statusText = (my.job as? Job.Working)?.takeIf { it.face == null }?.step,
                        startAction = mark(COUIIcons.Refresh, 0xFF12A150), onClick = { my.refresh() }, cardListPosition = cardListPositionOf(0, l.size + 1),
                    )
                    l.forEachIndexed { i, f ->
                        ArrowPreference(
                            title = f.name.ifBlank { f.id }, statusText = if (f.current) "In use" else null, enabled = !working, onClick = { if (!f.current) my.use(f.id) },
                            endActions = { if (f.removable && !f.current) ToolbarIcon(COUIIcons.Delete, "Remove", { removing = f }, enabled = !working) }, cardListPosition = cardListPositionOf(i + 1, l.size + 1),
                        )
                    }
                }
            }
            item(key = "h4") { SectionHeader("If It Can't Connect") }
            item(key = "help") {
                val rows = if (my.hasFitness) 2 else 1
                GroupCard {
                    if (my.hasFitness) ArrowPreference(title = "Mi Fitness Settings", summary = "The band talks to one app at a time. Tap Force Stop there, install, then open Mi Fitness again. If that isn't enough, turn its Nearby devices permission off and on.", startAction = mark(COUIIcons.Report, 0xFFE5903B), onClick = { my.fitnessSettings(host) }, cardListPosition = cardListPositionOf(0, rows))
                    ArrowPreference(title = "Copy Log", summary = "What happened, without keys or addresses", statusText = if (copied) "Copied" else null, startAction = mark(COUIIcons.Copy, 0xFF3C4657), onClick = { host.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Facet", my.log())); copied = true }, cardListPosition = cardListPositionOf(rows - 1, rows))
                }
            }
        }
    }
    Solid {
        FormDialog(show = typing, title = "Pairing Key", confirmText = "Save", confirmEnabled = Keys.parse(text) != null, cancelText = "Cancel", onConfirm = { if (my.saveKey(my.mac, text)) { typing = false; text = "" } }, onDismiss = { typing = false; text = "" }) {
            TextInput(value = text, onValueChange = { text = it }, label = "32 digits and letters a to f", showClearButton = true)
        }
    }
    Solid { ConfirmDialog(show = forgetting, title = "Forget the key?", message = "Facet can't reach the band until you sign in or enter it again.", confirmText = "Forget", cancelText = "Cancel", destructive = true, onConfirm = { my.forget(); forgetting = false }, onDismiss = { forgetting = false }) }
    Solid { ConfirmDialog(show = removing != null, title = "Remove from the band?", message = "The file in your Library stays.", confirmText = "Remove", cancelText = "Cancel", destructive = true, onConfirm = { removing?.let { my.remove(it.id) }; removing = null }, onDismiss = { removing = null }) }
}

/** Xiaomi's own sign-in page. Afterwards the band's key is fetched, and everything about the account is deleted. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SignInPage(my: MyBand, done: () -> Unit, back: () -> Unit) {
    val scope = rememberCoroutineScope()
    var place by remember { mutableStateOf("account.xiaomi.com") }
    var status by remember { mutableStateOf<String?>(null) }            // while fetching, or what went wrong
    var busy by remember { mutableStateOf(false) }
    var round by remember { mutableStateOf(0) }
    fun clear() { CookieManager.getInstance().apply { removeAllCookies(null); flush() }; WebStorage.getInstance().deleteAllData() }
    fun check(v: WebView) {
        val c = CookieManager.getInstance().getCookie("https://account.xiaomi.com/pass/serviceLogin")
        if (busy || !Cloud.signedIn(c)) return
        busy = true
        status = "Getting your band's key…"
        val agent = v.settings.userAgentString
        v.stopLoading()
        scope.launch {
            val r = withContext(Dispatchers.IO) { try { Result.success(Cloud.devices(c, agent) { my.note(it) }) } catch (e: Exception) { my.note("sign-in: ${e.javaClass.simpleName}"); Result.failure(e) } }
            clear()
            val l = r.getOrNull()
            l?.forEach { d -> if (d.mac.isNotBlank()) { my.saveKey(d.mac, d.key); my.saveName(d.mac, d.name) } }
            my.look()
            when {
                l == null -> { status = if (r.exceptionOrNull() is Cloud.NoEntry) "Xiaomi didn't accept the sign-in. Try again." else "Xiaomi's service can't be reached. Try again later."; busy = false; round++ }
                my.current?.let { b -> l.any { it.mac.equals(b.mac, true) } } == true || (l.isNotEmpty() && my.current == null) -> done()
                l.size == 1 && my.current != null && l[0].mac.isBlank() -> { my.saveKey(my.mac, l[0].key); done() }
                else -> { status = if (l.isEmpty()) "This account has no band with a key. Is the band in Mi Fitness with this account?" else "The key of this band isn't in this account."; busy = false; round++ }
            }
        }
    }
    DisposableEffect(Unit) { clear(); onDispose { clear() } }
    Column(Modifier.fillMaxSize().background(pageContainerColor()).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            BackArrow(back)
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text("Sign In with Xiaomi", fontSize = 17.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) { Icon(COUIIcons.Lock, contentDescription = null, tint = COUITheme.colorScheme.onSurfaceSecondary, modifier = Modifier.size(12.dp)); Text(place, fontSize = 12.sp, color = COUITheme.colorScheme.onSurfaceSecondary, maxLines = 1) }
            }
        }
        AnimatedContent(status, transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) }, label = "status") { s ->
            if (s != null) Text(s, fontSize = 14.sp, modifier = Modifier.fillMaxWidth().padding(horizontal = PageDefaults.TextGutter, vertical = 10.dp)) else Spacer(Modifier.fillMaxWidth())
        }
        Box(Modifier.weight(1f).fillMaxWidth().navigationBarsPadding().imePadding()) {
            val seen by animateFloatAsState(if (busy) 0f else 1f, tween(260), label = "page")
            androidx.compose.runtime.key(round) {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            // without a fixed size, a page that measures itself by the screen's height gets 0 and stays empty
                            layoutParams = android.view.ViewGroup.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT)
                            setBackgroundColor(android.graphics.Color.WHITE)
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                                    val ok = r.url.scheme == "https" && Cloud.ours(r.url.host)
                                    if (!ok && r.isForMainFrame) status = "Only Xiaomi's own sign-in works here: use your Xiaomi ID, phone number or e-mail."
                                    return !ok
                                }
                                override fun onPageStarted(v: WebView, u: String?, i: android.graphics.Bitmap?) { place = android.net.Uri.parse(u.orEmpty()).host ?: place; check(v) }
                                override fun onPageFinished(v: WebView, u: String?) = check(v)
                            }
                            loadUrl("${Cloud.SIGN_IN}&_locale=${Locale.getDefault().language}_${Locale.getDefault().country}")
                        }
                    },
                    onRelease = { it.stopLoading(); it.destroy() },
                    modifier = Modifier.fillMaxSize().alpha(seen),
                )
            }
        }
    }
}

/** Sending a face: progress, then what came of it. */
@Composable
fun InstallSheet(my: MyBand, setUp: () -> Unit) {
    val ctx = LocalContext.current
    val view = LocalView.current
    val now = my.job?.takeIf { it.face != null || it is Job.Failed }
    var last by remember { mutableStateOf<Job?>(null) }
    if (now != null) last = now
    val j = last ?: return
    DisposableEffect(now != null) { view.keepScreenOn = now != null; onDispose { view.keepScreenOn = false } }
    val pic = remember(j.face?.id) { j.face?.let { f -> try { BitmapFactory.decodeFile(Library.preview(ctx, f.id).path)?.asImageBitmap() } catch (_: Exception) { null } } }
    Solid {
        PanelSheet(show = now != null, title = if (j.face != null) "Install on Band" else "My Band", onDismissRequest = { my.cancel() }) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                if (j.face != null) Box(Modifier.height(210.dp).aspectRatio(212f / 520f, matchHeightConstraintsFirst = true).clip(RoundedCornerShape(50)).background(Color.Black)) { if (pic != null) Image(pic, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize()) }
                AnimatedContent(j, contentKey = { it::class to (it as? Job.Working)?.step }, transitionSpec = { fadeIn(tween(240)) togetherWith fadeOut(tween(160)) }, label = "job") { s ->
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        when (s) {
                            is Job.Working -> {
                                val p = (my.job as? Job.Working)?.percent ?: s.percent
                                Text(s.step + if (p != null && p < 99) " $p%" else "", fontSize = 17.sp, fontWeight = FontWeight.Medium)
                                LinearProgressIndicator(progress = p?.let { it / 100f }, modifier = Modifier.fillMaxWidth())
                                Text("Keep the band close and Facet open.", fontSize = 13.sp, color = COUITheme.colorScheme.onSurfaceSecondary)
                                SmallButton("Cancel", { my.cancel() })
                            }
                            is Job.Done -> {
                                Icon(COUIIcons.Ok, contentDescription = null, tint = Color(0xFF34C759), modifier = Modifier.size(34.dp))
                                Text("${s.face?.name} is on your band", fontSize = 17.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
                                if (my.hasFitness) Text("Open Mi Fitness to connect it again.", fontSize = 13.sp, color = COUITheme.colorScheme.onSurfaceSecondary, textAlign = TextAlign.Center)
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { if (my.hasFitness) SmallButton("Open Mi Fitness", { my.cancel(); my.openFitness(ctx) }); SmallButton("Done", { my.cancel() }, tone = ActionTone.Primary) }
                            }
                            is Job.Failed -> {
                                Icon(COUIIcons.Report, contentDescription = null, tint = Color(0xFFFF9F0A), modifier = Modifier.size(34.dp))
                                Text(s.title, fontSize = 17.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
                                Text(s.help, fontSize = 14.sp, color = COUITheme.colorScheme.onSurfaceSecondary, textAlign = TextAlign.Center)
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    if (s.taken && my.hasFitness) SmallButton("Mi Fitness Settings", { my.fitnessSettings(ctx) })
                                    if (s.key) SmallButton("My Band", { my.cancel(); my.pending = s.face; setUp() })
                                    SmallButton("Try Again", { val f = s.face; my.job = null; if (f != null) my.install(f) else my.refresh() }, tone = ActionTone.Primary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
