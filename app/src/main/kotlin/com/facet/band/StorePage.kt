package com.facet.band

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.suqi8.coui.kmp.basic.Chip
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.basic.cardListPositionOf
import io.github.suqi8.coui.kmp.preference.ArrowPreference
import io.github.suqi8.coui.kmp.preference.WindowDropdownPreference
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.tianli0.coui17.patterns.EmptyMessage
import io.github.tianli0.coui17.patterns.ErrorState
import io.github.tianli0.coui17.patterns.GroupCard
import io.github.tianli0.coui17.patterns.LoadingState
import io.github.tianli0.coui17.patterns.PageDefaults
import io.github.tianli0.coui17.patterns.SectionHeader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What the Store part of the Faces page knows; lives as long as the activity. */
class StoreState {
    var catalog by mutableStateOf<Catalog?>(null)
    var failed by mutableStateOf(false)
    var attempt by mutableIntStateOf(0)
    var dev by mutableStateOf("band10")
    var category by mutableStateOf("")
    var detail by mutableStateOf<StoreFace?>(null)
    var fresh = false
    val community = mutableStateMapOf<String, List<StoreFace>>()   // by screen, from the OpenMemeBand Store
    private val asked = HashSet<String>()
    var ombFailed by mutableStateOf(false)

    /** Their faces for this band: what was there last time at once, then the list as it is now. */
    suspend fun community(ctx: Context, dev: String) {
        val t = Store.target(dev) ?: return
        if (t !in community) withContext(Dispatchers.IO) { Store.ombLast(ctx, t) }.takeIf { it.isNotEmpty() }?.let { community[t] = it }
        if (t in asked) return
        ombFailed = false
        try { community[t] = withContext(Dispatchers.IO) { Store.ombFetch(ctx, t) }; asked += t } catch (e: Exception) { if (e is kotlinx.coroutines.CancellationException) throw e; ombFailed = t !in community }
    }
    var links by mutableStateOf<List<LinkFace>>(emptyList())   // free faces from AstroBox: links only
    var link by mutableStateOf<LinkFace?>(null)
    private var linksFresh = false
    suspend fun links(ctx: Context) {
        if (links.isEmpty()) links = withContext(Dispatchers.IO) { Store.abLast(ctx) }
        if (linksFresh) return
        try { links = withContext(Dispatchers.IO) { Store.abFetch(ctx) }; linksFresh = true } catch (e: Exception) { if (e is kotlinx.coroutines.CancellationException) throw e }
    }
    val busy = mutableStateMapOf<String, Float>()              // file sha to progress

    fun get(host: MainActivity, f: StoreFile, name: String, slug: String? = null) {
        if (f.sha in busy) return
        busy[f.sha] = 0f
        Thread {
            var shown = 0
            val b = try {
                Store.download(f) { p -> val q = (p * 100).toInt(); if (q >= shown + 4) { shown = q; host.runOnUiThread { if (f.sha in busy) busy[f.sha] = p } } }
            } catch (_: Exception) {
                null
            }
            host.runOnUiThread {
                busy.remove(f.sha)
                if (b == null) host.band.say("$name could not be downloaded.", 6000) else { slug?.let { had(host, it, f.libraryId) }; detail = null; host.enqueue(listOf((if (slug != null) "$name.face" else f.name) to b), true) }
            }
        }.start()
    }
}

/** Which library face a Community face became, so its tile can say "Added". */
private fun hadAll(c: Context) = try { org.json.JSONObject(Prefs.str(c, "ombHad", "{}")) } catch (_: Exception) { org.json.JSONObject() }
private fun had(c: Context, slug: String, id: String) = Prefs.set(c, "ombHad", hadAll(c).put(slug, id).toString())

/** Loads the catalog while the Store is on screen: the last one at once, then a fresh one. */
@Composable
fun StoreLoader(s: StoreState) {
    val ctx = LocalContext.current
    LaunchedEffect(s.attempt, s.dev) { s.community(ctx, s.dev.ifEmpty { "band10" }) }
    LaunchedEffect(s.attempt) { s.links(ctx) }
    LaunchedEffect(s.attempt) {
        if (s.dev.isEmpty()) s.dev = "band10"
        if (s.catalog == null) s.catalog = withContext(Dispatchers.IO) { Store.last(ctx) }
        if (s.fresh) return@LaunchedEffect
        s.failed = false
        try {
            s.catalog = withContext(Dispatchers.IO) { Store.fetch(ctx) }
            s.fresh = true
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            s.failed = true
        }
    }
}

