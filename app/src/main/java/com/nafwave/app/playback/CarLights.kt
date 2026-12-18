package com.nafwave.app.playback

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Color
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.MediaItem
import okhttp3.Request
import java.util.UUID

/**
 * Car lights (tahap 3, v1.2.0): mengirim warna dominan sampul lagu ke lampu LED Bluetooth (keluarga ELK-BLEDOM / Magic CarLight)
 * lewat BLE. EKSPERIMENTAL: protokol dicocokkan dengan lampu ELK-BLEDOM; model lain bisa saja tidak merespons.
 */
@SuppressLint("MissingPermission")
object CarLights {
    private const val EXT = "nafwave_ext"
    private val SERVICE = UUID.fromString("0000fff0-0000-1000-8000-00805f9b34fb")
    private val WRITE = UUID.fromString("0000fff3-0000-1000-8000-00805f9b34fb")

    class Found(val name: String, val address: String, val likely: Boolean)

    val found = mutableStateListOf<Found>()
    var status by mutableStateOf("Belum terhubung")
        private set
    var scanning by mutableStateOf(false)
        private set
    var lastColor by mutableStateOf<Int?>(null)
        private set

    private var ctx: Context? = null
    private var gatt: BluetoothGatt? = null
    private var chr: BluetoothGattCharacteristic? = null
    private var callback: ScanCallback? = null
    private val main = Handler(Looper.getMainLooper())

    fun init(c: Context) { if (ctx == null) ctx = c.applicationContext }

    fun enabled() = ctx?.getSharedPreferences(EXT, Context.MODE_PRIVATE)?.getBoolean("car_lights", false) == true
    fun savedAddress() = ctx?.getSharedPreferences(EXT, Context.MODE_PRIVATE)?.getString("car_light_addr", null)
    val connected get() = chr != null

    private fun adapter(): BluetoothAdapter? = (ctx?.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    fun hasPermission(c: Context): Boolean {
        val need = if (Build.VERSION.SDK_INT >= 31) listOf("android.permission.BLUETOOTH_SCAN", "android.permission.BLUETOOTH_CONNECT")
        else listOf("android.permission.ACCESS_FINE_LOCATION")
        return need.all { c.checkSelfPermission(it) == android.content.pm.PackageManager.PERMISSION_GRANTED }
    }

    fun permissions(): Array<String> =
        if (Build.VERSION.SDK_INT >= 31) arrayOf("android.permission.BLUETOOTH_SCAN", "android.permission.BLUETOOTH_CONNECT")
        else arrayOf("android.permission.ACCESS_FINE_LOCATION")

    /** Cari lampu BLE selama 8 detik. Perangkat bernama mirip lampu LED ditandai "kemungkinan". */
    fun scan() {
        val a = adapter() ?: run { status = "Bluetooth tidak tersedia"; return }
        if (!a.isEnabled) { status = "Nyalakan Bluetooth dulu"; return }
        val scanner = a.bluetoothLeScanner ?: run { status = "Pemindai Bluetooth tidak tersedia"; return }
        stopScan()
        found.clear(); scanning = true; status = "Mencari lampu..."
        val cb = object : ScanCallback() {
            override fun onScanResult(type: Int, r: ScanResult) {
                val name = r.device.name ?: return
                if (found.any { it.address == r.device.address }) return
                val n = name.lowercase()
                found += Found(name, r.device.address, listOf("elk", "bledom", "carlight", "melk", "led", "light").any { it in n })
            }
            override fun onScanFailed(errorCode: Int) { scanning = false; status = "Pencarian gagal (kode $errorCode)" }
        }
        callback = cb
        runCatching { scanner.startScan(cb) }.onFailure { scanning = false; status = "Pencarian gagal" }
        main.postDelayed({ stopScan(); if (found.isEmpty()) status = "Tidak ada lampu ditemukan" else status = "Pilih lampu di bawah" }, 8000)
    }

    fun stopScan() {
        callback?.let { cb -> runCatching { adapter()?.bluetoothLeScanner?.stopScan(cb) } }
        callback = null; scanning = false
    }

    fun connect(address: String) {
        val c = ctx ?: return
        val dev = runCatching { adapter()?.getRemoteDevice(address) }.getOrNull() ?: run { status = "Alamat lampu tidak valid"; return }
        stopScan()
        disconnect()
        c.getSharedPreferences(EXT, Context.MODE_PRIVATE).edit().putString("car_light_addr", address).apply()
        status = "Menghubungkan..."
        gatt = dev.connectGatt(c, false, object : BluetoothGattCallback() {
            override fun onConnectionStateChange(g: BluetoothGatt, st: Int, state: Int) {
                if (state == BluetoothProfile.STATE_CONNECTED) g.discoverServices()
                else { chr = null; main.post { status = "Terputus" } }
            }
            override fun onServicesDiscovered(g: BluetoothGatt, st: Int) {
                chr = g.getService(SERVICE)?.getCharacteristic(WRITE)
                main.post { status = if (chr != null) "Terhubung" else "Lampu ini memakai protokol lain (tidak didukung)" }
            }
        })
    }

    fun disconnect() {
        runCatching { gatt?.close() }
        gatt = null; chr = null
        status = "Belum terhubung"
    }

    /** Sambungkan ulang ke lampu terakhir bila fitur menyala dan izin ada. */
    fun autoConnect() {
        val c = ctx ?: return
        val addr = savedAddress() ?: return
        if (enabled() && !connected && gatt == null && hasPermission(c)) connect(addr)
    }

    fun send(color: Int) {
        val g = gatt ?: return
        val ch = chr ?: return
        lastColor = color
        val bytes = byteArrayOf(0x7E, 0x07, 0x05, 0x03, Color.red(color).toByte(), Color.green(color).toByte(), Color.blue(color).toByte(), 0x10, 0xEF.toByte())
        @Suppress("DEPRECATION")
        runCatching {
            if (Build.VERSION.SDK_INT >= 33) g.writeCharacteristic(ch, bytes, BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE)
            else { ch.writeType = BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE; ch.value = bytes; g.writeCharacteristic(ch) }
        }
    }

    /** Dipanggil saat lagu berganti: ambil warna sampul lalu kirim ke lampu (jalan di thread latar). */
    fun onTrack(item: MediaItem) {
        if (!enabled()) return
        if (!connected) { autoConnect(); return }
        val url = item.mediaMetadata.artworkUri?.toString() ?: return
        Thread { dominant(url)?.let(::send) }.start()
    }

    private fun dominant(url: String): Int? = runCatching {
        val bytes = Net.client.newCall(Request.Builder().url(url).build()).execute().use { it.body?.bytes() } ?: return null
        val opt = BitmapFactory.Options().apply { inSampleSize = 8 }
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opt) ?: return null
        val small = android.graphics.Bitmap.createScaledBitmap(bmp, 24, 24, true)
        var r = 0.0; var gg = 0.0; var b = 0.0; var w = 0.0
        val hsv = FloatArray(3)
        for (x in 0 until 24) for (y in 0 until 24) {
            val p = small.getPixel(x, y)
            Color.colorToHSV(p, hsv)
            val weight = (hsv[1] * hsv[2]).toDouble() + 0.02   // warna jenuh dan terang lebih berpengaruh
            r += Color.red(p) * weight; gg += Color.green(p) * weight; b += Color.blue(p) * weight; w += weight
        }
        Color.rgb((r / w).toInt(), (gg / w).toInt(), (b / w).toInt())
    }.getOrNull()
}
