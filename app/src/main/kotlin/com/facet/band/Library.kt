package com.facet.band

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.util.zip.ZipInputStream

/** One imported face. The file is stored under its own hash, so the same face is never kept twice. */
data class Face(
    val id: String, val name: String, val file: String, val added: Long, val bytes: Long,
    val faceId: String = "", val device: String = "", val w: Int = 0, val h: Int = 0, val r: Int = 0,
    val lua: Boolean = false, val aod: Boolean = false, val slots: Int = 0, val files: Int = 0, val pics: Int = 0,
    val maker: String = "",                             // the project it was made from, in the face maker
)

class ReadResult(val faces: List<Pair<String, ByteArray>>, val problem: String?)

/** The faces on this phone (private app storage). */
object Library {
    private const val MAX_FILE = 64 * 1024 * 1024
    private const val MAX_TOTAL = 192L * 1024 * 1024
    private const val MAX_ENTRIES = 3000
    private val MAGIC = byteArrayOf(0x5A, 0xA5.toByte(), 0x34, 0x12)

    private fun dir(c: Context) = File(c.filesDir, "faces").apply { mkdirs() }
    private fun index(c: Context) = File(c.filesDir, "faces.json")
    fun file(c: Context, id: String) = File(dir(c), "${safe(id)}.bin")
    fun preview(c: Context, id: String) = File(dir(c), "${safe(id)}.png")
    private fun safe(id: String) = id.filter { it.isLetterOrDigit() }

    @Synchronized
    fun load(c: Context): List<Face> = try {
        val a = JSONArray(index(c).readText())
        (0 until a.length()).map { a.getJSONObject(it) }.map { o ->
            Face(
                o.getString("id"), o.getString("name"), o.optString("file"), o.optLong("added"), o.optLong("bytes"),
                o.optString("faceId"), o.optString("device"), o.optInt("w"), o.optInt("h"), o.optInt("r"),
                o.optBoolean("lua"), o.optBoolean("aod"), o.optInt("slots"), o.optInt("files"), o.optInt("pics"), o.optString("maker"),
            )
        }.filter { file(c, it.id).exists() }
    } catch (_: Exception) {
        emptyList()
    }

    @Synchronized
    fun save(c: Context, faces: List<Face>) {
        val a = JSONArray()
        for (f in faces) a.put(
            JSONObject().put("id", f.id).put("name", f.name).put("file", f.file).put("added", f.added).put("bytes", f.bytes)
                .put("faceId", f.faceId).put("device", f.device).put("w", f.w).put("h", f.h).put("r", f.r)
                .put("lua", f.lua).put("aod", f.aod).put("slots", f.slots).put("files", f.files).put("pics", f.pics).put("maker", f.maker),
        )
        val tmp = File(c.filesDir, "faces.json.tmp")
        tmp.writeText(a.toString())
        tmp.renameTo(index(c))
    }

    /** A face number of the same length that starts like this one. */
    fun number(like: String): String { val n = maxOf(like.length, 10); return like.take(n - 5).padEnd(n - 5, '0') + (0..99999).random().toString().padStart(5, '0') }

    /** A copy the band takes for another face: with its own number and name. Null when the file has no place for them. */
    fun twin(b: ByteArray, number: String, title: String): ByteArray? = try {
        if (starts(b, 0, MAGIC)) {
            val o = b.copyOf()
            val id = number.toByteArray(Charsets.US_ASCII)
            for (i in 0 until 32) if (i < id.size || o[0x28 + i] != 0.toByte()) o[0x28 + i] = id.getOrElse(i) { 0 }
            // the title stands in the head, unless it's kept in a table of several languages
            if (!(0..3).all { o[0x68 + it] == 0xFF.toByte() }) { var t = title; while (t.toByteArray().size > 55) t = t.dropLast(1); val n = t.toByteArray(); for (i in 0 until 56) o[0x68 + i] = n.getOrElse(i) { 0 } }
            o
        } else if (band7(b)) {
            val out = ByteArrayOutputStream()
            java.util.zip.ZipOutputStream(out).use { z ->
                ZipInputStream(ByteArrayInputStream(b)).use { s ->
                    generateSequence { s.nextEntry }.forEach { e ->
                        var d = limited(s, MAX_FILE)
                        if (e.name == "app.json") { val j = JSONObject(d.toString(Charsets.UTF_8).removePrefix("\uFEFF")); j.getJSONObject("app").put("appId", number.toLong()).put("appName", title); d = j.toString().toByteArray() }
                        // stored, not packed, like the faces known to install
                        val c = java.util.zip.CRC32().apply { update(d) }
                        z.putNextEntry(java.util.zip.ZipEntry(e.name).apply { method = java.util.zip.ZipEntry.STORED; size = d.size.toLong(); compressedSize = d.size.toLong(); crc = c.value })
                        z.write(d); z.closeEntry()
                    }
                }
            }
            out.toByteArray()
        } else null
    } catch (_: Exception) {
        null
    }