private fun web(ctx: Context, u: Uri) {
    try { ctx.startActivity(Intent(Intent.ACTION_VIEW, u)) } catch (_: Exception) {}
}

private fun shape(d: StoreDevice) = GenericShape { z, _ ->
    val r = z.width * d.r / d.w
    addRoundRect(RoundRect(0f, 0f, z.width, z.height, CornerRadius(r, r)))
}

@Composable
private fun Preview(f: StoreFace, on: StoreDevice, modifier: Modifier, aod: Boolean = false) {
    // a face for the wide screen is shown on one, whatever band is chosen
    val d = if (f.wide && on.h >= on.w * 1.7f) WIDE else on
    val ctx = LocalContext.current
    val path = if (aod && f.picAod != null) f.picAod else if (d.h < d.w * 1.7f) f.picPro ?: f.pic else f.pic
    val pic by produceState(Store.cachedPicture(path)?.asImageBitmap(), path) {
        if (value == null) value = withContext(Dispatchers.IO) { Store.picture(ctx, path) }?.asImageBitmap()
    }
    val shape = remember(d.id) { shape(d) }
    Box(modifier.aspectRatio(d.w.toFloat() / d.h, matchHeightConstraintsFirst = true).clip(shape).background(Color.Black)) {
        AnimatedContent(pic, transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(160)) }, label = "preview") { p ->
            if (p != null) Image(p, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) else Spacer(Modifier.fillMaxSize())
        }
    }
}

private val WIDE = StoreDevice("wide", "Band Pro", 336, 480, 48)

