package com.facet.band

import android.content.Context
import android.net.Uri
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** One setting of an element, as the editor (js/maker) describes it. */
class MkRow(
    val k: String, val t: String, val label: String, val sub: String?, val v: Any?, val min: Float, val max: Float, val step: Float,
    val unit: String, val opts: List<Pair<String, String>>, val none: Boolean, val many: Boolean, val own: Boolean,
    val ask: String?,                                   // to confirm before it happens
)
class MkGroup(val name: String, val rows: List<MkRow>)
class MkLayer(val id: String, val name: String, val icon: String, val hidden: Boolean, val linked: Boolean, val changed: Boolean, val sub: String?, val group: Boolean, val inside: Boolean)
class MkSel(val id: String, val type: String, val name: String, val icon: String, val linked: Boolean, val changed: Boolean, val lock: Boolean, val only: Boolean, val turn: Boolean, val rot: Int, val groups: List<MkGroup>)
class MkState(val id: String, val name: String, val edited: Boolean, val aod: Boolean, val undo: Boolean, val redo: Boolean, val layers: List<MkLayer>, val face: List<MkRow>, val night: List<MkRow>, val own: Boolean, val bond: MkRow?, val sel: MkSel?)
class MkFont(val id: String, val name: String, val cat: String, val own: Boolean, val file: File?)
class MkIcon(val id: String, val name: String, val cat: String, val vector: ImageVector)
class MkStarter(val id: String, val name: String, val about: String, val png: ByteArray, val aod: ByteArray)
class MkCheck(val ok: Boolean, val msg: String)
data class Project(val id: String, val name: String, val time: Long)

/**
 * The face maker's files (projects, pictures, fonts) and what the editor last said. While a design is
 * being changed it lives in a draft beside its file; Save puts the draft in its place, and if the app
 * is closed in between, the draft is still there.
 */
class Maker(private val app: Context, private val band: Band) {
    val context get() = app
    var state by mutableStateOf<MkState?>(null)
    var projects by mutableStateOf(emptyList<Project>())
    var starters by mutableStateOf(emptyList<MkStarter>())
    var fonts by mutableStateOf(emptyList<MkFont>())
    var checks by mutableStateOf<List<MkCheck>?>(null)
    var building by mutableStateOf(false)
    var problem by mutableStateOf<String?>(null)
    var focus by mutableIntStateOf(0)                   // the element was tapped again: show its first settings
    var pics by mutableIntStateOf(0)
    var openNew: (String) -> Unit = {}
    var built: (Face) -> Unit = {}
    private var wanted = false
    private var insets = 0 to 0

    private val root = File(app.filesDir, "maker")
    private fun dir(n: String) = File(root, n).apply { mkdirs() }
    private fun safe(id: String) = id.filter { it.isLetterOrDigit() }
    private fun project(id: String) = File(dir("p"), "${safe(id)}.json")
    private fun draft(id: String) = File(dir("d"), "${safe(id)}.json")
    private fun draftPicture(id: String) = File(dir("d"), "${safe(id)}.png")
    private fun ownPicture(id: String) = File(dir("p"), "${safe(id)}.png")
    fun picture(id: String) = ownPicture(id).takeIf { it.exists() } ?: draftPicture(id)
    private fun designs() = (dir("p").listFiles().orEmpty().toList() + dir("d").listFiles().orEmpty()).filter { it.extension == "json" }
    /** A picture or font the page asks for. */
    fun file(path: String): File? {
        val p = path.split('/')
        if (p.size != 2 || p[0] !in setOf("a", "f") || !p[1].matches(Regex("[A-Za-z0-9]+\\.[a-z0-9]+"))) return null
        return File(dir(p[0]), p[1]).takeIf { it.exists() }
    }

