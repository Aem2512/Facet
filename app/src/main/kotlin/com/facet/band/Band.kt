package com.facet.band

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Base64
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File

class Slot(val ref: Long, val sel: Int, val options: List<String>)
class LogLine(val level: String, val msg: String)
class PackedFile(val name: String, val size: Int)
class OpenFile(val name: String, val text: String?, val png: ByteArray?, val size: String)
data class Stats(
    val fps: Int = 0, val ms: Double = 0.0, val peak: Double = 0.0, val overdraw: Double = 0.0,
    val objects: Int = 0, val pics: Int = 0, val timers: Int = 0, val anims: Int = 0, val luaKb: Int = 0,
)

/** The 3D band: a local web page (three.js, the face engine and Lua) and everything the app knows about it. */
class Band(private val app: Context) {
    var generation by mutableIntStateOf(0)          // goes up when the page has to be built again
    var ready by mutableStateOf(false)
    var loading by mutableStateOf(false)            // the bundled faces are on their way
    var shown by mutableStateOf(false)              // a face is on the band
    var faces by mutableStateOf(Library.load(app))
    var current by mutableStateOf<String?>(null)
    var state by mutableStateOf("ON")
    var lua by mutableStateOf(false)
    var editing by mutableStateOf(false)
    var slots by mutableStateOf(emptyList<Slot>())
    var askSlot by mutableStateOf<Long?>(null)
    var stats by mutableStateOf(Stats())
    var note by mutableStateOf<String?>(null)       // the line under the face's name; fades out again
    var values by mutableStateOf(Prefs.values(app))
    var clockMs by mutableStateOf(System.currentTimeMillis())
    var clockAt by mutableStateOf(SystemClock.elapsedRealtime())
    var speed by mutableIntStateOf(1)
    var live by mutableStateOf(true)
    var files by mutableStateOf(emptyList<PackedFile>())
    var openFile by mutableStateOf<OpenFile?>(null)
    var flat by mutableStateOf(Prefs.on(app, "flat", false))
    var marks by mutableStateOf(false)
    val logs = mutableStateListOf<LogLine>()

    var onShot: (String, ByteArray) -> Unit = { _, _ -> }
    private var web: WebView? = null
    private val main = Handler(Looper.getMainLooper())
    private val pending = HashMap<String, (JSONObject) -> Unit>()
    private var view = Triple("home", 0, 0)
    private var dark = true
    private var showing = true

    val maker by lazy { Maker(app, this) }
    val mine by lazy { MyBand(app) }                    // the owner's real band

    val face: Face? get() = faces.firstOrNull { it.id == current }
    fun now(): Long = clockMs + (SystemClock.elapsedRealtime() - clockAt) * speed

