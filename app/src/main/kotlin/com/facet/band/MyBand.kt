package com.facet.band

import android.Manifest
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.facet.band.link.Keys
import com.facet.band.link.MiBand
import com.facet.band.link.ZeppBand
import org.json.JSONObject
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** A band paired with this phone, or known from the owner's account. */
data class Paired(val name: String, val mac: String) {
    val short get() = name.removePrefix("Xiaomi ")
    /** The Band 7 is another kind: Zepp OS, over Bluetooth Low Energy. */
    val seven get() = SEVEN.containsMatchIn(name)
    val works get() = seven || SERIAL.containsMatchIn(name)
    fun takes(f: Face) = f.device.endsWith(" 7") == seven

    companion object {
        val ANY = Regex("""\bBand (7|8|9|10|11)\b""", RegexOption.IGNORE_CASE)
        private val SERIAL = Regex("""Smart Band (9|10|11)( Pro)? [0-9A-Z]{4}$""")        // these speak Bluetooth serial
        private val SEVEN = Regex("""Band 7(?! Pro)\b""", RegexOption.IGNORE_CASE)
    }
}

/** What the band is being asked right now. */
sealed interface Job {
    val face: Face?
    data class Working(override val face: Face?, val step: String, val percent: Int?) : Job
    data class Done(override val face: Face?) : Job
    data class Failed(override val face: Face?, val title: String, val help: String, val taken: Boolean, val key: Boolean) : Job
}

class OnBand(val id: String, val name: String, val current: Boolean, val removable: Boolean)

/** The owner's real band: which one, its key, and sending faces to it. */
class MyBand(private val app: Context) {
    var paired by mutableStateOf(emptyList<Paired>())
    var mac by mutableStateOf(Prefs.str(app, "bandMac", ""))
    var keys by mutableStateOf(0)                       // counts changes of the saved keys
    var job by mutableStateOf<Job?>(null)
    var info by mutableStateOf<MiBand.Info?>(null)
    var faces by mutableStateOf<List<OnBand>?>(null)
    var library: () -> List<Face> = { emptyList() }     // names for the numbers a Band 7 gives
    var pending by mutableStateOf<Face?>(null)          // waits until the band is set up
    private val main = Handler(Looper.getMainLooper())
    private val lines = ArrayDeque<String>()
    @Volatile private var open: Closeable? = null
    @Volatile private var stopped = false
    private var turn = 0

    // which version of each face the band has: its number to the file's own id and the number it got there. For the marks in the Library.
    private fun placedAll() = try { JSONObject(Prefs.str(app, "onBand", "{}")) } catch (_: Exception) { JSONObject() }
    private var placed by mutableStateOf<Map<String, String>?>(null)
    private fun placedOn(m: String): Map<String, String> = placedAll().optJSONObject(m)?.let { o -> o.keys().asSequence().associateWith { o.getString(it) } }.orEmpty()
    private fun place(m: String, l: Map<String, String>) { Prefs.set(app, "onBand", placedAll().put(m, JSONObject(l)).toString()); placed = null; keys++ }
    private fun numberOf(m: String, faceId: String) = placedOn(m)[faceId]?.substringAfter(' ')
    enum class Mark { New, On, Old }
    /** Whether the band has this face, and in this version. Read [keys] to be told of changes. */
    fun mark(f: Face): Mark {
        val b = bandFor(f) ?: return Mark.New
        val l = (if (b.mac == mac) placed ?: placedOn(mac).also { placed = it } else placedOn(b.mac))
        return when (l[f.faceId]?.substringBefore(' ')) { null -> Mark.New; f.id -> Mark.On; else -> Mark.Old }
    }
    /** What the band says it has: faces removed there lose their mark. */
    private fun seen(m: String, l: List<OnBand>?) { if (l == null) return; val old = placedOn(m); val now = old.filter { (_, v) -> l.any { it.id == v.substringAfter(' ') } }; if (now.size != old.size) place(m, now) }

    val allowed get() = app.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
    val current: Paired? get() = paired.firstOrNull { it.mac == mac && it.works }
    val ready get() = allowed && current != null && hasKey(mac)
    private val adapter get() = app.getSystemService(BluetoothManager::class.java)?.adapter
    val bluetoothOn get() = pretend != null || pretend7 != null || try { adapter?.isEnabled == true } catch (_: SecurityException) { false }

