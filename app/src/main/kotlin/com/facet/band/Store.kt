package com.facet.band

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

class StoreDevice(val id: String, val name: String, val w: Int, val h: Int, val r: Int)
class StoreFile(val dev: String, val url: String, val size: Long, val sha: String, val label: String?) {
    /** The id this file gets in the library, so the Store knows what you already have. */
    val libraryId = sha.take(20)
    val name = url.substringAfterLast('/')
}
class StoreFace(
    val id: String, val name: String, val author: String, val authorUrl: String, val license: String, val source: String,
    val category: String, val description: String, val pic: String, val picPro: String?, val picAod: String?, val files: List<StoreFile>,
    val slug: String? = null,                           // its name in the OpenMemeBand Store, if it comes from there
    val tags: List<String> = emptyList(),
    val wide: Boolean = false,                                  // drawn for the Pro's wide screen; on a narrow one it is squeezed
)
/** A free face from AstroBox: a link to the file, and the maker's preview pictures, both in the maker's own repository. */
class LinkFile(val dev: String, val url: String, val size: Long)
class LinkFace(
    val id: String, val name: String, val original: String, val maker: String, val makerOwn: String?, val kind: String, val about: String,
    val page: String, val pics: List<String>, val partial: Boolean, val locked: Boolean, val files: List<LinkFile>,
)
class Catalog(val devices: List<StoreDevice>, val faces: List<StoreFace>)

/**
 * The online catalog: one JSON file and small pictures in Facet's own repository, faces from GitHub releases.
 * With their consent it also shows the faces of the OpenMemeBand Store (store.omb.touchtech.club), live and with their makers' names;
 * nothing about the owner or the band is sent there but the size of its screen.
 * Besides Updater.java this is the only code in the app that goes to GitHub. The other place is Xiaomi, for the key of the owner's band (link/Cloud.java, SignInPage).
 */
object Store {
    private const val BASE = "https://raw.githubusercontent.com/Aem2512/Facet/main/store/"
    private val HOSTS = setOf("raw.githubusercontent.com", "github.com", "release-assets.githubusercontent.com", "objects.githubusercontent.com", "store.omb.touchtech.club")
    private val pics = object : LruCache<String, Bitmap>(96 * 1024) { override fun sizeOf(k: String, b: Bitmap) = b.allocationByteCount / 1024 + 1 }   // in KB

    private fun saved(c: Context) = File(c.filesDir, "store.json")

    /** The catalog from the last visit, if there is one. */
    fun last(c: Context): Catalog? = try { parse(saved(c).readText()) } catch (_: Exception) { null }

    fun fetch(c: Context): Catalog {
        val text = String(get(BASE + "catalog.json", 4L * 1024 * 1024), Charsets.UTF_8)
        val cat = parse(text)
        saved(c).writeText(text)
        return cat
    }

    private fun parse(text: String): Catalog {
        val o = JSONObject(text)
        val d = o.getJSONArray("devices")
        val f = o.getJSONArray("faces")
        return Catalog(
            (0 until d.length()).map { d.getJSONObject(it) }.map { StoreDevice(it.getString("id"), it.getString("name"), it.getInt("w"), it.getInt("h"), it.getInt("r")) },
            (0 until f.length()).map { f.getJSONObject(it) }.map { x ->
                val a = x.getJSONArray("files")
                StoreFace(
                    x.getString("id"), x.getString("name"), x.optString("author"), x.optString("author_url"), x.optString("license"), x.optString("source"),
                    x.optString("category"), x.optString("description"), x.getString("pic"), x.optString("pic_pro").ifEmpty { null }, x.optString("pic_aod").ifEmpty { null },
                    (0 until a.length()).map { a.getJSONObject(it) }.map { StoreFile(it.getString("dev"), it.getString("url"), it.getLong("size"), it.getString("sha256"), it.optString("label").ifEmpty { null }) },
                    wide = x.optString("made_for") == "pro",
                )
            },
        )
    }