fun LazyListScope.store(band: Band, s: StoreState, query: String) {
    val cat = s.catalog
    if (cat == null) {
        item(key = "wait") {
            Box(Modifier.fillMaxWidth().height(320.dp)) {
                if (s.failed) ErrorState(title = "The Store can't be reached", message = "Check your internet connection.", retryLabel = "Try Again", onRetry = { s.attempt++ })
                else LoadingState("Opening the Store")
            }
        }
        sites()
        return
    }
    val dev = cat.devices.firstOrNull { it.id == s.dev } ?: cat.devices.first()
    val here = cat.faces.filter { f -> f.files.any { it.dev == dev.id } }
    val omb = Store.target(dev.id)?.let { s.community[it] }.orEmpty()
    val free = s.links.filter { l -> l.files.any { it.dev == dev.id } }
    val categories = (if (here.any { it.author == Store.OWNER }) listOf(Store.MINE) else emptyList()) + (if (omb.isNotEmpty()) listOf(Store.COMMUNITY) else emptyList()) + (if (free.isNotEmpty()) listOf(Store.ASTROBOX) else emptyList()) + here.map { it.category }.distinct()
    val on = s.category.takeIf { it in categories }.orEmpty()
    val q = query.trim()
    val shown = here.filter { (on.isEmpty() || (if (on == Store.MINE) it.author == Store.OWNER else it.category == on)) && (q.isEmpty() || it.name.contains(q, true) || it.author.contains(q, true) || it.description.contains(q, true)) }
    item(key = "dev") {
        GroupCard(bottom = 12.dp) {
            WindowDropdownPreference(
                items = cat.devices.map { it.name }, selectedIndex = cat.devices.indexOf(dev), title = "Your Band",
                onSelectedIndexChange = { s.dev = cat.devices[it].id }, cardListPosition = cardListPositionOf(0, 1),
            )
        }
    }
    item(key = "cats") {
        LazyRow(Modifier.fillMaxWidth().padding(bottom = 14.dp), contentPadding = PaddingValues(horizontal = PageDefaults.CardGutter), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item(key = "all") { Chip(selected = on.isEmpty(), onClick = { s.category = "" }, label = "All") }
            items(categories, key = { it }) { c -> Chip(selected = on == c, onClick = { s.category = if (on == c) "" else c }, label = c) }
        }
    }
    val theirs = omb.filter { f -> (on.isEmpty() || on == Store.COMMUNITY || f.tags.any { it.equals(on, true) }) && (q.isEmpty() || f.name.contains(q, true) || f.author.contains(q, true) || f.tags.any { it.contains(q, true) }) }
    // links have their own page, and answer a search
    val links = if (on == Store.ASTROBOX || (on.isEmpty() && q.isNotEmpty())) free.filter { f -> q.isEmpty() || listOf(f.name, f.about, f.maker, f.original, f.makerOwn.orEmpty(), f.kind).any { it.contains(q, true) } } else emptyList()
    if (shown.isEmpty() && theirs.isEmpty() && links.isEmpty()) item(key = "none") { EmptyMessage(title = "Nothing found", subtitle = "Try another word or category.", modifier = Modifier.animateItem()) }
    fun tiles(l: List<StoreFace>) = items(l.chunked(3), key = { r -> "s" + r.joinToString { it.id } }) { row ->
        Row(Modifier.animateItem().fillMaxWidth().padding(horizontal = PageDefaults.CardGutter).padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            for (f in row) Box(Modifier.weight(1f)) { Tile(f, dev, added(band, f, dev.id)) { s.detail = f } }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
    val (wide, own) = if (dev.h >= dev.w * 1.7f) shown.partition { it.wide } else emptyList<StoreFace>() to shown
    if (own.isNotEmpty() && on == Store.MINE) item(key = "minehead") { SectionHeader("Designed by ${Store.OWNER}") }
    else if (own.isNotEmpty() && (wide.isNotEmpty() || theirs.isNotEmpty())) item(key = "ownhead") { SectionHeader("Made for ${dev.name}") }
    tiles(own)
    if (theirs.isNotEmpty()) {
        item(key = "ombhead") { SectionHeader("From the OpenMemeBand Community") }
        item(key = "ombnote") { Text("Shared by their makers in the OpenMemeBand Store. Each face names who made it.", fontSize = 13.sp, color = COUITheme.colorScheme.onSurfaceSecondary, modifier = Modifier.padding(horizontal = PageDefaults.TextGutter).padding(bottom = 12.dp)) }
        tiles(theirs)
    } else if (s.ombFailed && on.isEmpty()) item(key = "ombfail") { Text("The OpenMemeBand faces can't be loaded right now.", fontSize = 13.sp, color = COUITheme.colorScheme.onSurfaceSecondary, modifier = Modifier.padding(horizontal = PageDefaults.TextGutter).padding(bottom = 14.dp)) }
    if (wide.isNotEmpty()) {
        item(key = "widehead") { SectionHeader("Made for the Band Pro") }
        item(key = "widenote") { Text("Drawn for the Pro's wide screen. They run on your band too, but look squeezed there.", fontSize = 13.sp, color = COUITheme.colorScheme.onSurfaceSecondary, modifier = Modifier.padding(horizontal = PageDefaults.TextGutter).padding(bottom = 12.dp)) }
        tiles(wide)
    }
    if (links.isNotEmpty()) {
        item(key = "abhead") { SectionHeader("Free Faces from AstroBox") }
        item(key = "abnote") { Text("Shared for free by their makers, mostly in China. Pictures and links come from the makers' own pages.", fontSize = 13.sp, color = COUITheme.colorScheme.onSurfaceSecondary, modifier = Modifier.padding(horizontal = PageDefaults.TextGutter).padding(bottom = 12.dp)) }
        for ((kind, l) in links.sortedBy { it.locked }.groupBy { if (it.locked) "Only with the AstroBox App" else it.kind }) {
            item(key = "abk$kind") { SectionHeader(kind) }
            if (l[0].locked) item(key = "ablock") { Text("Free too, but locked by their makers for AstroBox's own app. You get and install them there.", fontSize = 13.sp, color = COUITheme.colorScheme.onSurfaceSecondary, modifier = Modifier.padding(horizontal = PageDefaults.TextGutter).padding(bottom = 12.dp)) }
            items(l.chunked(2), key = { r -> "ab" + r.joinToString { it.id } }) { row ->
                Row(Modifier.animateItem().fillMaxWidth().padding(horizontal = PageDefaults.CardGutter).padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    for (f in row) Box(Modifier.weight(1f)) { LinkTile(f) { s.link = f } }
                    repeat(2 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
    sites()
}

private fun added(band: Band, f: StoreFace, dev: String): Boolean {
    if (f.slug == null) return f.files.any { x -> x.dev == dev && band.faces.any { it.id == x.libraryId } }
    val id = hadAll(band.maker.context).optString(f.slug)
    return id.isNotEmpty() && band.faces.any { it.id == id }
}

private fun LazyListScope.sites() {
    item(key = "webhead") { SectionHeader("More on the Web") }
    item(key = "web") {
        val ctx = LocalContext.current
        GroupCard {
            val n = Store.SITES.size + 1
            Store.SITES.forEachIndexed { i, (t, d, u) -> ArrowPreference(title = t, summary = d, onClick = { web(ctx, u) }, cardListPosition = cardListPositionOf(i, n)) }
            ArrowPreference(title = "Submit Your Own Face", summary = "Offer it for this Store", onClick = { web(ctx, Store.SUBMIT) }, cardListPosition = cardListPositionOf(n - 1, n))
        }
        Text(
            "These open in your browser. Faces you download there open in Facet with Open with, Share or +.", fontSize = 13.sp, color = COUITheme.colorScheme.onSurfaceSecondary,
            modifier = Modifier.padding(horizontal = PageDefaults.TextGutter).padding(bottom = 16.dp),
        )
    }
}

@Composable
private fun Tile(f: StoreFace, d: StoreDevice, have: Boolean, open: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(COUITheme.colorScheme.surfaceContainer).clickable(onClick = open).padding(vertical = 14.dp, horizontal = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.height(if (d.h < d.w * 1.7f || f.wide) 120.dp else 148.dp), contentAlignment = Alignment.Center) { Preview(f, d, Modifier) }
        Text(f.name, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 10.dp))
        Text(if (have) "Added" else f.author, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (have) COUITheme.colorScheme.primary else COUITheme.colorScheme.onSurfaceSecondary)
    }
}

/** One face up close: what it is, who made it, and Get. */
@Composable
fun StoreDetail(band: Band, host: MainActivity, s: StoreState) {
    val ctx = LocalContext.current
    var last by remember { mutableStateOf<StoreFace?>(null) }
    if (s.detail != null) last = s.detail
    val card = last ?: return
    // a Community face tells its file and its text when it's opened
    var full by remember { mutableStateOf<StoreFace?>(null) }
    var broken by remember { mutableStateOf(false) }
    var again by remember { mutableIntStateOf(0) }
    LaunchedEffect(card.id, s.dev, again) {
        full = null; broken = false
        if (card.slug != null) try { full = withContext(Dispatchers.IO) { Store.ombDetail(card, s.dev) } } catch (e: Exception) { if (e is kotlinx.coroutines.CancellationException) throw e; broken = true }
    }
    val f = full?.takeIf { it.id == card.id } ?: card
    val dev = s.catalog?.devices?.firstOrNull { it.id == s.dev } ?: return
    val files = f.files.filter { it.dev == dev.id }
    Solid {
        GreySheet(show = s.detail != null, title = f.name, onDismissRequest = { s.detail = null }) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                // a face with its own always-on screen shows both, side by side
                if (f.picAod == null) Preview(f, dev, Modifier.height(270.dp)) else Row(horizontalArrangement = Arrangement.spacedBy(26.dp)) {
                    for (aod in listOf(false, true)) Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Preview(f, dev, Modifier.height(270.dp), aod)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Symbol(if (aod) "night" else "towake", size = 15.dp, tint = COUITheme.colorScheme.onSurfaceSecondary)
                            Text(if (aod) "Always-On" else "Wake", fontSize = 12.sp, color = COUITheme.colorScheme.onSurfaceSecondary)
                        }
                    }
                }
                if (f.wide && dev.h >= dev.w * 1.7f) Text("Made for the Band Pro. On ${dev.name} it looks squeezed.", fontSize = 13.sp, textAlign = TextAlign.Center, color = Warn, modifier = Modifier.padding(horizontal = PageDefaults.TextGutter).padding(top = 12.dp))
                AnimatedContent(f.description, transitionSpec = { fadeIn(tween(240)) togetherWith fadeOut(tween(160)) }, label = "about") { t -> Text(t, fontSize = 15.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = PageDefaults.TextGutter, vertical = 16.dp)) }
                GroupCard {
                    if (files.isEmpty()) ArrowPreference(title = if (broken) "Try Again" else "Loading…", summary = if (broken) "Their store can't be reached." else null, enabled = broken, onClick = { again++ }, cardListPosition = cardListPositionOf(0, 1))
                    files.forEachIndexed { i, x ->
                        val have = band.faces.any { it.id == x.libraryId }
                        val p = s.busy[x.sha]
                        ArrowPreference(
                            title = when { p != null -> "Downloading ${(p * 100).toInt()}%"; have -> "Open"; else -> "Get" },
                            summary = listOfNotNull(x.label, String.format(java.util.Locale.US, "%.1f MB", x.size / 1048576.0)).joinToString(" · "),
                            onClick = { if (have) { s.detail = null; band.open(x.libraryId); host.goHome++ } else s.get(host, x, f.name, f.slug) },
                            cardListPosition = cardListPositionOf(i, files.size),
                        )
                    }
                }
                GroupCard {
                    ArrowPreference(title = "Made By", statusText = f.author, onClick = { web(ctx, Uri.parse(f.authorUrl)) }, cardListPosition = cardListPositionOf(0, 2))
                    ArrowPreference(title = "Source", statusText = f.license, onClick = { web(ctx, Uri.parse(f.source)) }, cardListPosition = cardListPositionOf(1, 2))
                }
            }
        }
    }
}

