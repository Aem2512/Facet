package com.facet.band

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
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
    val wide: Boolean,                                  // drawn for the Pro's wide screen; on a narrow one it is squeezed
)
class Catalog(val devices: List<StoreDevice>, val faces: List<StoreFace>)

/**
 * The online catalog: one JSON file and small pictures in Facet's own repository, faces from GitHub releases.
 * Besides Updater.java this is the only code in the app that goes to GitHub. The other place is Xiaomi, for the key of the owner's band (link/Cloud.java, SignInPage).
 */
object Store {
    private const val BASE = "https://raw.githubusercontent.com/Aem2512/Facet/main/store/"
    private val HOSTS = setOf("raw.githubusercontent.com", "github.com", "release-assets.githubusercontent.com", "objects.githubusercontent.com")
    private val pics = LruCache<String, Bitmap>(160)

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
                    x.optString("made_for") == "pro",
                )
            },
        )
    }

    fun cachedPicture(path: String): Bitmap? = pics.get(path)

    fun picture(c: Context, path: String): Bitmap? {
        pics.get(path)?.let { return it }
        return try {
            val f = File(File(c.cacheDir, "store").apply { mkdirs() }, path.filter { it.isLetterOrDigit() || it in "._-" })
            if (!f.exists() || System.currentTimeMillis() - f.lastModified() > 7L * 86400_000) {
                val b = get(BASE + path, 2L * 1024 * 1024)
                val tmp = File(f.path + ".tmp" + Thread.currentThread().id)
                tmp.writeBytes(b)
                tmp.renameTo(f)
            }
            BitmapFactory.decodeFile(f.path)?.also { pics.put(path, it) }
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
        Triple("OpenMemeBand Store", "Made for Band 10 and 11, with their app", Uri.parse("https://store.omb.touchtech.club")),
        Triple("AmazfitWatchFaces", "The biggest community site", Uri.parse("https://amazfitwatchfaces.com")),
        Triple("AstroBox", "Community store, free and paid", Uri.parse("https://astrobox.online")),
    )
    val SUBMIT: Uri = Uri.parse("https://github.com/Aem2512/Facet/issues/new?template=face.yml")
}