    /** Reads the phone's paired bands again. */
    fun look() {
        val l = try {
            if (allowed) adapter?.bondedDevices.orEmpty().filter { Paired.ANY.containsMatchIn(it.name.orEmpty()) }.map { Paired(it.name, it.address) } else emptyList()
        } catch (_: SecurityException) {
            emptyList()
        }
        // a Band 7 isn't always in the phone's own list; the account names it too
        val known = names().let { o -> o.keys().asSequence().map { Paired(o.getString(it), it) }.filter { b -> b.seven && l.none { it.mac.equals(b.mac, true) } }.toList() }
        paired = (l + (if (allowed) known else emptyList()) + listOfNotNull(pretend?.let { Paired("Xiaomi Smart Band 11 TEST", "00:00:00:00:00:00") }, pretend7?.let { Paired("Xiaomi Smart Band 7", "00:00:00:00:00:07") })).sortedByDescending { it.works }
        if (paired.none { it.mac == mac && it.works }) (paired.firstOrNull { it.works && hasKey(it.mac) } ?: paired.firstOrNull { it.works })?.let { choose(it) }
    }
    fun choose(b: Paired) { if (mac != b.mac) { mac = b.mac; placed = null; info = null; faces = null; Prefs.set(app, "bandMac", b.mac) } }

    private fun names() = try { JSONObject(Prefs.str(app, "bandNames", "{}")) } catch (_: Exception) { JSONObject() }
    fun saveName(m: String, name: String) = Prefs.set(app, "bandNames", names().put(m, name.take(60)).toString())
    /** The band a face is for: the selected one, or another one that takes it. */
    fun bandFor(f: Face): Paired? = current?.takeIf { it.takes(f) } ?: paired.filter { it.works && it.takes(f) }.let { l -> l.firstOrNull { hasKey(it.mac) } ?: l.firstOrNull() }