    @SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
    fun view(c: Context): WebView {
        ready = false
        return WebView(c).also { w ->
            web = w
            w.setBackgroundColor(Color.TRANSPARENT)
            w.isVerticalScrollBarEnabled = false
            w.isHorizontalScrollBarEnabled = false
            w.overScrollMode = android.view.View.OVER_SCROLL_NEVER
            w.isHapticFeedbackEnabled = false
            w.setOnLongClickListener { true }
            w.settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                allowFileAccess = false
                blockNetworkLoads = true            // faces run their own code, and none of it may go online
                allowContentAccess = false
                setGeolocationEnabled(false)
                cacheMode = WebSettings.LOAD_NO_CACHE
                textZoom = 100
                mediaPlaybackRequiresUserGesture = true
            }
            w.webViewClient = Local()
            w.addJavascriptInterface(Host(), "FacetHost")
            w.loadUrl("$ORIGIN/index.html")
        }
    }

    fun release(w: WebView) {
        if (web === w) web = null
        w.destroy()
    }

    /** For the maker: runs a call on the page. */
    fun run(code: String) = js(code)
    /** A face from the maker joined the library: the last build of the same project makes room for it. */
    fun made(id: String, project: String, name: String) {
        val old = faces.filter { it.maker == project && it.id != id }.map { it.id }.toSet()
        update(faces.filter { it.id !in old }.map { if (it.id == id) it.copy(maker = project, name = name) else it })
        main.postDelayed({ old.forEach { Library.file(app, it).delete(); Library.preview(app, it).delete() } }, 1500)
    }

    /** A second, independent copy of a face; made from a design, it gets a copy of the design too. */
    fun duplicate(f: Face, done: (String?) -> Unit) {
        val title = (f.name.take(37) + " 2")
        val number = Library.number(f.faceId.filter { it.isDigit() })
        Thread {
            val b = try { Library.twin(Library.file(app, f.id).readBytes(), if (f.device.endsWith(" 7")) (10_000_000..99_999_999).random().toString() else number, title) } catch (_: Exception) { null }
            if (b == null) { main.post { done("This face can't be copied.") }; return@Thread }
            add(f.file.substringBeforeLast('.') + " 2." + f.file.substringAfterLast('.', "bin"), b) { n, error ->
                if (n != null) {
                    rename(n.id, title)
                    if (f.maker.isNotEmpty()) maker.duplicate(f.maker, number, title)?.let { made(n.id, it, title) }
                }
                done(error)
            }
        }.start()
    }

    private fun js(code: String) {
        val w = web ?: return
        if (ready) w.evaluateJavascript("(()=>{try{$code}catch(e){console.error(e)}})()", null)
    }
    private fun q(s: String) = JSONObject.quote(s).replace("\u2028", "\\u2028").replace("\u2029", "\\u2029")

    // ------------------------------------------------------------------ faces
    fun open(id: String, quick: Boolean = false) {
        if (faces.none { it.id == id }) return
        current = id
        Prefs.set(app, "last", id)
        logs.clear(); files = emptyList(); openFile = null; editing = false; stats = Stats()
        js("Facet.open('$ORIGIN/face/$id',${q(id)},$quick)")
    }

    fun step(by: Int) {
        if (faces.isEmpty()) return
        val i = faces.indexOfFirst { it.id == current }
        open(faces[Math.floorMod(i + by, faces.size)].id)
    }

    fun random() {
        faces.filter { it.id != current }.randomOrNull()?.let { open(it.id) }
    }

    /** Stores a face and asks the engine what is in it; [done] gets the face, or the reason it can't run. */
    fun add(name: String, bytes: ByteArray, done: (Face?, String?) -> Unit) {
        val id = Library.idOf(bytes)
        faces.firstOrNull { it.id == id }?.let { done(it, null); return }
        val f = Library.file(app, id)
        f.writeBytes(bytes)
        main.post {
            pending[id] = { o ->
                if (o.optBoolean("ok")) {
                    val png = o.optString("preview")
                    if (png.isNotEmpty() && png != "null") try {
                        Library.preview(app, id).writeBytes(Base64.decode(png, Base64.DEFAULT))
                    } catch (_: Exception) {
                    }
                    val plain = name.substringBeforeLast('.').replace('_', ' ').trim()
                    val title = o.optString("title").trim().takeIf { it.isNotEmpty() && it != "null" }
                    val face = Face(
                        id, title ?: plain, name, System.currentTimeMillis(), bytes.size.toLong(), o.optString("faceId"), o.optString("device"),
                        o.optInt("w"), o.optInt("h"), o.optInt("r"), o.optBoolean("lua"), o.optBoolean("aod"), o.optInt("slots"), o.optInt("files"), o.optInt("pics"),
                    )
                    update(listOf(face) + faces.filter { it.id != id })
                    done(face, null)
                } else {
                    f.delete()
                    done(null, o.optString("error").ifEmpty { "This face can't be read." })
                }
            }
            js("Facet.inspect('$ORIGIN/face/$id',${q(id)})")
        }
    }

    private fun update(l: List<Face>) {
        faces = l
        Library.save(app, l)
    }

    fun rename(id: String, name: String) = update(faces.map { if (it.id == id) it.copy(name = name.trim().take(60)) else it })

    fun delete(id: String) {
        val next = faces.filter { it.id != id }
        if (current == id) next.firstOrNull()?.let { open(it.id) } ?: run { current = null; shown = false }
        update(next)
        js("Facet.clear(${q(id)})")
        // the page may still be reading it: the files go a moment later
        main.postDelayed({ Library.file(app, id).delete(); Library.preview(app, id).delete() }, 1500)
    }

    // ------------------------------------------------------------------ the band
    fun screen(s: String) = js("Facet.state('$s')")
    fun toggleScreen() = js("Facet.toggle()")
    fun set(k: String, v: Int) {
        values = values + (k to v)
        Prefs.set(app, "values", JSONObject(values).toString())
        js("Facet.values({$k:$v})")
    }
    fun setAll(m: Map<String, Int>) {
        values = values + m
        Prefs.set(app, "values", JSONObject(values).toString())
        js("Facet.values(${JSONObject(values)})")
    }
    fun randomData() = setAll(
        mapOf(
            "battery" to (3..100).random(), "steps" to (0..16000).random(), "heart" to (52..176).random(), "calories" to (20..900).random(),
            "spo2" to (90..100).random(), "stress" to (5..95).random(), "sleep" to (35..100).random(), "stand" to (0..12).random(), "distance" to (0..12000).random(),
            "weather" to WEATHER.random().first, "temp" to (-12..38).random(), "humidity" to (15..98).random(), "uv" to (0..11).random(), "aqi" to (10..220).random(),
            "charging" to (0..1).random(), "bt" to (0..1).random(), "dnd" to (0..1).random(),
        ),
    )
    fun time(h: Int, m: Int) { live = false; js("Facet.time({h:$h,m:$m,s:0})") }
    fun date(y: Int, mo: Int, d: Int) { live = false; js("Facet.time({y:$y,mo:$mo,d:$d})") }
    fun addMinutes(n: Int) { live = false; js("Facet.time({add:$n})") }
    fun goLive() { live = true; js("Facet.time({live:true})") }
    fun speed(x: Int) { live = false; js("Facet.speed($x)") }
    fun edit(on: Boolean) { editing = on; js("Facet.edit($on)"); if (on) screen("ON") }
    fun slot(ref: Long, i: Int) = js("Facet.slot($ref,$i)")
    fun restart() = js("Facet.restart()")
    fun spin() = js("Facet.spin()")
    fun flat(on: Boolean) { flat = on; Prefs.set(app, "flat", on); js("Facet.flat($on)") }
    fun marks(on: Boolean) { marks = on; js("Facet.marks($on)") }
    fun shot(kind: String) = js("Facet.shot('$kind')")
    fun wantStats(on: Boolean) = js("Facet.stats($on)")
    fun loadFiles() = js("Facet.files()")
    fun loadFile(n: String) = js("Facet.file(${q(n)})")
    fun eval(src: String) = js("Facet.eval(${q(src)})")
    fun look(body: String, strap: String) { Prefs.set(app, "body", body); Prefs.set(app, "strap", strap); js("Facet.finish('$body','$strap')") }
    fun setting(call: String) = js("Facet.$call")

    fun layout(name: String, top: Int, bottom: Int) {
        val v = Triple(name, top, bottom)
        if (v == view) return
        view = v
        js("Facet.layout('$name',$top,$bottom)")
    }
    fun theme(d: Boolean) { if (d != dark) { dark = d; js("Facet.theme($d)") } }
    /** Stops drawing while no page shows the band. */
    fun showing(on: Boolean) { if (on != showing) { showing = on; js("Facet.visible($on)") } }
    fun pause() { web?.onPause() }
    fun resume() { web?.onResume(); if (live) js("Facet.time({live:true})") }

    private fun start() {
        val on = { k: String, d: Boolean -> Prefs.on(app, k, d) }
        js("Facet.values(${JSONObject(values)});Facet.finish(${q(Prefs.str(app, "body", "black"))},${q(Prefs.str(app, "strap", "loop"))});Facet.theme($dark);" +
            "Facet.layout('${view.first}',${view.second},${view.third});Facet.flat($flat);Facet.motion(${on("tilt", true)});Facet.raw(${on("sharp", false)});" +
            "Facet.late(${on("late", true)});Facet.marks($marks);Facet.sleep(${Prefs.int(app, "sleep", 0)});Facet.visible($showing);")
        val last = Prefs.str(app, "last", "")
        if (last != "-") (faces.firstOrNull { it.id == last } ?: faces.firstOrNull())?.let { open(it.id, true) }
    }

    private var noteOff = Runnable { note = null }
    fun say(s: String, ms: Long = 2600) {
        note = s
        main.removeCallbacks(noteOff)
        main.postDelayed(noteOff, ms)
    }

    // ------------------------------------------------------------------ messages from the page
    private inner class Host {
        @JavascriptInterface
        fun post(s: String) {
            val o = try { JSONObject(s) } catch (_: Exception) { return }
            // whatever the page says, it can't close the app
            main.post { try { got(o) } catch (e: Exception) { android.util.Log.e("Facet", "message ${o.optString("type")}", e) } }
        }
    }

    private fun got(o: JSONObject) {
        when (o.optString("type")) {
            "ready" -> { ready = true; start(); maker.again() }
            "info" -> pending.remove(o.optString("id"))?.invoke(o)
            "opened" -> { shown = true; state = "ON"; lua = o.optBoolean("lua"); slots = slotsOf(o.optJSONArray("slots")) }
            "failed" -> { logs += LogLine("error", o.optString("error")); say(o.optString("error"), 6000) }
            "slots" -> slots = slotsOf(o.optJSONArray("slots"))
            "slot" -> askSlot = o.optLong("ref")
            "longpress" -> if (o.optInt("slots") > 0 && !editing) edit(true)
            "opens" -> o.optString("name").takeIf { it.isNotEmpty() }?.let { say("On the band this opens $it") }
            "state" -> state = o.optString("state")
            "clock" -> { clockMs = o.optLong("ms"); clockAt = SystemClock.elapsedRealtime(); speed = o.optInt("speed", 1) }
            "stats" -> stats = Stats(
                o.optInt("fps"), o.optDouble("ms", 0.0), o.optDouble("peak", 0.0), o.optDouble("overdraw", 0.0), o.optInt("objects"),
                o.optInt("pics"), o.optInt("timers"), o.optInt("anims"), o.optInt("luaKb"),
            )
            "log" -> {
                logs += LogLine(o.optString("level"), o.optString("msg"))
                if (logs.size > 500) logs.removeRange(0, 100)
            }
            "files" -> files = o.optJSONArray("files").let { a -> (0 until (a?.length() ?: 0)).map { a!!.getJSONObject(it) }.map { PackedFile(it.getString("name"), it.getInt("size")) } }
            "file" -> {
                val png = if (o.has("png")) Base64.decode(o.getString("png"), Base64.DEFAULT) else null
                openFile = OpenFile(o.optString("name"), if (o.has("text")) o.getString("text") else null, png, if (png != null) "${o.optInt("w")} × ${o.optInt("h")}" else "")
            }
            "thumb" -> {
                val id = o.optString("id")
                val f = Library.preview(app, id)
                if (faces.any { it.id == id } && !f.exists()) {
                    f.writeBytes(Base64.decode(o.getString("png"), Base64.DEFAULT))
                    faces = faces.toList()
                    generationOfPics++
                }
            }
            "shot" -> onShot(o.optString("kind"), Base64.decode(o.getString("png"), Base64.DEFAULT))
            "mk", "mknew", "mksave", "mkstarters", "mkcheck", "mkfocus", "mkerror", "mkbuilt" -> maker.got(o)
            "vibrate" -> if (Prefs.on(app, "haptics", true)) app.getSystemService(Vibrator::class.java)?.vibrate(VibrationEffect.createPredefined(if (o.optString("kind") == "tick") VibrationEffect.EFFECT_TICK else VibrationEffect.EFFECT_CLICK))
            "lost" -> generation++
        }
    }
    var generationOfPics by mutableIntStateOf(0)

    private fun slotsOf(a: JSONArray?): List<Slot> = (0 until (a?.length() ?: 0)).map { a!!.getJSONObject(it) }.map { s ->
        val n = s.getJSONArray("options")
        Slot(s.getLong("ref"), s.getInt("sel"), (0 until n.length()).map { n.getString(it) })
    }

    // ------------------------------------------------------------------ the page's files; nothing else can be reached
    private inner class Local : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true

        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse {
            val u = request.url
            if (u.scheme != "https" || u.host != HOST) return none()
            val path = u.path.orEmpty().trimStart('/')
            if (path.contains("..")) return none()
            return try {
                if (path.startsWith("maker/")) {
                    val f = maker.file(path.removePrefix("maker/")) ?: return none()
                    val mime = when (f.extension) { "png" -> "image/png"; "gif" -> "image/gif"; "webp" -> "image/webp"; "jpg" -> "image/jpeg"; else -> "application/octet-stream" }
                    WebResourceResponse(mime, null, f.inputStream())
                } else if (path.startsWith("face/")) {
                    val f = Library.file(app, path.removePrefix("face/"))
                    if (!f.exists()) return none()
                    WebResourceResponse("application/octet-stream", null, f.inputStream())
                } else {
                    val mime = when (path.substringAfterLast('.')) {
                        "html" -> "text/html"
                        "js" -> "text/javascript"
                        "lua" -> "text/plain"
                        "wasm" -> "application/wasm"
                        "json" -> "application/json"
                        "ttf" -> "font/ttf"
                        else -> return none()
                    }
                    WebResourceResponse(mime, if (mime.startsWith("text")) "utf-8" else null, app.assets.open("web/$path"))
                }
            } catch (_: Exception) {
                none()
            }
        }

        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            ready = false
            shown = false
            // a face that crashed the page must not be opened again on its own
            if (!detail.didCrash()) { generation++; return true }
            say("This face stopped the simulator.", 6000)
            Prefs.set(app, "last", faces.firstOrNull { it.id != current }?.id ?: "-")
            generation++
            return true
        }
        private fun none() = WebResourceResponse("text/plain", "utf-8", 404, "Not found", emptyMap(), ByteArrayInputStream(ByteArray(0)))
    }

    companion object {
        private const val HOST = "facet.local"
        const val ORIGIN = "https://$HOST"
        val WEATHER = listOf(0 to "Sunny", 1 to "Partly Cloudy", 2 to "Overcast", 3 to "Showers", 4 to "Thunderstorm", 6 to "Sleet", 7 to "Light Rain", 9 to "Heavy Rain", 14 to "Light Snow", 16 to "Heavy Snow", 18 to "Fog", 53 to "Haze")

        fun shared(c: Context, name: String): File = File(File(c.cacheDir, "shared").apply { mkdirs() }, name)
    }
}