/** A maker's own preview picture, straight from the maker's page. */
@Composable
private fun MakersPicture(url: String?, wide: Int, modifier: Modifier, whole: Boolean = false) {
    val ctx = LocalContext.current
    val pic by produceState(url?.let { Store.cachedPicture(it, wide) }?.asImageBitmap(), url) {
        if (value == null && url != null) value = withContext(Dispatchers.IO) { Store.picture(ctx, url, wide) }?.asImageBitmap()
    }
    Box(modifier.background(Color.Black)) {
        AnimatedContent(pic, transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(160)) }, label = "maker") { p ->
            if (p != null) Image(p, contentDescription = null, contentScale = if (whole) ContentScale.Fit else ContentScale.Crop, modifier = Modifier.fillMaxSize()) else Spacer(Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun LinkTile(f: LinkFace, open: () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(COUITheme.colorScheme.surfaceContainer).clickable(onClick = open).padding(bottom = 12.dp)) {
        MakersPicture(f.pics.firstOrNull(), 480, Modifier.fillMaxWidth().aspectRatio(1.5f))
        Text(f.name, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 14.dp).padding(top = 10.dp))
        Text(f.maker, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = COUITheme.colorScheme.onSurfaceSecondary, modifier = Modifier.padding(horizontal = 14.dp))
    }
}

