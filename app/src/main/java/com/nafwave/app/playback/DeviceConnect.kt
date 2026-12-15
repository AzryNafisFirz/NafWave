package com.nafwave.app.playback

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.mutableStateListOf
import org.json.JSONObject
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.UUID

/** Device Connect: temukan perangkat NafWave di jaringan Wi-Fi yang sama dan sandingkan dengan kode 4 angka. */
object DeviceConnect {
    private const val EXT = "nafwave_ext"
    private const val TYPE = "_nafwave._tcp."
    private val main = Handler(Looper.getMainLooper())

    data class Dev(val id: String, val name: String, val host: String, val port: Int, val serviceName: String)

    /** Perangkat terdekat yang sedang terlihat (hanya untuk tampilan). */
    val nearby = mutableStateListOf<Dev>()
    /** Perangkat tersandingkan: id -> nama. Berubah memicu tampilan lewat [pairedTick]. */
    val pairedTick = mutableStateListOf<Int>()

    @Volatile var code: String? = null          // kode penyandingan aktif di perangkat ini
    private var server: ServerSocket? = null
    private var nsd: NsdManager? = null
    private var reg: NsdManager.RegistrationListener? = null
    private var disc: NsdManager.DiscoveryListener? = null
    private var appCtx: Context? = null
    private val resolveQueue = ArrayDeque<NsdServiceInfo>()
    private var resolving = false
    @Volatile private var running = false

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences(EXT, Context.MODE_PRIVATE)

    fun myId(c: Context): String =
        prefs(c).getString("dev_id", null) ?: UUID.randomUUID().toString().take(12).also { prefs(c).edit().putString("dev_id", it).apply() }

    fun myName(c: Context): String =
        prefs(c).getString("dev_name", null)?.takeIf { it.isNotBlank() } ?: (Build.MODEL ?: "Perangkat")

    fun setMyName(c: Context, n: String) = prefs(c).edit().putString("dev_name", n.trim().take(24)).apply()

    fun paired(c: Context): Map<String, String> {
        val o = runCatching { JSONObject(prefs(c).getString("dev_paired", "{}")) }.getOrDefault(JSONObject())
        return o.keys().asSequence().associateWith { o.optString(it) }
    }

    private fun addPaired(c: Context, id: String, name: String) {
        val o = runCatching { JSONObject(prefs(c).getString("dev_paired", "{}")) }.getOrDefault(JSONObject())
        o.put(id, name)
        prefs(c).edit().putString("dev_paired", o.toString()).apply()
        main.post { pairedTick.add(pairedTick.size) }
    }

    fun unpair(c: Context, id: String) {
        val o = runCatching { JSONObject(prefs(c).getString("dev_paired", "{}")) }.getOrDefault(JSONObject())
        o.remove(id)
        prefs(c).edit().putString("dev_paired", o.toString()).apply()
        main.post { pairedTick.add(pairedTick.size) }
    }

    /** Kode 4 angka baru untuk disandingkan. */
    fun newCode(): String = (1000 + java.util.Random().nextInt(9000)).toString().also { code = it }
    fun clearCode() { code = null }

    // ---------- Nyalakan / matikan ----------
    @Synchronized
    fun start(c: Context) {
        if (running) return
        val app = c.applicationContext
        appCtx = app
        running = true
        val ss = runCatching { ServerSocket(0) }.getOrNull() ?: run { running = false; return }
        server = ss
        Thread { serve(ss, app) }.apply { isDaemon = true; name = "nw-devconnect" }.start()
        val mgr = app.getSystemService(Context.NSD_SERVICE) as? NsdManager ?: return
        nsd = mgr
        val info = NsdServiceInfo().apply {
            serviceName = "NafWave-" + myId(app).take(8)
            serviceType = TYPE
            port = ss.localPort
            setAttribute("id", myId(app))
            setAttribute("name", myName(app))
        }
        reg = object : NsdManager.RegistrationListener {
            override fun onRegistrationFailed(i: NsdServiceInfo, e: Int) {}
            override fun onUnregistrationFailed(i: NsdServiceInfo, e: Int) {}
            override fun onServiceRegistered(i: NsdServiceInfo) {}
            override fun onServiceUnregistered(i: NsdServiceInfo) {}
        }
        runCatching { mgr.registerService(info, NsdManager.PROTOCOL_DNS_SD, reg) }
        disc = object : NsdManager.DiscoveryListener {
            override fun onStartDiscoveryFailed(t: String, e: Int) {}
            override fun onStopDiscoveryFailed(t: String, e: Int) {}
            override fun onDiscoveryStarted(t: String) {}
            override fun onDiscoveryStopped(t: String) {}
            override fun onServiceFound(i: NsdServiceInfo) {
                if (i.serviceName == "NafWave-" + myId(app).take(8)) return
                enqueue(i)
            }
            override fun onServiceLost(i: NsdServiceInfo) { main.post { nearby.removeAll { it.serviceName == i.serviceName } } }
        }
        runCatching { mgr.discoverServices(TYPE, NsdManager.PROTOCOL_DNS_SD, disc) }
    }