    fun idOf(b: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(b).take(10).joinToString("") { "%02x".format(it) }

    fun nameOf(c: Context, uri: Uri): String {
        try {
            c.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { q ->
                if (q.moveToFirst()) q.getString(0)?.let { return it }
            }
        } catch (_: Exception) {
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "face.bin"
    }

    /** Every face inside a file: the file itself, or whatever a zip or rpk around it holds. */
    fun read(c: Context, uri: Uri): ReadResult = try {
        val bytes = c.contentResolver.openInputStream(uri)?.use { limited(it, MAX_FILE) }
        if (bytes == null) ReadResult(emptyList(), "The file could not be read.") else extract(nameOf(c, uri), bytes)
    } catch (_: TooBig) {
        ReadResult(emptyList(), "The file is too big for a band face.")
    } catch (_: Exception) {
        ReadResult(emptyList(), "The file could not be read.")
    }

    fun extract(name: String, bytes: ByteArray): ReadResult {
        val out = mutableListOf<Pair<String, ByteArray>>()
        val budget = longArrayOf(MAX_TOTAL, MAX_ENTRIES.toLong())
        collect(name, bytes, 0, out, budget)
        return ReadResult(out, if (out.isEmpty()) "No Xiaomi band face was found in ${name.take(60)}." else null)
    }

    private fun collect(name: String, b: ByteArray, depth: Int, out: MutableList<Pair<String, ByteArray>>, budget: LongArray) {
        if (starts(b, 0, MAGIC)) {
            out += name to b
            return
        }
        if (b.size > 4 && b[0] == 'P'.code.toByte() && b[1] == 'K'.code.toByte() && depth < 3) {
            if (band7(b)) { out += name to b; return }
            ZipInputStream(ByteArrayInputStream(b)).use { z ->
                while (true) {
                    val e = z.nextEntry ?: break
                    if (--budget[1] < 0) return
                    if (e.isDirectory) continue
                    val n = e.name.substringAfterLast('/')
                    val d = limited(z, minOf(MAX_FILE.toLong(), budget[0]).toInt())
                    budget[0] -= d.size.toLong()
                    if (starts(d, 0, MAGIC) || starts(d, 0, byteArrayOf(0x50, 0x4B))) {
                        // "watchface.bin" says nothing: use the archive's name for it
                        val plain = n.substringBeforeLast('.').lowercase()
                        val label = if (plain in setOf("watchface", "resource", "binfile", "face")) name.substringBeforeLast('.') + ".bin" else n
                        collect(label, d, depth + 1, out, budget)
                    }
                }
            }
            return
        }
        // a face wrapped in a small header of its own
        val at = (1 until minOf(b.size - 256, 65536).coerceAtLeast(1)).firstOrNull { starts(b, it, MAGIC) }
        if (at != null) out += name to b.copyOfRange(at, b.size)
    }

    /** The zip of a Band 7 face: app.json that names a watch face, at the top. */
    private fun band7(b: ByteArray): Boolean = try {
        ZipInputStream(ByteArrayInputStream(b)).use { z ->
            var n = 0
            generateSequence { z.nextEntry }.firstOrNull { it.name == "app.json" || ++n > MAX_ENTRIES }?.takeIf { it.name == "app.json" }
                ?.let { JSONObject(limited(z, 1 shl 20).toString(Charsets.UTF_8).removePrefix("\uFEFF")).optJSONObject("app")?.optString("appType") == "watchface" } ?: false
        }
    } catch (_: Exception) {
        false
    }

    private fun starts(b: ByteArray, at: Int, m: ByteArray): Boolean = b.size >= at + m.size && m.indices.all { b[at + it] == m[it] }

    private class TooBig : Exception()

    private fun limited(s: InputStream, max: Int): ByteArray {
        val o = ByteArrayOutputStream()
        val buf = ByteArray(65536)
        while (true) {
            val n = s.read(buf)
            if (n < 0) return o.toByteArray()
            if (o.size() + n > max) throw TooBig()
            o.write(buf, 0, n)
        }
    }
}
