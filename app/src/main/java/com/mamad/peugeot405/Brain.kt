package com.mamad.peugeot405

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.abs
import kotlin.math.sqrt
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

// ======================================================================
//  «مغز ماکت» (v33) : وضعیت رابطه / نیازها / امتیاز که ماکت با خط ST: میفرسته ،
//  ذخیره‌ی امتیازها روی گوشی (برای #SCORE موقع اتصال) ، لرزش (V:) و فرمان صوتی (#CMD:)
//  هماهنگ با car_emo_eyes_v33 (emo_brain.h)
//  ST:aff,xp,ach,lights,games,dances,chats,chalDay,chalDone,stage,energy,boredom,need,part,kind,prog,target
// ======================================================================
class BrainState(private val ctx: Context) {
    private val p = ctx.getSharedPreferences("brain", Context.MODE_PRIVATE)

    var st by mutableStateOf<List<Int>>(emptyList()); private set
    var note by mutableStateOf(""); private set
    var vibrate by mutableStateOf(p.getBoolean("vib", true)); private set

    // ۹ عدد اول ST = همون چیزی که #SCORE برمیگردونه
    fun savedScore(): String? = p.getString("score", null)

    fun onStatus(line: String) {
        val a = line.removePrefix("ST:").split(',').mapNotNull { it.trim().toIntOrNull() }
        if (a.size < 9) return
        st = a
        p.edit().putString("score", a.take(9).joinToString(",")).apply()
    }

    // عادت اومدن (v34): ماکت HB:آخرین_روز,c0..c23 میفرسته ؛ اینجا نگه میداریم و موقع اتصال با #HAB: برمیگردونیم
    fun habLine(): String = p.getString("hab", null) ?: ("0," + List(24) { 0 }.joinToString(","))

    fun onHab(line: String) {
        val a = line.removePrefix("HB:").split(',').mapNotNull { it.trim().toIntOrNull() }
        if (a.size >= 25) p.edit().putString("hab", a.take(25).joinToString(",")).apply()
    }

    fun showNote(s: String) { note = s }

    // ---- تشخیص ریست‌های ماکت (v5.9) ----
    // خط DG: دلیل_ریست,کد_استثنا,epc1,heap_آزاد,بزرگ‌ترین_بلوک,پراکندگی,ثانیه_از_روشن_شدن,کمترین_heap
    // اگه ثانیه‌ی روشن‌بودن ماکت کمتر از چیزی باشه که از آخرین دیدارمون انتظار داشتیم یعنی وسطش ریست شده.
    var diag by mutableStateOf(p.getString("diagText", "") ?: ""); private set
    var rebootedNow = false; private set                      // v5.9: ماکت از آخرین دیدار ریست/خاموش و روشن شده؟

    // لاگ ۱۰ ریست آخر (تاریخ ، دلیل ، چند دقیقه روشن بود)
    val diagLog = androidx.compose.runtime.mutableStateListOf<String>().apply {
        (p.getString("dgLog", "") ?: "").split('\n').filter { it.isNotBlank() }.forEach { add(it) }
    }

    fun clearDiagLog() {
        diagLog.clear()
        p.edit().putString("dgLog", "").putInt("dgCrash", 0).putInt("dgPower", 0).apply()
    }