    // ------------------------------------------------------------------ keys: encrypted with one that never leaves the phone's key store
    private fun lock(): SecretKey {
        val s = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (s.getKey("band", null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder("band", KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    }
    private fun all() = try { JSONObject(Prefs.str(app, "bandKeys", "{}")) } catch (_: Exception) { JSONObject() }
    fun hasKey(m: String) = m.isNotEmpty() && all().has(m)
    fun saveKey(m: String, key: String): Boolean {
        val k = Keys.parse(key) ?: return false
        return try {
            val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, lock()) }
            Prefs.set(app, "bandKeys", all().put(m, Base64.encodeToString(c.iv + c.doFinal(k), Base64.NO_WRAP)).toString())
            keys++
            true
        } catch (_: Exception) {
            false
        }
    }
    private fun key(m: String): ByteArray? = try {
        val b = Base64.decode(all().getString(m), Base64.NO_WRAP)
        Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, lock(), GCMParameterSpec(128, b, 0, 12)) }.doFinal(b, 12, b.size - 12)
    } catch (_: Exception) {
        null
    }
    fun forget() { Prefs.set(app, "bandKeys", "{}"); Prefs.set(app, "bandNames", "{}"); info = null; faces = null; keys++ }

    // ------------------------------------------------------------------ talking
    fun note(s: String) { synchronized(lines) { lines.addLast(s); while (lines.size > 300) lines.removeFirst() } }
    /** For the owner to copy when something doesn't work. Holds no keys, addresses or serial numbers. */
    fun log() = synchronized(lines) { "Facet ${app.packageManager.getPackageInfo(app.packageName, 0).versionName}, Android ${Build.VERSION.SDK_INT}, ${current?.name?.dropLast(5)}\n" + lines.joinToString("\n") }

    /** What both kinds of band can do. */
    private interface Link { fun install(b: ByteArray, id: String, before: String?, p: MiBand.Progress): String; fun info(): MiBand.Info?; fun faces(): List<OnBand>?; fun use(id: String); fun remove(id: String) }
    private class Serial(val m: MiBand) : Link {
        override fun install(b: ByteArray, id: String, before: String?, p: MiBand.Progress): String = m.install(b, before, p)
        override fun info(): MiBand.Info? = m.info()
        override fun faces() = m.faces()?.map { OnBand(it.id, it.name, it.current, it.removable) }
        override fun use(id: String) { m.use(id) }
        override fun remove(id: String) { m.remove(id) }
    }
    private inner class Seven(val z: ZeppBand) : Link {
        override fun install(b: ByteArray, id: String, before: String?, p: MiBand.Progress): String { z.install(b, p); id.toIntOrNull()?.let { try { if (!z.use(it)) note("not shown by itself") } catch (e: IOException) { note("not shown: ${e.message}") } }; return id }
        override fun info(): MiBand.Info? = null
        override fun faces(): List<OnBand>? {
            val l = z.faces() ?: return null
            val now = z.current()
            val named = library().filter { it.device.endsWith(" 7") }.associate { it.faceId to it.name }
            return l.map { val n = Integer.toUnsignedString(it); OnBand(n, named[n] ?: if (it in 0x2c00..0x2fff) "Built-in face" else "Face $n", it == now, false) }
        }
        override fun use(id: String) { z.use(Integer.parseUnsignedInt(id)) }
        override fun remove(id: String) { }
    }

    fun install(f: Face) {
        val b = bandFor(f)
        if (b == null || !hasKey(b.mac)) { pending = f; b?.let { choose(it) }; return }
        choose(b)
        talk(f) { m, id ->
            val number = m.install(Library.file(app, f.id).readBytes(), f.faceId, numberOf(b.mac, f.faceId)) { p -> post(id) { job = Job.Working(f, if (p >= 99) "Installing…" else "Sending…", p) } }
            val l = try { m.faces() } catch (_: IOException) { null }
            post(id) { faces = l ?: faces; place(b.mac, placedOn(b.mac) + (f.faceId to "${f.id} $number")); job = Job.Done(f) }
        }
    }
    fun refresh() = talk(null) { m, id -> val i = m.info(); val l = m.faces(); post(id) { info = i; faces = l.orEmpty(); seen(mac, l); job = null } }
    fun use(x: String) = talk(null) { m, id -> m.use(x); val l = m.faces(); post(id) { faces = l ?: faces; job = null } }
    fun remove(x: String) = talk(null) { m, id -> m.remove(x); val l = m.faces(); post(id) { faces = l ?: faces; seen(mac, l); job = null } }
    fun cancel() {
        turn++
        stopped = true
        job = null
        val o = open
        Thread { try { o?.close() } catch (_: IOException) { } }.start()
    }

    private fun post(id: Int, f: () -> Unit) { main.post { if (id == turn) f() } }

    private fun talk(face: Face?, what: (Link, Int) -> Unit) {
        if (job is Job.Working) return
        val band = current ?: return
        val id = ++turn
        stopped = false
        job = Job.Working(face, "Connecting…", null)
        note("--- ${if (face == null) "ask" else "install"}, ${if (band.seven) "Band 7" else "serial"}")
        Thread {
            var wire: Wire? = null
            try {
                val key = key(band.mac) ?: throw Problem("The key can't be read", "Sign in or enter it again.", key = true)
                if (band.seven) { seven(band, key) { z -> what(Seven(z), id) } } else {
                    wire = connect(band)
                    open = wire
                    MiBand(wire.input, wire.output, key) { note(it) }.use { m ->
                        m.open(Build.MODEL, Build.VERSION.SDK_INT)
                        what(Serial(m), id)
                    }
                }
            } catch (e: Exception) {
                note("${e.javaClass.simpleName} ${if (e is MiBand.Trouble) "${e.why}: ${e.message}" else if (e is Problem) e.title else ""}")
                if (!stopped) post(id) { job = failed(face, e) }
            } finally {
                try { wire?.close() } catch (_: IOException) { }
                open = null
            }
        }.start()
    }

    private class Problem(val title: String, val help: String, val taken: Boolean = false, val key: Boolean = false) : Exception(title)
    private class Wire(val input: InputStream, val output: OutputStream, private val end: Closeable) : Closeable { override fun close() = end.close() }

    /** Talks to a Band 7: over the radio, or to the pretend one of the emulator check. */
    private fun seven(b: Paired, key: ByteArray, what: (ZeppBand) -> Unit) {
        pretend7?.let { port ->
            java.net.Socket("10.0.2.2", port).use { s ->
                val o = java.io.DataOutputStream(s.getOutputStream()); val i = java.io.DataInputStream(s.getInputStream())
                val z = ZeppBand(object : ZeppBand.Radio { override fun send(where: Int, packet: ByteArray) = synchronized(o) { o.writeInt(where); o.writeInt(packet.size); o.write(packet); o.flush() }; override fun room() = 244 }, key) { note(it) }
                Thread { try { while (true) { val w = i.readInt(); val p = ByteArray(i.readInt()); i.readFully(p); z.got(w, p) } } catch (_: IOException) { z.lost("closed") } }.start()
                open = s
                z.open()
                what(z)
            }
            return
        }
        val a = adapter
        if (!allowed) throw Problem("Facet may not use Bluetooth", "Allow Nearby devices for Facet and try again.")
        if (a == null || !bluetoothOn) throw Problem("Bluetooth is off", "Turn it on and try again.")
        var last: IOException? = null
        for (n in 0..2) {
            val r = BleRadio(app) { note(it) }
            val z = ZeppBand(r, key) { note(it) }
            r.band = z
            open = r
            try {
                // bands use an address of the "random" kind when its first two bits are set
                val random = b.mac.take(2).toIntOrNull(16)?.let { it and 0xc0 == 0xc0 } == true
                val d = if (Build.VERSION.SDK_INT >= 33 && n > 0 && random) a.getRemoteLeDevice(b.mac, android.bluetooth.BluetoothDevice.ADDRESS_TYPE_RANDOM) else a.getRemoteDevice(b.mac)
                try { r.connect(d) } catch (e: IOException) { note("radio: ${e.message}"); last = e; if (stopped) throw e; Thread.sleep(700); continue }
                z.open()
                r.grow()
                what(z)
                return
            } catch (_: SecurityException) {
                throw Problem("Facet may not use Bluetooth", "Allow Nearby devices for Facet and try again.")
            } finally {
                r.close()
            }
        }
        if (stopped && last != null) throw last
        throw Problem("The band can't be reached", "Keep it next to the phone. $TAKEN", taken = true)
    }

    private fun connect(b: Paired): Wire {
        pretend?.let { p -> val s = java.net.Socket("10.0.2.2", p); return Wire(s.getInputStream(), s.getOutputStream(), s) }
        try {
            val a = adapter
            if (a == null || !a.isEnabled) throw Problem("Bluetooth is off", "Turn it on and try again.")
            val d = a.getRemoteDevice(b.mac)
            for (n in 0..1) {
                val s = d.createRfcommSocketToServiceRecord(SERIAL)
                open = s
                try {
                    s.connect()
                    return Wire(s.inputStream, s.outputStream, s)
                } catch (e: IOException) {
                    note("no connection")
                    try { s.close() } catch (_: IOException) { }
                    if (stopped) throw e
                    Thread.sleep(900)
                }
            }
            throw Problem("The band can't be reached", TAKEN, taken = true)
        } catch (_: SecurityException) {
            throw Problem("Facet may not use Bluetooth", "Allow Nearby devices for Facet and try again.")
        }
    }

    private fun failed(f: Face?, e: Exception): Job.Failed = when {
        e is Problem -> Job.Failed(f, e.title, e.help, e.taken, e.key)
        e is MiBand.Trouble -> when (e.why!!) {
            MiBand.Why.SILENT -> Job.Failed(f, "The band doesn't answer", TAKEN, true, false)
            MiBand.Why.LOST -> Job.Failed(f, "The connection broke off", "Keep the band next to the phone and try again. $TAKEN", true, false)
            MiBand.Why.WRONG_KEY -> Job.Failed(f, "The key doesn't fit", "It changes when the band is paired again. Sign in once more to get the new one.", false, true)
            MiBand.Why.BUSY -> Job.Failed(f, "The band is busy", "Go back to its watch face and try again.", false, false)
            MiBand.Why.LOW_BATTERY -> Job.Failed(f, "The band's battery is low", "Charge it a little first.", false, false)
            MiBand.Why.FULL, MiBand.Why.TOO_MANY -> Job.Failed(f, "The band is full", "Remove a face from it first, under My Band.", false, false)
            MiBand.Why.NOT_A_FACE -> Job.Failed(f, "This file can't be installed", "It isn't in this band's format.", false, false)
            MiBand.Why.REFUSED -> Job.Failed(f, "The band refused it", e.message.orEmpty(), false, false)
            MiBand.Why.BROKEN -> Job.Failed(f, "The band couldn't install it", "It may be made for another model.", false, false)
        }
        else -> Job.Failed(f, "Something went wrong", "Copy the log under My Band to see more.", false, false)
    }

    val hasFitness get() = try { app.packageManager.getPackageInfo(FITNESS, 0); true } catch (_: Exception) { false }
    fun fitnessSettings(c: Context) { try { c.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$FITNESS"))) } catch (_: Exception) { } }
    fun openFitness(c: Context) { app.packageManager.getLaunchIntentForPackage(FITNESS)?.let { try { c.startActivity(it) } catch (_: Exception) { } } }

    /**
     * For the emulator check only: the port of a pretend band on the computer that runs the emulator (10.0.2.2 is that computer
     * from inside, and nothing on a phone). Only adb can set it.
     */
    private val pretend: Int? by lazy { port("debug.facet.band") }
    private val pretend7: Int? by lazy { port("debug.facet.band7") }
    private fun port(name: String): Int? =
        try { Runtime.getRuntime().exec(arrayOf("getprop", name)).inputStream.bufferedReader().use { it.readText() }.trim().toIntOrNull()?.takeIf { Build.HARDWARE == "ranchu" } } catch (_: Exception) { null }

    companion object {
        private val SERIAL = UUID.fromString("00001101-0000-1000-8000-00805f9b34fb")
        const val FITNESS = "com.xiaomi.wearable"
        const val TAKEN = "Mi Fitness is probably connected to it, and the band talks to one app at a time. Open its settings here, tap Force Stop, then try again."
    }
}