    // ------------------------------------------------------------------ the OpenMemeBand Store (docs/community-store.md in TouchTechClub/openmemeband)
    const val OMB = "https://store.omb.touchtech.club"
    /** Their name for a band's screen; null when they have no faces for it. */
    fun target(dev: String): String? = when (dev) { "band10" -> "band-212x520"; "band9" -> "band-192x490"; "band10pro", "band9pro" -> "band-336x480"; else -> null }
    private fun ombSaved(c: Context, target: String) = File(c.filesDir, "omb_$target.json")
    private fun ombFace(o: JSONObject): StoreFace? {
        val slug = o.optString("slug")
        val pic = o.optString("preview")
        if (!slug.matches(Regex("[a-z0-9-]{1,80}")) || !pic.startsWith("$OMB/f/") || o.optBoolean("sketchy")) return null
        val t = o.optJSONArray("tags")
        return StoreFace(
            "omb-$slug", o.optString("name").take(60), o.optJSONObject("author")?.optString("name").orEmpty().ifBlank { "Anonymous" }.take(60), "$OMB/faces/$slug", "OpenMemeBand Store", "$OMB/faces/$slug",
            COMMUNITY, o.optString("description").take(600), pic, null, o.optString("aodPreview").takeIf { it.startsWith("$OMB/f/") }, emptyList(), slug,
            (0 until (t?.length() ?: 0)).map { t!!.optString(it) },
        )
    }
    private fun ombList(a: JSONArray) = (0 until a.length()).mapNotNull { ombFace(a.getJSONObject(it)) }.distinctBy { it.id }
    fun ombLast(c: Context, target: String): List<StoreFace> = try { ombList(JSONArray(ombSaved(c, target).readText())) } catch (_: Exception) { emptyList() }
    /** All their faces for a screen, the most popular first. */
    fun ombFetch(c: Context, target: String): List<StoreFace> {
        val all = JSONArray()
        for (page in 1..20) {
            val o = JSONObject(String(get("$OMB/v1/faces?limit=60&page=$page&target=$target&sort=popular", 2L * 1024 * 1024), Charsets.UTF_8))
            val f = o.getJSONArray("faces")
            for (i in 0 until f.length()) all.put(f.getJSONObject(i))
            if (!o.optBoolean("more") || f.length() == 0) break
        }
        val l = ombList(all)
        if (l.isNotEmpty()) ombSaved(c, target).writeText(all.toString())
        return l
    }
    /** One of them with its text and its file for this screen. */
    fun ombDetail(f: StoreFace, dev: String): StoreFace {
        val t = target(dev) ?: throw IOException("No face for this band")
        val o = JSONObject(String(get("$OMB/v1/faces/${f.slug}?target=$t", 1024L * 1024), Charsets.UTF_8))
        val file = o.getString("file")
        val sha = o.getString("sha256")
        if (o.optString("target") != t || !file.startsWith("$OMB/f/") || !sha.matches(Regex("[0-9a-fA-F]{64}"))) throw IOException("No file for this band")
        val styles = o.optJSONArray("styles")?.length() ?: 0
        return StoreFace(f.id, f.name, f.author, f.authorUrl, f.license, f.source, f.category, o.optString("description").take(600), f.pic, null, f.picAod, listOf(StoreFile(dev, file, o.getLong("size"), sha.lowercase(), if (styles > 1) "$styles styles to choose from on the band" else null)), f.slug, f.tags)
    }
    const val COMMUNITY = "Community"

    /** The person behind Facet: their own designs have a tab of their own. */
    const val OWNER = "Emre"
    const val MINE = "By $OWNER"

    // ------------------------------------------------------------------ AstroBox: store/astrobox.json, made by tools/build_astrobox.py
    const val ASTROBOX = "AstroBox"
    private fun abSaved(c: Context) = File(c.filesDir, "astrobox.json")
    private fun abParse(text: String): List<LinkFace> {
        val a = JSONObject(text).getJSONArray("faces")
        return (0 until a.length()).map { a.getJSONObject(it) }.mapNotNull { x ->
            val repo = x.getString("repo")
            val commit = x.getString("commit")
            if (!repo.matches(Regex("[A-Za-z0-9-]+/[A-Za-z0-9._-]+")) || !commit.matches(Regex("[0-9a-f]{40}"))) return@mapNotNull null
            val f = x.getJSONArray("files")
            val p = x.optJSONArray("pics") ?: JSONArray()
            LinkFace(
                x.getString("id"), x.getString("name"), x.optString("original"), x.getString("maker"), x.optString("maker_own").ifEmpty { null }, x.getString("kind"), x.getString("about"),
                "https://github.com/$repo", (0 until p.length()).map { "https://raw.githubusercontent.com/$repo/$commit/" + Uri.encode(p.getString(it), "/") }, x.optBoolean("partial"), x.optBoolean("locked"),
                (0 until f.length()).map { f.getJSONObject(it) }.map { LinkFile(it.getString("dev"), "https://github.com/$repo/blob/$commit/" + Uri.encode(it.getString("path"), "/"), it.getLong("size")) },
            )
        }
    }
    /** AstroBox's own link to a face, which opens its app (docs: open-resource; the "abox.run" link of each face's repository). */
    fun abApp(f: LinkFace): Uri = Uri.parse("https://astrobox.online/open").buildUpon().appendQueryParameter("source", "resv2").appendQueryParameter("id", f.id.removePrefix("ab-")).appendQueryParameter("provider", "OfficialV2").build()
    val AB_GET: Uri = Uri.parse("https://astrobox.online/en/downloads/")
    fun abLast(c: Context): List<LinkFace> = try { abParse(abSaved(c).readText()) } catch (_: Exception) { emptyList() }
    fun abFetch(c: Context): List<LinkFace> {
        val text = String(get(BASE + "astrobox.json", 2L * 1024 * 1024), Charsets.UTF_8)
        val l = abParse(text)
        abSaved(c).writeText(text)
        return l
    }