    fun onDiag(line: String, en: Boolean) {
        val a = line.removePrefix("DG:").split(',').map { it.trim() }
        if (a.size < 8) return
        val reason = a[0].toIntOrNull() ?: return
        val upS = a[6].toLongOrNull() ?: return
        val heapKb = (a[3].toLongOrNull() ?: 0L) / 1024
        val blockKb = (a[4].toLongOrNull() ?: 0L) / 1024
        val minKb = (a[7].toLongOrNull() ?: 0L) / 1024
        val now = System.currentTimeMillis()
        val lastAt = p.getLong("dgAt", 0L)
        val lastUp = p.getLong("dgUp", -1L)
        val rebooted = lastAt > 0L && lastUp >= 0L && upS + 15L < lastUp + (now - lastAt) / 1000L
        rebootedNow = rebooted
        var crashes = p.getInt("dgCrash", 0)
        var power = p.getInt("dgPower", 0)
        if (rebooted) {
            if (reason in 1..3) crashes++ else if (reason == 0) power++
        }
        p.edit().putLong("dgAt", now).putLong("dgUp", upS).putInt("dgCrash", crashes).putInt("dgPower", power).apply()
        val rs = if (en) listOf("Power-on / power dip", "Hardware watchdog", "Code crash (exception)", "Soft watchdog (code blocked)", "Soft restart", "Wake from sleep", "RST button")
        else listOf("روشن شدن / افت برق", "واچ‌داگ سخت‌افزاری", "کرش کد (استثنا)", "واچ‌داگ نرم (کد بلاک شده)", "ری‌استارت نرم", "بیدار شدن از خواب", "دکمه‌ی RST")
        val rt = rs.getOrNull(reason) ?: reason.toString()
        diag = if (en)
            "🛠 Car resets seen: $crashes software crashes · $power power losses · last boot: $rt · free RAM ${heapKb}KB (block ${blockKb}KB, lowest ${minKb}KB) · up ${upS / 60} min"
        else
            "🛠 ریست‌های دیده‌شده: $crashes کرش نرم‌افزاری · $power قطعی برق/افت ولتاژ · آخرین بوت: $rt · رم آزاد ${heapKb}KB (بلوک ${blockKb}KB ، کمترین ${minKb}KB) · روشن از ${upS / 60} دقیقه پیش"
        p.edit().putString("diagText", diag).apply()
        if (rebooted) {
            val stamp = java.text.SimpleDateFormat("MM/dd HH:mm", java.util.Locale.US).format(java.util.Date())
            diagLog.add(0, "$stamp · $rt")
            while (diagLog.size > 10) diagLog.removeAt(diagLog.size - 1)
            p.edit().putString("dgLog", diagLog.joinToString("\n")).apply()
        }
        if (rebooted) showNote(if (en) "⚠ The car restarted by itself since I last saw it ($rt)" else "⚠ ماکت از آخرین باری که دیدمش خودش ریست شده ($rt)")
    }

    fun changeVibrate(v: Boolean) {
        vibrate = v
        p.edit().putBoolean("vib", v).apply()
    }