/** A free face from AstroBox: what it is, who made it, and the way to its file. */
@Composable
fun LinkDetail(s: StoreState) {
    val ctx = LocalContext.current
    var last by remember { mutableStateOf<LinkFace?>(null) }
    if (s.link != null) last = s.link
    val f = last ?: return
    val x = f.files.firstOrNull { it.dev == s.dev } ?: f.files.firstOrNull() ?: return
    Solid {
        GreySheet(show = s.link != null, title = f.name, onDismissRequest = { s.link = null }) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                LazyRow(Modifier.fillMaxWidth().height(210.dp), contentPadding = PaddingValues(horizontal = PageDefaults.CardGutter), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(f.pics, key = { it }) { p -> MakersPicture(p, 900, Modifier.fillParentMaxWidth(if (f.pics.size > 1) 0.92f else 1f).height(210.dp).clip(RoundedCornerShape(20.dp)), whole = p != f.pics[0]) }
                }
                Text(f.about, fontSize = 15.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = PageDefaults.TextGutter).padding(top = 16.dp))
                if (f.original != f.name) Text(f.original, fontSize = 13.sp, textAlign = TextAlign.Center, color = COUITheme.colorScheme.onSurfaceSecondary, modifier = Modifier.padding(horizontal = PageDefaults.TextGutter).padding(top = 6.dp))
                if (f.partial) Text("Facet can't show all of this face yet.", fontSize = 13.sp, textAlign = TextAlign.Center, color = Warn, modifier = Modifier.padding(horizontal = PageDefaults.TextGutter).padding(top = 10.dp))
                Spacer(Modifier.height(18.dp))
                GroupCard {
                    ArrowPreference(title = if (f.locked) "Open in AstroBox" else "Get It on GitHub", summary = if (f.locked) "If you have their app" else String.format(java.util.Locale.US, "%.1f MB", x.size / 1048576.0), onClick = { web(ctx, if (f.locked) Store.abApp(f) else Uri.parse(x.url)) }, cardListPosition = cardListPositionOf(0, if (f.locked) 3 else 2))
                    if (f.locked) ArrowPreference(title = "Get the AstroBox App", summary = "Free, from their English page", onClick = { web(ctx, Store.AB_GET) }, cardListPosition = cardListPositionOf(1, 3))
                    ArrowPreference(title = "Made By", statusText = listOfNotNull(f.maker, f.makerOwn?.takeIf { it != f.maker }).joinToString(" · "), onClick = { web(ctx, Uri.parse(f.page)) }, cardListPosition = if (f.locked) cardListPositionOf(2, 3) else cardListPositionOf(1, 2))
                }
                Text(
                    if (f.locked) "This face is locked for AstroBox's app, so Facet can't open or install it." else "On the page, tap View raw or the download symbol. Then open the file with Facet, or add it with +.", fontSize = 13.sp, color = COUITheme.colorScheme.onSurfaceSecondary,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = PageDefaults.TextGutter).padding(bottom = 16.dp),
                )
            }
        }
    }
}
