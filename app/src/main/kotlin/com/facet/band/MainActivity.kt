package com.facet.band

import android.content.ContentValues
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

class MainActivity : ComponentActivity() {
    lateinit var band: Band
    private var queue = ArrayDeque<Pair<String, ByteArray>>()
    private var waiting = false
    var goHome by mutableStateOf(0)
    var toUpdates by mutableStateOf(0)
    var resumed by mutableStateOf(0)                // counts returns, so pages re-read permissions
    var sharePicture = false
    val store = StoreState()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        band = Band(applicationContext)
        band.onShot = { kind, png -> picture(kind, png) }
        bars(Prefs.str(this, "theme", "system"))
        awake(Prefs.on(this, "awake", false))
        setContent { FacetApp(this, band) }
        if (!Prefs.on(this, "samples", false)) samples()
        Updater.schedule(this, false)
        if (savedInstanceState == null) {
            take(intent)
            if (intent?.getStringExtra("page") == "updates") toUpdates++
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        take(intent)
        if (intent.getStringExtra("page") == "updates") toUpdates++
    }

    override fun onPause() {
        band.pause()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        band.resume()
        resumed++
    }

    fun bars(theme: String) {
        val style = when (theme) {
            "dark" -> SystemBarStyle.dark(Color.TRANSPARENT)
            "light" -> SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
            else -> SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT)
        }
        enableEdgeToEdge(style, style)
        window.isNavigationBarContrastEnforced = false
    }

    fun awake(on: Boolean) {
        if (on) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    // ------------------------------------------------------------------ faces coming in
    /** The owner's own faces, so there is something on the band from the first second. */
    private fun samples() {
        Prefs.set(this, "samples", true)
        band.loading = true
        Thread {
            // the last one is the one on the band
            val list = listOf("ZoomVakitClock.bin", "ZoomDial.bin").mapNotNull { n ->
                try { n to assets.open("faces/$n").use { it.readBytes() } } catch (_: Exception) { null }
            }
            runOnUiThread { enqueue(list, false) }
        }.start()
    }

    /** The same faces for the Band 7, for owners of one. */
    fun samples7() {
        if (Prefs.on(this, "samples7b", false)) return
        Prefs.set(this, "samples7b", true)
        // the first versions stayed black on the band
        listOf("a0ba92469aac6bd88a2c", "4402cc57c2a3466225cc").filter { id -> band.faces.any { it.id == id } }.forEach { band.delete(it) }
        Thread {
            val list = (assets.list("faces7") ?: emptyArray()).mapNotNull { n -> try { n to assets.open("faces7/$n").use { it.readBytes() } } catch (_: Exception) { null } }
            runOnUiThread { enqueue(list, false) }
        }.start()
    }

    private fun take(i: Intent?) {
        if (i == null) return
        val uris = when (i.action) {
            Intent.ACTION_VIEW -> listOfNotNull(i.data)
            Intent.ACTION_SEND -> listOfNotNull(i.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java))
            Intent.ACTION_SEND_MULTIPLE -> i.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
            else -> return
        }
        import(uris)
    }

    fun import(uris: List<Uri>) {
        if (uris.isEmpty()) return
        band.say(if (uris.size == 1) "Reading the file…" else "Reading ${uris.size} files…", 20000)
        Thread {
            val found = mutableListOf<Pair<String, ByteArray>>()
            var problem: String? = null
            for (u in uris.take(200)) {
                if (u.scheme != "content") continue
                val r = Library.read(this, u)
                found += r.faces
                if (r.problem != null) problem = r.problem
            }
            runOnUiThread { if (found.isEmpty()) band.say(problem ?: "No face was found.", 6000) else enqueue(found, true) }
        }.start()
    }

    private var added = 0
    private var failed: String? = null
    private var show = false
    private var lastFace: Face? = null

    fun enqueue(l: List<Pair<String, ByteArray>>, open: Boolean) {
        queue.addAll(l)
        show = show || open
        next()
    }

    /** One face at a time: the engine reads it, then it joins the library. */
    fun next() {
        if (waiting || !band.ready) return
        val (name, bytes) = queue.removeFirstOrNull() ?: run {
            val f = lastFace ?: run {
                failed?.let { band.say(it, 6000); band.loading = false }
                failed = null
                return
            }
            if (show) {
                goHome++
                band.open(f.id)
                band.say(failed ?: if (added == 1) "Added" else "$added faces added", if (failed != null) 6000 else 2600)
            } else if (band.current == null) {
                band.open(f.id, true)
            }
            added = 0; failed = null; show = false; lastFace = null; band.loading = false
            return
        }
        waiting = true
        Thread {
            band.add(name, bytes) { face, error ->
                runOnUiThread {
                    waiting = false
                    if (face != null) { added++; lastFace = face } else failed = "$name: $error"
                    next()
                }
            }
        }.start()
    }

    // ------------------------------------------------------------------ files going out
    private fun picture(kind: String, png: ByteArray) {
        val name = "Facet_" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")) + ".png"
        if (sharePicture) {
            sharePicture = false
            val f = Band.shared(this, name)
            f.writeBytes(png)
            share(f, "image/png")
            return
        }
        try {
            val v = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, name)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Facet")
            }
            val u = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v) ?: throw IllegalStateException()
            contentResolver.openOutputStream(u)!!.use { it.write(png) }
            band.say(if (kind == "face") "Face saved to Pictures/Facet" else "Saved to Pictures/Facet")
        } catch (_: Exception) {
            band.say("The picture could not be saved.")
        }
    }

    fun shareFace(f: Face) {
        val out = Band.shared(this, f.file.filter { it.isLetterOrDigit() || it in "._- ()" }.ifBlank { "face.bin" })
        Library.file(this, f.id).copyTo(out, true)
        share(out, "application/octet-stream")
    }

    private fun share(f: java.io.File, mime: String) {
        val u = FileProvider.getUriForFile(this, "com.facet.band.files", f)
        val i = Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        i.clipData = android.content.ClipData.newRawUri(null, u)
        startActivity(Intent.createChooser(i, null))
    }
}
