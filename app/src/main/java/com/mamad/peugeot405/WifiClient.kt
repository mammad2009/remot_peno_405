package com.mamad.peugeot405

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiNetworkSpecifier
import android.os.Build
import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket

/**
 * ارتباط با ماکت از طریق وای‌فای: ماکت یک شبکه‌ی وای‌فای (SSID پیش‌فرض Peugeot405) می‌سازد،
 * گوشی به آن وصل می‌شود و این کلاس یک سوکت TCP به 192.168.4.1:8080 باز می‌کند.
 * اگر در کد ماکت WIFI_PORT را عوض کردی، PORT را اینجا هم عوض کن.
 *
 * v5.9 : «قفل روی وای‌فای ماکت» (اندروید ۱۰ به بالا). برنامه خودش با WifiNetworkSpecifier به شبکه‌ی ماکت وصل میشود
 * و تا وقتی برنامه اتصال را نگه داشته ، اندروید گوشی را به وای‌فای‌های دیگه (خانه ، مدرسه ...) نمی‌پراند
 * و شبکه‌ی ماکت را به‌خاطر «اینترنت ندارد» ول نمی‌کند. اینترنت موبایل هم برای بقیه‌ی برنامه‌ها (مثل تشخیص گفتار) سر جاش میماند.
 * اگر کاربر درخواست سیستم را رد کند یا اندروید قدیمی باشد ، همان روش قبلی (وای‌فایی که گوشی الان بهش وصله) استفاده میشود.
 */
class WifiClient(context: Context) {
    companion object {
        const val NAME = "Peugeot405"
        const val PASS = "12345678"            // اگه WIFI_PASS ماکت رو عوض کردی اینجا هم عوض کن
        const val HOST = "192.168.4.1"
        const val PORT = 8080
        const val READ_TIMEOUT_MS = 15000      // ماکت وسط انیمیشن‌ها هر ۱٫۵ ثانیه PONG میفرسته ؛ ۱۵ ثانیه سکوت = اتصال مرده
    }

    private val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val prefs = context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)
    @Volatile private var socket: Socket? = null

    // ---- قفل روی وای‌فای ماکت ----
    @Volatile private var carNet: Network? = null
    @Volatile private var unavailable = false
    private var callback: ConnectivityManager.NetworkCallback? = null
    /** وقتی شبکه‌ی ماکت از دست رفت (دور شدن ، خاموش شدن ماکت ...) صدا زده میشود */
    @Volatile var onNetworkLost: (() -> Unit)? = null

    var lockWifi: Boolean
        get() = prefs.getBoolean("lockWifi", true)
        set(v) { prefs.edit().putBoolean("lockWifi", v).apply() }

    val canLock: Boolean get() = Build.VERSION.SDK_INT >= 29

    // شبکه‌ی وای‌فایی که گوشی الان بهش وصله (حتی اگر اینترنت نداشته باشد)
    @Suppress("DEPRECATION")
    private fun anyWifi(): Network? =
        cm.allNetworks.firstOrNull { n ->
            cm.getNetworkCapabilities(n)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        }

    val hasWifi: Boolean get() = carNet != null || anyWifi() != null

    private fun ensureRequest() {
        if (Build.VERSION.SDK_INT < 29 || callback != null) return
        unavailable = false
        val spec = WifiNetworkSpecifier.Builder().setSsid(NAME).setWpa2Passphrase(PASS).build()
        val req = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .setNetworkSpecifier(spec)
            .build()
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { carNet = network; unavailable = false }
            override fun onUnavailable() { unavailable = true }
            override fun onLost(network: Network) {
                if (carNet == network) {
                    carNet = null
                    onNetworkLost?.invoke()
                }
            }
        }
        callback = cb
        try {
            cm.requestNetwork(req, cb, 30000)
        } catch (e: Throwable) {
            callback = null
            unavailable = true
        }
    }

    /** درخواست سیستم برای شبکه‌ی ماکت را رها میکند ← گوشی دوباره آزاد است و به وای‌فای معمولی‌اش برمیگردد */
    fun releaseNetwork() {
        callback?.let { runCatching { cm.unregisterNetworkCallback(it) } }
        callback = null
        carNet = null
        unavailable = false
    }

    private suspend fun awaitCarNetwork(timeoutMs: Long): Network? {
        ensureRequest()
        val t0 = SystemClock.elapsedRealtime()
        while (SystemClock.elapsedRealtime() - t0 < timeoutMs) {
            carNet?.let { return it }
            if (unavailable) return null
            delay(150)
        }
        return null
    }

    suspend fun connect(): Result<Unit> = withContext(Dispatchers.IO) {
        closeSocket()
        runCatching {
            var net: Network? = null
            if (canLock && lockWifi) net = carNet ?: awaitCarNetwork(32000)
            if (net == null) {
                if (canLock && lockWifi) releaseNetwork()          // کاربر رد کرد یا شبکه پیدا نشد ← روش قبلی
                net = anyWifi()
            }
            net ?: throw IllegalStateException("NO_WIFI")
            val s = net.socketFactory.createSocket()      // سوکت حتما از مسیر وای‌فای (نه اینترنت موبایل)
            try {
                s.connect(InetSocketAddress(HOST, PORT), 4000)
            } catch (e: Throwable) {
                runCatching { s.close() }
                throw e
            }
            s.tcpNoDelay = true
            s.keepAlive = true
            s.soTimeout = READ_TIMEOUT_MS                  // اگر این‌قدر هیچ‌چیز نیامد (حتی PONG) اتصال مرده حساب می‌شود
            socket = s
        }
    }

    suspend fun send(text: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val out = socket!!.getOutputStream()
            out.write(text.toByteArray())
            out.flush()
        }
    }

    // خطوطی که ماکت می‌فرستد (مثلا "BAT:87" یا "I1:..."). وقتی اتصال بسته یا قطع شود جریان تمام می‌شود
    fun lines(): Flow<String> = flow {
        val input = socket?.getInputStream()
        if (input != null) {
            val sb = java.io.ByteArrayOutputStream()      // بایت‌ها رو جمع میکنیم و آخر خط UTF-8 میخونیم (جمله‌های فارسی S:)
            val buf = ByteArray(128)
            while (true) {
                val n = try { input.read(buf) } catch (e: Exception) { -1 }
                if (n < 0) break
                for (i in 0 until n) {
                    val b = buf[i].toInt()
                    if (b == 10) {
                        emit(String(sb.toByteArray(), Charsets.UTF_8).trim())
                        sb.reset()
                    } else if (b != 13 && sb.size() < 220) {
                        sb.write(b)
                    }
                }
            }
        }
    }.flowOn(Dispatchers.IO)

    private fun closeSocket() {
        runCatching { socket?.close() }
        socket = null
    }

    /** فقط سوکت را میبندد (برای تلاش دوباره) ؛ قفل روی وای‌فای سر جاش میماند */
    fun disconnect() = closeSocket()

    /** قطع کامل: سوکت + رها کردن قفل وای‌فای */
    fun disconnectAll() {
        closeSocket()
        releaseNetwork()
    }
}
