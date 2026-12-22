package com.facet.band

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.content.Context
import android.os.Build
import com.facet.band.link.ZeppBand
import java.io.Closeable
import java.io.IOException
import java.util.UUID
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit

/** The phone's side of the connection to a Smart Band 7: one Bluetooth Low Energy step at a time, each waiting for the one before. */
@SuppressLint("MissingPermission")
class BleRadio(private val app: Context, private val log: (String) -> Unit) : ZeppBand.Radio, Closeable {
    var band: ZeppBand? = null
    private var gatt: BluetoothGatt? = null
    private val chars = HashMap<Int, BluetoothGattCharacteristic>()
    private val step = Semaphore(0)
    @Volatile private var status = 0
    @Volatile private var up = false
    @Volatile private var mtu = 23
    @Volatile private var closed = false
    private val sending = Any()

    private val calls = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, s: Int, state: Int) {
            if (state == BluetoothProfile.STATE_CONNECTED) { up = true; done(s) }
            else if (state == BluetoothProfile.STATE_DISCONNECTED) { up = false; if (!closed) log("radio: disconnected ($s)"); band?.lost("disconnected ($s)"); done(if (s == 0) 1 else s) }
        }
        override fun onServicesDiscovered(g: BluetoothGatt, s: Int) = done(s)
        override fun onMtuChanged(g: BluetoothGatt, m: Int, s: Int) { if (s == 0) mtu = m; done(s) }
        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, s: Int) = done(s)
        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, s: Int) = done(s)
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) = heard(c, value)
        @Deprecated("Android 12") override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) { @Suppress("DEPRECATION") heard(c, c.value ?: return) }
    }
    private fun done(s: Int) { status = s; step.release() }
    private fun heard(c: BluetoothGattCharacteristic, v: ByteArray) { chars.entries.firstOrNull { it.value.uuid == c.uuid }?.let { band?.got(it.key, v.copyOf()) } }

    private fun wait(what: String, seconds: Long, start: () -> Boolean) {
        step.drainPermits()
        if (!start()) throw IOException("$what didn't start")
        if (!step.tryAcquire(seconds, TimeUnit.SECONDS)) throw IOException("$what took too long")
        if (status != 0) throw IOException("$what failed ($status)")
    }

    fun connect(d: BluetoothDevice) {
        wait("connection", 15) { gatt = d.connectGatt(app, false, calls, BluetoothDevice.TRANSPORT_LE); gatt != null }
        val g = gatt!!
        wait("services", 15) { g.discoverServices() }
        for (s in g.services) for (c in s.characteristics) WHERE[c.uuid]?.let { chars[it] = c }
        if (chars.size < WHERE.size) throw IOException("not a Band 7 (${chars.size} of ${WHERE.size})")
        for (w in listOf(ZeppBand.Radio.READ, ZeppBand.Radio.CONTROL)) listen(g, chars.getValue(w))
        log("radio: connected")
    }
    private fun listen(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
        if (!g.setCharacteristicNotification(c, true)) throw IOException("notifications refused")
        val d = c.getDescriptor(NOTIFY) ?: throw IOException("no notifications")
        val on = if (c.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0) BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE else BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
        wait("notifications", 8) {
            if (Build.VERSION.SDK_INT >= 33) g.writeDescriptor(d, on) == BluetoothStatusCodes.SUCCESS
            else { @Suppress("DEPRECATION") d.value = on; @Suppress("DEPRECATION") g.writeDescriptor(d) }
        }
    }
    /** Larger packets, once signed in. The old size still works if the band says no. */
    fun grow() { try { wait("packet size", 6) { gatt?.requestMtu(247) == true } } catch (e: IOException) { if (!up) throw e; log("radio: ${e.message}") }; log("radio: packets of ${room()}") }
    override fun room() = (mtu - 3).coerceIn(20, 512)

    override fun send(where: Int, packet: ByteArray) {
        synchronized(sending) {
            val g = gatt
            val c = chars[where]
            if (g == null || c == null || !up) throw IOException("disconnected")
            val quiet = where != ZeppBand.Radio.CONTROL && c.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE != 0
            val how = if (quiet) BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE else BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            wait("writing", 10) {
                var ok = false
                for (n in 0..400) {                                                   // the system may still be busy with the last one
                    ok = if (Build.VERSION.SDK_INT >= 33) g.writeCharacteristic(c, packet, how) == BluetoothStatusCodes.SUCCESS
                    else { c.writeType = how; @Suppress("DEPRECATION") c.value = packet; @Suppress("DEPRECATION") g.writeCharacteristic(c) }
                    if (ok || !up) break
                    Thread.sleep(8)
                }
                ok
            }
        }
    }
    override fun close() {
        closed = true
        up = false
        try { gatt?.disconnect(); gatt?.close() } catch (_: Exception) { }
        step.release()
    }

    private companion object {
        val NOTIFY: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
        val WHERE = mapOf(ZeppBand.Radio.WRITE to "00000016", ZeppBand.Radio.READ to "00000017", ZeppBand.Radio.CONTROL to "00001531", ZeppBand.Radio.DATA to "00001532").entries.associate { UUID.fromString("${it.value}-0000-3512-2118-0009af100700") to it.key }
    }
}