    val icons: List<MkIcon> by lazy {
        val a = JSONArray(app.assets.open("web/js/maker/icons.json").bufferedReader().use { it.readText() })
        (0 until a.length()).map { a.getJSONObject(it) }.map { o ->
            val v = ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 960f, viewportHeight = 960f)
                .addGroup(translationY = 960f).addPath(addPathNodes(o.getString("d")), fill = SolidColor(Color.Black)).clearGroup().build()
            MkIcon(o.getString("id"), o.getString("name"), o.getString("cat"), v)
        }
    }
    private val byId by lazy { icons.associateBy { it.id } }
    fun icon(id: String?): MkIcon? = byId[id]

    fun load() {
        projects = designs().distinctBy { it.name }.sortedByDescending { it.lastModified() }.mapNotNull { f ->
            try { Project(f.nameWithoutExtension, JSONObject(f.readText()).optString("name", "My Face"), f.lastModified()) } catch (_: Exception) { null }
        }
        loadFonts()
    }

    /** At the app's start: pictures no design uses any more go. If a design can't be read, everything stays. */
    fun tidy() {
        try {
            val used = designs().joinToString("\n") { JSONObject(it.readText()); it.readText() }
            dir("a").listFiles().orEmpty().filter { it.name !in used && System.currentTimeMillis() - it.lastModified() > 3600_000 }.forEach { it.delete() }
        } catch (_: Exception) {
        }
    }

    private fun loadFonts() {
        val names = try { JSONObject(File(dir("f"), "names.json").readText()) } catch (_: Exception) { JSONObject() }
        val own = dir("f").listFiles { f -> f.name != "names.json" }.orEmpty().sortedBy { names.optString(it.name).lowercase() }
            .map { MkFont("u" + it.nameWithoutExtension, names.optString(it.name, it.nameWithoutExtension), "Yours", true, it) }
        val a = JSONArray(app.assets.open("web/fonts/fonts.json").bufferedReader().use { it.readText() })
        fonts = own + (0 until a.length()).map { a.getJSONObject(it) }.map { MkFont(it.getString("id"), it.getString("name"), it.getString("cat"), false, null) }
    }
    /** Tells the page which fonts the owner added. */
    fun sendFonts() {
        val a = JSONArray()
        for (f in fonts) if (f.own && f.file != null) a.put(JSONObject().put("id", f.id).put("name", f.name).put("url", "${Band.ORIGIN}/maker/f/${f.file.name}"))
        band.run("Facet.mkFonts($a)")
    }

    // ------------------------------------------------------------------ files coming in
    private fun ext(mime: String?, name: String) = when {
        mime == "image/png" -> "png"
        mime == "image/gif" -> "gif"
        mime == "image/webp" -> "webp"
        mime?.startsWith("image/") == true -> "jpg"
        else -> name.substringAfterLast('.', "").lowercase().filter { it.isLetterOrDigit() }.take(5)
    }
    /** Copies picked pictures into the maker; returns their names for the editor. Call off the main thread. */
    fun takePictures(uris: List<Uri>): List<String> = uris.take(60).mapNotNull { u ->
        try {
            val b = app.contentResolver.openInputStream(u)?.use { s -> s.readNBytes(MAX + 1) } ?: return@mapNotNull null
            if (b.size > MAX) return@mapNotNull null
            val n = "${Library.idOf(b)}.${ext(app.contentResolver.getType(u), Library.nameOf(app, u))}"
            File(dir("a"), n).writeBytes(b)
            "a/$n"
        } catch (_: Exception) {
            null
        }
    }
    /** Adds a font file. Returns its id, or null when it isn't one. Call off the main thread. */
    fun takeFont(u: Uri): String? = try {
        val b = app.contentResolver.openInputStream(u)?.use { it.readNBytes(MAX + 1) } ?: ByteArray(0)
        val head = if (b.size > 12) b.copyOf(4).toString(Charsets.ISO_8859_1) else ""
        val e = when (head) { "\u0000\u0001\u0000\u0000", "true" -> "ttf"; "OTTO" -> "otf"; "wOFF" -> "woff"; "wOF2" -> "woff2"; else -> null }
        if (e == null || b.size > MAX) null else {
            val n = "${Library.idOf(b)}.$e"
            File(dir("f"), n).writeBytes(b)
            val f = File(dir("f"), "names.json")
            val names = try { JSONObject(f.readText()) } catch (_: Exception) { JSONObject() }
            names.put(n, Library.nameOf(app, u).substringBeforeLast('.').replace('_', ' ').replace('-', ' ').take(40))
            f.writeText(names.toString())
            "u" + n.substringBefore('.')
        }
    } catch (_: Exception) {
        null
    }
    fun fontsChanged() { loadFonts(); sendFonts() }
    fun deleteFont(f: MkFont) { f.file?.delete(); fontsChanged() }

    // ------------------------------------------------------------------ the editor
    private fun list(v: List<*>): JSONArray = JSONArray().also { a -> for (x in v) a.put(if (x is List<*>) list(x) else if (x is Float) x.toDouble() else x) }
    private fun arg(v: Any?): String = when (v) {
        null -> "null"
        is String -> JSONObject.quote(v).replace("\u2028", "\\u2028").replace("\u2029", "\\u2029")
        is List<*> -> list(v).toString()
        is Float -> if (v == Math.rint(v.toDouble()).toFloat()) v.toLong().toString() else v.toString()
        else -> v.toString()
    }
    fun set(k: String, v: Any?) = band.run("Facet.mkSet(${arg(k)},${arg(v)})")
    fun act(n: String, a: String? = null) = band.run("Facet.mkAct(${arg(n)},${arg(a)})")
    fun add(w: String) = band.run("Facet.mkAdd(${arg(w)})")
    fun show(aod: Boolean) = band.run("Facet.mkShow('${if (aod) "aod" else "wake"}')")
    fun check() { checks = null; band.run("Facet.mkCheck()") }
    fun insets(top: Int, bottom: Int) { if (insets != top to bottom) { insets = top to bottom; band.run("Facet.mkInsets($top,$bottom)") } }
    fun open(id: String): Boolean {
        val d = draft(id)
        val f = if (d.exists()) d else project(id)
        if (!f.exists()) return false
        state = null; checks = null; problem = null; editing = id
        band.run("Facet.mkOpen(${arg(f.readText())},${insets.first},${insets.second},${d.exists()})")
        return true
    }
    /** The page was built again while a project was open. */
    fun again() { sendFonts(); if (wanted) wantStarters(); state?.let { open(it.id) } }
    private var editing: String? = null                 // the design the editor shows; answers about others come too late
    /** Leaves the editor. What wasn't saved is gone, and so is a new design that never was. */
    fun close() {
        if (state != null) band.run("Facet.mkClose()")
        editing?.let { drop(it) }
        editing = null; state = null; checks = null; building = false
        load()
    }
    private fun drop(id: String) { draft(id).delete(); draftPicture(id).delete(); pics++ }
    private fun commit(id: String) {
        if (draft(id).exists()) { draft(id).copyTo(project(id), true); if (draftPicture(id).exists()) draftPicture(id).copyTo(ownPicture(id), true) }
        drop(id)
        load()
    }
    fun create(starter: String, dev: String = "band11", name: String? = null) = band.run("Facet.mkNew(${arg(starter)},${arg(dev)},${arg(name)})")
    fun wantStarters() { wanted = true; if (starters.isEmpty()) band.run("Facet.mkStarters()") }
    fun build() { if (!building) { building = true; problem = null; band.run("Facet.mkBuild()") } }

    fun rename(id: String, name: String) = edit(id) { it.put("name", name.trim().take(40)) }
    private fun edit(id: String, f: (JSONObject) -> Unit) { try { val p = project(id); val o = JSONObject(p.readText()); f(o); p.writeText(o.toString()) } catch (_: Exception) { }; load() }
    fun duplicate(id: String, number: String? = null, title: String? = null): String? {
        var made: String? = null
        try {
            val o = JSONObject((project(id).takeIf { it.exists() } ?: draft(id)).readText())
            val n = java.util.UUID.randomUUID().toString().replace("-", "").take(14)
            o.put("id", n).put("face", number ?: Library.number("16764")).put("name", title ?: (o.optString("name") + " 2").take(40))
            project(n).writeText(o.toString())
            if (picture(id).exists()) picture(id).copyTo(ownPicture(n), true)
            made = n
        } catch (_: Exception) {
        }
        load()
        return made
    }
    fun delete(id: String) { project(id).delete(); ownPicture(id).delete(); drop(id); load() }

    // ------------------------------------------------------------------ messages from the editor
    fun got(o: JSONObject) {
        when (o.optString("type")) {
            "mk" -> state = parse(o)
            "mknew" -> { draft(o.getString("id")).writeText(o.getString("json")); openNew(o.getString("id")) }
            "mksave" -> {
                val id = o.getString("id")
                if (id != editing) return
                // back to how it was: nothing left to save, unless it's a new design
                if (!o.optBoolean("edited", true) && project(id).exists()) { draft(id).delete(); draftPicture(id).delete(); return }
                draft(id).writeText(o.getString("json"))
                o.optString("png").takeIf { it.length > 8 && it != "null" }?.let { draftPicture(id).writeBytes(Base64.decode(it, Base64.DEFAULT)) }
            }
            "mkstarters" -> starters = o.getJSONArray("list").let { a -> (0 until a.length()).map { a.getJSONObject(it) } }.map { MkStarter(it.getString("id"), it.getString("name"), it.optString("about"), Base64.decode(it.getString("png"), Base64.DEFAULT), Base64.decode(it.getString("aod"), Base64.DEFAULT)) }
            "mkcheck" -> checks = checksOf(o.optJSONArray("list"))
            "mkfocus" -> focus++
            "mkerror" -> { building = false; problem = o.optString("msg") }
            "mkbuilt" -> {
                val id = o.getString("id")
                val name = o.optString("name").ifBlank { "My Face" }
                val file = name.map { if (it.isLetterOrDigit() || it in " ._-") it else '_' }.joinToString("").trim().ifEmpty { "My Face" } + ".bin"
                val data = o.getString("data")
                checks = checksOf(o.optJSONArray("checks"))
                Thread {
                    val b = Base64.decode(data, Base64.DEFAULT)
                    band.add(file, b) { face, error ->
                        building = false
                        if (face == null) problem = error else { commit(id); band.made(face.id, id, name); built(face) }
                    }
                }.start()
            }
        }
    }
    private fun checksOf(a: JSONArray?) = (0 until (a?.length() ?: 0)).map { a!!.getJSONObject(it) }.map { MkCheck(it.optBoolean("ok"), it.optString("msg")) }

    private fun rows(a: JSONArray?): List<MkRow> = (0 until (a?.length() ?: 0)).map { a!!.getJSONObject(it) }.map { r ->
        val o = r.optJSONArray("o")
        MkRow(
            r.getString("k"), r.getString("t"), r.optString("l"), if (r.isNull("s")) null else r.optString("s").ifEmpty { null }, if (r.isNull("v")) null else r.get("v"),
            r.optDouble("min", 0.0).toFloat(), r.optDouble("max", 1.0).toFloat(), r.optDouble("step", 1.0).toFloat(), r.optString("u"),
            (0 until (o?.length() ?: 0)).map { o!!.getJSONArray(it) }.map { it.getString(0) to it.getString(1) }, r.optBoolean("none"), r.optBoolean("many"), r.optBoolean("own"), if (r.isNull("ask")) null else r.optString("ask").ifEmpty { null },
        )
    }
    private fun parse(o: JSONObject): MkState {
        val l = o.getJSONArray("layers")
        val s = o.optJSONObject("sel")
        return MkState(
            o.getString("id"), o.optString("name"), o.optBoolean("edited"), o.optString("state") == "aod", o.optBoolean("undo"), o.optBoolean("redo"),
            (0 until l.length()).map { l.getJSONObject(it) }.map { MkLayer(it.getString("id"), it.optString("name"), it.optString("icon"), it.optBoolean("hidden"), it.optBoolean("linked"), it.optBoolean("changed"), it.optString("sub").ifEmpty { null }, it.optBoolean("group"), it.optBoolean("inside")) },
            rows(o.optJSONArray("face")), rows(o.optJSONArray("night")), o.optBoolean("own", true), o.optJSONObject("bond")?.let { rows(JSONArray().put(it)).first() },
            s?.let { e ->
                val g = e.getJSONArray("groups")
                MkSel(
                    e.getString("id"), e.optString("type"), e.optString("name"), e.optString("icon"), e.optBoolean("linked"), e.optBoolean("changed"), e.optBoolean("lock"), e.optBoolean("only"), e.optBoolean("turn"), e.optInt("rot"),
                    (0 until g.length()).map { g.getJSONObject(it) }.map { MkGroup(it.getString("name"), rows(it.optJSONArray("rows"))) },
                )
            },
        )
    }

    companion object {
        private const val MAX = 24 * 1024 * 1024

        /** What can be added, in groups: the editor's name for it, the label and the icon. */
        val PARTS = listOf(
            "Time" to listOf(Triple("time", "Digital Time", "clock"), Triple("split", "Single Digits", "clock"), Triple("date", "Date", "calendar"), Triple("ampm", "AM / PM", "sun"), Triple("hand:hour", "Hour Hand", "arrow"), Triple("hand:minute", "Minute Hand", "arrow"), Triple("hand:second", "Second Hand", "timer"), Triple("dial", "Dial", "compass"), Triple("dial:hour", "Turning Hours", "compass"), Triple("dial:minute", "Turning Minutes", "compass"), Triple("dial:second", "Turning Seconds", "compass")),
            "Design" to listOf(Triple("text", "Text", "message"), Triple("shape:rect", "Shape", "diamond"), Triple("icon:heart", "Icon", "star"), Triple("image", "Picture", "camera"), Triple("film", "GIF", "game"), Triple("bg", "Background", "mountain")),
            "Health" to listOf(Triple("value:steps", "Steps", "steps"), Triple("ring:stepsPct", "Step Ring", "target"), Triple("bar:stepsPct", "Step Bar", "steps"), Triple("value:heart", "Heart Rate", "heart"), Triple("value:calories", "Calories", "calories"), Triple("ring:calPct", "Calorie Ring", "calories"), Triple("value:sleep", "Sleep", "sleep"), Triple("value:stress", "Stress", "stress"), Triple("value:spo2", "Blood Oxygen", "spo2"), Triple("ring:standPct", "Standing Ring", "stand")),
            "Weather and Band" to listOf(Triple("weather", "Weather", "partly"), Triple("value:temp", "Temperature", "temp"), Triple("value:battery", "Battery", "battery"), Triple("ring:battery", "Battery Ring", "battery"), Triple("bar:battery", "Battery Bar", "battery_h"), Triple("status", "Status Icon", "bluetooth")),
            "Touch" to listOf(Triple("spot", "Editable Part", "heart"), Triple("tap", "Shortcut Area", "check")),
        )
    }
}