    @Synchronized
    fun stop() {
        if (!running) return
        running = false
        val mgr = nsd
        runCatching { reg?.let { mgr?.unregisterService(it) } }
        runCatching { disc?.let { mgr?.stopServiceDiscovery(it) } }
        runCatching { server?.close() }
        reg = null; disc = null; server = null; nsd = null
        synchronized(resolveQueue) { resolveQueue.clear(); resolving = false }
        main.post { nearby.clear() }
    }

    // NSD hanya mengizinkan satu resolusi sekaligus, jadi antre.
    private fun enqueue(i: NsdServiceInfo) {
        synchronized(resolveQueue) { resolveQueue.addLast(i) }
        next()
    }

    @Suppress("DEPRECATION")
    private fun next() {
        val mgr = nsd ?: return
        val i = synchronized(resolveQueue) {
            if (resolving) return
            resolveQueue.removeFirstOrNull()?.also { resolving = true }
        } ?: return
        runCatching {
            mgr.resolveService(i, object : NsdManager.ResolveListener {
                override fun onResolveFailed(s: NsdServiceInfo, e: Int) { done() }
                override fun onServiceResolved(s: NsdServiceInfo) {
                    val id = s.attributes["id"]?.let { String(it) }.orEmpty()
                    val name = s.attributes["name"]?.let { String(it) }.orEmpty().ifBlank { s.serviceName }
                    val host = s.host?.hostAddress
                    if (id.isNotBlank() && host != null && id != appCtx?.let { myId(it) }) {
                        val d = Dev(id, name, host, s.port, s.serviceName)
                        main.post { nearby.removeAll { it.id == id }; nearby.add(d) }
                    }
                    done()
                }
            })
        }.onFailure { done() }
    }

    private fun done() { synchronized(resolveQueue) { resolving = false }; next() }

    // ---------- Server HTTP mini (hanya di jaringan lokal) ----------
    private fun serve(ss: ServerSocket, c: Context) {
        while (running && !ss.isClosed) {
            val s = runCatching { ss.accept() }.getOrNull() ?: break
            Thread { runCatching { handle(s, c) }; runCatching { s.close() } }.start()
        }
    }

    private fun handle(s: Socket, c: Context) {
        s.soTimeout = 4000
        val rd = s.getInputStream().bufferedReader()
        val line = rd.readLine() ?: return
        while (true) { val h = rd.readLine() ?: break; if (h.isEmpty()) break }
        val target = line.split(" ").getOrNull(1) ?: return
        val path = target.substringBefore('?')
        val q = target.substringAfter('?', "").split('&').filter { it.contains('=') }
            .associate { it.substringBefore('=') to URLDecoder.decode(it.substringAfter('='), "UTF-8") }
        val (status, body) = when (path) {
            "/info" -> 200 to JSONObject().put("id", myId(c)).put("name", myName(c)).put("app", "NafWave")
            "/pair" -> {
                val want = code
                if (want != null && q["code"] == want && !q["id"].isNullOrBlank()) {
                    addPaired(c, q["id"]!!, q["name"].orEmpty().ifBlank { "Perangkat" })
                    code = null
                    200 to JSONObject().put("ok", true).put("id", myId(c)).put("name", myName(c))
                } else 403 to JSONObject().put("ok", false)
            }
            else -> 404 to JSONObject().put("ok", false)
        }
        val b = body.toString().toByteArray()
        s.getOutputStream().apply {
            write("HTTP/1.1 $status OK\r\nContent-Type: application/json\r\nContent-Length: ${b.size}\r\nConnection: close\r\n\r\n".toByteArray())
            write(b); flush()
        }
    }

    // ---------- Klien: sandingkan dengan perangkat lain ----------
    /** Kirim kode ke perangkat tujuan. Hasil (true bila berhasil) dikirim di thread utama. */
    fun pair(c: Context, d: Dev, enteredCode: String, result: (Boolean) -> Unit) {
        val app = c.applicationContext
        Thread {
            val ok = runCatching {
                Socket().use { s ->
                    s.connect(InetSocketAddress(d.host, d.port), 4000)
                    s.soTimeout = 4000
                    val enc = { t: String -> URLEncoder.encode(t, "UTF-8") }
                    val req = "GET /pair?code=${enc(enteredCode)}&id=${enc(myId(app))}&name=${enc(myName(app))} HTTP/1.1\r\nHost: ${d.host}\r\nConnection: close\r\n\r\n"
                    s.getOutputStream().apply { write(req.toByteArray()); flush() }
                    val text = s.getInputStream().bufferedReader().readText()
                    val body = text.substringAfter("\r\n\r\n", "")
                    val o = JSONObject(body)
                    if (text.startsWith("HTTP/1.1 200") && o.optBoolean("ok")) {
                        addPaired(app, o.optString("id", d.id), o.optString("name", d.name)); true
                    } else false
                }
            }.getOrDefault(false)
            main.post { result(ok) }
        }.start()
    }
}