    @Suppress("DEPRECATION")
    private fun vibrator(): Vibrator? =
        if (Build.VERSION.SDK_INT >= 31)
            (ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        else ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator

    fun buzz(ms: Int) {
        if (!vibrate) return
        try {
            vibrator()?.vibrate(VibrationEffect.createOneShot(ms.toLong().coerceIn(20L, 800L), VibrationEffect.DEFAULT_AMPLITUDE))
        } catch (_: Throwable) {
        }
    }

    companion object {
        val ACH_FA = listOf("صد بار چراغ", "رفیق جونی", "شب‌زنده‌دار", "بازیکن حرفه‌ای", "رقصنده", "سحرخیز")
        val ACH_EN = listOf("100 light taps", "Best friend", "Night owl", "Pro gamer", "Dancer", "Early bird")
        val CHAL_FA = listOf("۱۰ بار چراغ بزن", "۳ بار با من حرف بزن", "۲ بازی بکن", "یه رقص میباخ ببین")
        val CHAL_EN = listOf("Tap the lights 10 times", "Talk to me 3 times", "Play 2 games", "Watch one Maybach dance")
        val STAGE_FA = listOf("غریبه", "آشنا", "دوست", "صمیمی")
        val STAGE_EN = listOf("Stranger", "Acquaintance", "Friend", "Best friend")
    }
}

// فرمان صوتی با SpeechRecognizer اندروید (فارسی ؛ معمولا به اینترنت گوشی یا بسته‌ی فارسی آفلاین نیاز داره)
// v5.9 : بازنویسی کامل ←
//  • یه recognizer ثابت که فقط وقتی لازمه از نو ساخته میشه (قبلا هر خطا = قطع و وصل شدن میکروفون)
//  • خطاها دسته‌بندی شدن: «کسی حرف نزد» عادیه و فوری دوباره گوش میده ؛ خطای شبکه با فاصله‌ی زیاد شونده تلاش میکنه و بعد از ۱۰ بار پیام میده
//  • بوق شروع/پایان گوش دادن موقع روشن بودن بی‌صدا میشه (و حتما برگردونده میشه)
//  • وقتی ماکت حرف میزنه ، یا رقص با میکروفون روشنه ، یا برنامه پشت صحنه‌ست گوش نمیده
//  • روی نتیجه‌ی نیمه‌کاره (partial) هم فرمان رو میگیره ← پاسخ سریع‌تر ؛ همه‌ی ۵ حدس recognizer بررسی میشه
//  • اگه گوشی recognizer آفلاین داشته باشه (اندروید ۱۳+) اول اون استفاده میشه
class VoiceCmd(
    private val ctx: Context,
    private val micBusy: () -> Boolean = { false },
    private val onHeard: (String) -> Unit = {},
    private val onCmd: (String, String) -> Unit
) {
    var on by mutableStateOf(false); private set          // کاربر روشنش کرده
    var listening by mutableStateOf(false); private set   // الان واقعا میکروفون بازه
    var err by mutableStateOf(""); private set            // NA / PERM / NET / LANG / FAIL

    private var sr: SpeechRecognizer? = null
    private val h = Handler(Looper.getMainLooper())
    private val audio = ctx.getSystemService(Context.AUDIO_SERVICE) as? android.media.AudioManager
    private val pref = ctx.getSharedPreferences("brain", Context.MODE_PRIVATE)
    private var fg = true
    private var pausedUntil = 0L
    private var fails = 0
    private var useOnDevice = Build.VERSION.SDK_INT >= 33
    private var once = false                                  // «یک فرمان»: بعد از یه جمله خودش خاموش میشه (میکروفون دائم قطع و وصل نمیشه)
    private var lastCmd = ""
    private var lastCmdAt = 0L

    init {
        // اگه دفعه‌ی قبل برنامه وسط گوش دادن بسته شده بود و بوق‌ها بی‌صدا مونده بودن ، برگردون
        if (pref.getBoolean("beepMuted", false)) muteBeeps(false)
    }

    // ---------- تشخیص فرمان ----------
    private fun norm(t: String): String = t.replace('ي', 'ی').replace('ك', 'ک').replace("ۀ", "ه").trim()

    private fun toCmd(raw: String): String? {
        val t = norm(raw)
        val words = t.split(' ', '\u200c').filter { it.isNotEmpty() }
        val c = words.joinToString("")                       // بدون فاصله و نیم‌فاصله: «باز کن» = «بازکن»
        return when {
            "دوستتدارم" in c || "دوستدارم" in c || "عاشقتم" in c -> "LOVE"
            "بازکن" in c || "بازشو" in c || "بازش" in c -> "UNLOCK"      // قبل از «قفل» تا «قفل رو باز کن» اشتباه نشه
            "قفل" in c -> "LOCK"
            "سلام" in c -> "HELLO"
            "بخواب" in c || "شببخیر" in c -> "SLEEP"
            "بیدار" in c -> "WAKE"
            "برقص" in c || "میباخ" in c || "مایباخ" in c -> "DANCE"
            "بس" in words || "بایست" in c || "وایسا" in c || "توقف" in c -> "STOP"
            "مرسی" in c || "ممنون" in c || "تشکر" in c -> "THANKS"
            else -> null
        }
    }

    private fun fire(cmd: String, said: String) {
        val now = SystemClock.uptimeMillis()
        if (cmd == lastCmd && now - lastCmdAt < 2500L) return        // یه جمله دو بار (partial + final) حساب نشه
        lastCmd = cmd; lastCmdAt = now
        fails = 0
        err = ""
        onCmd(cmd, said)
        if (once) h.post { stop() }
    }

    private fun matchAll(list: List<String>?): Boolean {
        if (list.isNullOrEmpty()) return false
        for (t in list) {
            val c = toCmd(t) ?: continue
            fire(c, t)
            return true
        }
        return false
    }

    // ---------- کنترل ----------
    fun start(single: Boolean = false) {
        if (on) return
        if (!SpeechRecognizer.isRecognitionAvailable(ctx)) { err = "NA"; return }
        err = ""
        fails = 0
        once = single
        on = true
        muteBeeps(true)
        listen()
    }

    fun stop() {
        on = false
        once = false
        listening = false
        h.removeCallbacksAndMessages(null)
        destroyRecognizer()
        muteBeeps(false)
    }

    fun setForeground(f: Boolean) {
        fg = f
        if (!on) return
        if (!f) {
            h.removeCallbacksAndMessages(null)
            listening = false
            destroyRecognizer()
            muteBeeps(false)                      // وقتی برنامه جلوی چشم نیست بوق‌های گوشی به حال عادی
        } else {
            fails = 0
            muteBeeps(true)
            again(400)
        }
    }

    /** ماکت داره حرف میزنه (یا یه صدای دیگه هست) ؛ تا چند ثانیه گوش نده */
    fun pauseFor(ms: Long) {
        if (!on) return
        pausedUntil = maxOf(pausedUntil, SystemClock.uptimeMillis() + ms)
        if (listening) {
            runCatching { sr?.cancel() }
            listening = false
            again(ms + 150L)
        }
    }

    private fun muteBeeps(m: Boolean) {
        pref.edit().putBoolean("beepMuted", m).apply()
        val a = audio ?: return
        val dir = if (m) android.media.AudioManager.ADJUST_MUTE else android.media.AudioManager.ADJUST_UNMUTE
        for (st in intArrayOf(android.media.AudioManager.STREAM_NOTIFICATION, android.media.AudioManager.STREAM_SYSTEM))
            runCatching { a.adjustStreamVolume(st, dir, 0) }
    }

    private fun destroyRecognizer() {
        runCatching { sr?.cancel() }
        runCatching { sr?.destroy() }
        sr = null
    }

    private fun again(ms: Long) {
        if (!on || !fg) return
        h.removeCallbacksAndMessages(null)
        h.postDelayed({ listen() }, ms.coerceAtLeast(60L))
    }

    private fun backoff(): Long = minOf(700L shl minOf(fails, 4), 9000L)

    private fun makeRecognizer(): SpeechRecognizer {
        val r = if (useOnDevice && Build.VERSION.SDK_INT >= 33 && SpeechRecognizer.isOnDeviceRecognitionAvailable(ctx))
            SpeechRecognizer.createOnDeviceSpeechRecognizer(ctx)
        else SpeechRecognizer.createSpeechRecognizer(ctx)
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { listening = true }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { listening = false }
            override fun onEvent(eventType: Int, params: Bundle?) {}
            override fun onPartialResults(partialResults: Bundle?) {
                val l = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                if (matchAll(l)) {                           // فرمان همین‌جا فهمیده شد: جلسه رو ببند و سریع دوباره گوش بده
                    listening = false
                    runCatching { sr?.cancel() }
                    if (on) again(500)
                }
            }
            override fun onResults(results: Bundle?) {
                listening = false
                val l = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                if (!matchAll(l)) l?.firstOrNull()?.takeIf { it.isNotBlank() }?.let { onHeard(it) }   // شنیدم ولی فرمان نبود (کاربر ببینه کار میکنه)
                fails = 0
                if (once) { stop(); return }
                again(200)
            }
            override fun onError(error: Int) {
                listening = false
                when (error) {
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> { err = "PERM"; stop() }
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> { fails = 0; if (once) stop() else again(150) }   // کسی حرف نزد = عادی
                    12, 13 -> {                                                                                     // زبان فارسی روی این recognizer نیست
                        if (useOnDevice) { useOnDevice = false; destroyRecognizer(); again(300) }
                        else { err = "LANG"; stop() }
                    }
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER -> {
                        err = "NET"
                        if (useOnDevice && Build.VERSION.SDK_INT >= 33) { useOnDevice = false; destroyRecognizer() }
                        if (++fails >= 10) { stop() } else again(backoff())
                    }
                    else -> {                                                                                        // BUSY / CLIENT / AUDIO / DISCONNECTED ...
                        destroyRecognizer()
                        if (++fails >= 10) { err = "FAIL"; stop() } else again(backoff())
                    }
                }
            }
        })
        return r
    }

    private fun listen() {
        if (!on || !fg) return
        val now = SystemClock.uptimeMillis()
        if (now < pausedUntil) { again(pausedUntil - now + 100L); return }
        if (micBusy()) { again(1500); return }                   // میکروفون دست رقص/ضرب موسیقیه
        val r = sr ?: makeRecognizer().also { sr = it }
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fa-IR")
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "fa-IR")
            .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, ctx.packageName)
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        if (!runCatching { r.startListening(i) }.isSuccess) { destroyRecognizer(); fails++; again(backoff()) }
    }
}

// تکون دادن گوشی: سه تکون تند پشت‌سرهم ← #SHAKE (ماکت گیج میشه ، بار چهارم عصبانی)
class ShakeDetector(ctx: Context, private val onShake: () -> Unit) : SensorEventListener {
    private val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    var on by mutableStateOf(false); private set
    private val hits = ArrayList<Long>()
    private var last = 0L

    fun start(): Boolean {
        if (on) return true
        val s = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return false
        on = sm.registerListener(this, s, SensorManager.SENSOR_DELAY_GAME)
        return on
    }

    fun stop() {
        runCatching { sm.unregisterListener(this) }
        on = false
        hits.clear()
    }

    override fun onSensorChanged(e: SensorEvent) {
        val g = sqrt(e.values[0] * e.values[0] + e.values[1] * e.values[1] + e.values[2] * e.values[2])
        if (abs(g - 9.8f) < 14f) return
        val now = SystemClock.uptimeMillis()
        if (hits.isNotEmpty() && now - hits.last() < 120L) return
        hits.add(now)
        hits.removeAll { now - it > 1200L }
        if (hits.size >= 3 && now - last > 2500L) {
            last = now
            hits.clear()
            onShake()
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}
