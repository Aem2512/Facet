package com.facet.band

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.basic.cardListPositionOf
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Alarm
import io.github.suqi8.coui.kmp.icon.extended.Download
import io.github.suqi8.coui.kmp.icon.extended.Promotions
import io.github.suqi8.coui.kmp.icon.extended.Refresh
import io.github.suqi8.coui.kmp.icon.extended.Timer
import io.github.suqi8.coui.kmp.preference.ArrowPreference
import io.github.suqi8.coui.kmp.preference.SwitchPreference
import io.github.suqi8.coui.kmp.preference.WindowDropdownPreference
import io.github.suqi8.coui.kmp.squircle.SquircleShape
import io.github.tianli0.coui17.patterns.GroupCard
import io.github.tianli0.coui17.patterns.Page
import io.github.tianli0.coui17.patterns.SectionHeader
import io.github.tianli0.coui17.patterns.pageFlingBehavior
import io.github.tianli0.coui17.patterns.pageListPadding
import io.github.tianli0.coui17.patterns.pageScroll
import io.github.tianli0.coui17.patterns.rememberPageListState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun glyph(icon: ImageVector, color: Long): @Composable () -> Unit = {
    Box(Modifier.size(30.dp).background(Color(color), SquircleShape(8.dp)), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
    }
}

/** Facet's own updates, from its GitHub releases (see Updater.java). */
@Composable
fun UpdatesPage(host: MainActivity, back: () -> Unit) {
    val scope = rememberCoroutineScope()
    val current = remember { Updater.current(host) }
    var gen by remember { mutableIntStateOf(0) }                // re-reads the saved answer after each check
    val latest = remember(gen) { Updater.latest(host) }
    val notes = remember(gen) { Updater.notes(host) }
    val checked = remember(gen) { Updater.checked(host) }
    val available = remember(gen) { Updater.available(host) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var progress by remember { mutableStateOf<String?>(null) }
    var auto by remember { mutableStateOf(Updater.auto(host)) }
    var beta by remember { mutableStateOf(Updater.beta(host)) }
    val canNotify = remember(gen, host.resumed) { Updater.canNotify(host) }

    fun check() {
        if (busy) return
        busy = true
        status = "Checking…"
        scope.launch {
            val r = withContext(Dispatchers.IO) { Updater.checkNow(host) }
            gen++
            status = when { r == null -> "Couldn't check"; Updater.newer(r, current) -> "Update available"; else -> "Up to date" }
            busy = false
        }
    }

    fun install() {
        if (busy) return
        busy = true
        progress = "Downloading…"
        scope.launch {
            val f = withContext(Dispatchers.IO) { Updater.download(host) { p -> if (p >= 0) host.runOnUiThread { if (busy) progress = "$p%" } } }
            progress = if (f == null) "Download failed" else (withContext(Dispatchers.IO) { Updater.install(host, f) } ?: "Installing…")
            busy = false
        }
    }

    Page(title = "Updates", onBack = back, immersive = true) {
        LazyColumn(state = rememberPageListState(), modifier = Modifier.fillMaxWidth().pageScroll(), contentPadding = pageListPadding(), flingBehavior = pageFlingBehavior()) {
            item {
                GroupCard {
                    ArrowPreference(title = "Check Now", summary = "Installed: ${Updater.label(current)}", statusText = status ?: if (available) "Update available" else null, startAction = glyph(COUIIcons.Refresh, 0xFF2F7DF6), onClick = { check() }, cardListPosition = cardListPositionOf(0, 2))
                    ArrowPreference(
                        title = if (available) "Install ${Updater.label(latest)}" else "Install Update",
                        summary = when {
                            available -> "Checks that it is signed with Facet's key, then Android asks you to confirm."
                            checked > 0 -> "Nothing to install. Checked " + android.text.format.DateUtils.getRelativeTimeSpanString(checked)
                            else -> "Not checked yet"
                        },
                        statusText = progress, enabled = available && !busy, startAction = glyph(COUIIcons.Download, 0xFF18A999), onClick = { install() }, cardListPosition = cardListPositionOf(1, 2),
                    )
                }
            }
            if (available && notes.isNotBlank()) {
                item { SectionHeader("What's New in ${Updater.label(latest)}") }
                item {
                    GroupCard {
                        Text(notes.lines().filter { it.isNotBlank() }.joinToString("\n") { it.trim().replace("`", "").replaceFirst("- ", "• ") }, fontSize = 14.sp, modifier = Modifier.padding(16.dp))
                    }
                }
            }
            item { SectionHeader("Automatic") }
            item {
                GroupCard {
                    val modes = listOf("off" to "Off", "1" to "Every Day", "2" to "Every 2 Days", "5" to "Every 5 Days", "7" to "Every Week")
                    WindowDropdownPreference(
                        items = modes.map { it.second }, selectedIndex = modes.indexOfFirst { it.first == auto }.coerceAtLeast(0), title = "Check by Itself",
                        onSelectedIndexChange = { i -> auto = modes[i].first; Updater.auto(host, auto) }, startAction = glyph(COUIIcons.Timer, 0xFF7A5CF0), cardListPosition = cardListPositionOf(0, 3),
                    )
                    ArrowPreference(
                        title = "Notifications", summary = "One when a new version is found", statusText = if (canNotify) "On" else "Allow", startAction = glyph(COUIIcons.Alarm, 0xFFE5483B), enabled = !canNotify,
                        onClick = { host.requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 2) }, cardListPosition = cardListPositionOf(1, 3),
                    )
                    SwitchPreference(
                        checked = beta, onCheckedChange = { beta = it; Prefs.set(host, Updater.BETA, it); Updater.betaChanged(host); status = null; check() }, title = "Beta Versions",
                        summary = "Test versions, before everyone else", startAction = glyph(COUIIcons.Promotions, 0xFFE5903B), cardListPosition = cardListPositionOf(2, 3),
                    )
                }
            }
        }
    }
}