    fun cachedPicture(path: String, wide: Int = 0): Bitmap? = pics.get("$path#$wide")

    /** A picture of the Store, made smaller while it is read if it is far wider than needed. */
    fun picture(c: Context, path: String, wide: Int = 0): Bitmap? {
        val key = "$path#$wide"
        pics.get(key)?.let { return it }
        return try {
            val f = File(File(c.cacheDir, "store").apply { mkdirs() }, path.filter { it.isLetterOrDigit() || it in "._-" }.let { n -> if (n.length < 120) n else MessageDigest.getInstance("SHA-256").digest(path.toByteArray()).joinToString("") { "%02x".format(it) } })
            if (!f.exists() || System.currentTimeMillis() - f.lastModified() > 7L * 86400_000) {
                val b = get(if (path.startsWith("https://")) path else BASE + path, 3L * 1024 * 1024)
                val tmp = File(f.path + ".tmp" + Thread.currentThread().id)
                tmp.writeBytes(b)
                tmp.renameTo(f)
            }
            val o = BitmapFactory.Options()
            if (wide > 0) {
                o.inJustDecodeBounds = true
                BitmapFactory.decodeFile(f.path, o)
                o.inJustDecodeBounds = false
                o.inSampleSize = 1
                while (o.outWidth / (o.inSampleSize * 2) >= wide) o.inSampleSize *= 2
            }
            BitmapFactory.decodeFile(f.path, o)?.also { pics.put(key, it) }
        } catch (_: Exception) {
            null
        }
    }

    /** Downloads a face and checks that it is exactly the file the catalog names. */
    fun download(f: StoreFile, progress: (Float) -> Unit): ByteArray {
        val b = get(f.url, f.size) { progress(it.toFloat() / f.size) }
        val sha = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }
        if (b.size.toLong() != f.size || !sha.equals(f.sha, true)) throw IOException("The download is damaged.")
        return b
    }

    private fun get(url: String, max: Long, progress: (Long) -> Unit = {}): ByteArray {
        var at = url
        repeat(5) {
            val u = URL(at)
            if (u.protocol != "https" || u.host !in HOSTS) throw IOException("Not a Store address")
            val c = u.openConnection() as HttpURLConnection
            try {
                c.instanceFollowRedirects = false
                c.connectTimeout = 15000
                c.readTimeout = 20000
                c.setRequestProperty("User-Agent", "Facet")
                val code = c.responseCode
                if (code in 300..399) {
                    at = URL(u, c.getHeaderField("Location") ?: throw IOException("No address")).toString()
                    return@repeat
                }
                if (code != 200) throw IOException("The Store answered $code")
                val out = ByteArrayOutputStream()
                val buf = ByteArray(32768)
                c.inputStream.use { s ->
                    while (true) {
                        val n = s.read(buf)
                        if (n < 0) break
                        if (out.size() + n > max) throw IOException("Too big")
                        out.write(buf, 0, n)
                        progress(out.size().toLong())
                    }
                }
                return out.toByteArray()
            } finally {
                c.disconnect()
            }
        }
        throw IOException("Too many redirects")
    }

    /** Other places with faces. Their files are opened in the browser and come back through "Open with". */
    val SITES = listOf(
        Triple("Watchfaces by Hassan Shakil", "Free and open source", Uri.parse("https://watchfaces.ihassn.com")),
        Triple("OpenMemeBand Store", "Where the Community faces come from", Uri.parse(OMB)),
        Triple("AmazfitWatchFaces", "The biggest community site", Uri.parse("https://amazfitwatchfaces.com")),
        Triple("AstroBox", "Community store, free and paid", Uri.parse("https://astrobox.online")),
    )
    val SUBMIT: Uri = Uri.parse("https://github.com/Aem2512/Facet/issues/new?template=face.yml")
}
