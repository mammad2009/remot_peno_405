package com.mamad.peugeot405

import android.annotation.SuppressLint
import android.app.Application
import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@SuppressLint("MissingPermission")
class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val store = CommandStore(app)
    private val bt = WifiClient(app)
    private val settings = app.getSharedPreferences("settings", Context.MODE_PRIVATE)

    // حالت بازی (i-Cockpit): کج کردن گوشی ، پد لمسی ، رقص با موسیقی ، حافظه‌ی ضبط حرکت ، صدای ماکت
    val game = GameController(app, viewModelScope) { t -> sendQuiet(t) }

    // وضعیت زنده‌ی بازی‌های روی نمایشگر ماکت (تب «بازی»)
    val live = GameLive(app)

    // مغز ماکت v33: وضعیت رابطه/نیازها/امتیاز ، لرزش و فرمان صوتی
    val brain = BrainState(app)
    val shake = ShakeDetector(app) { sendQuiet("#SHAKE\n") }
    val voiceCmd = VoiceCmd(
        app,
        micBusy = { game.beat.active },                 // رقص با ضرب میکروفون رو گرفته ؛ فرمان صوتی صبر میکنه
        onHeard = { said -> brain.showNote("🎙 $said") },
        onCmd = { w, said ->
            brain.showNote("🎙 $said ← $w")
            sendQuiet("#CMD:$w\n")
        }
    )

    // شبیه‌ساز کد آردوینو؛ نوار ارتفاع و کج شدن آرم از روی آن می‌آید
    val sim = SketchSim()

    var commands by mutableStateOf(store.load()); private set
    var connected by mutableStateOf(false); private set
    var connecting by mutableStateOf(false); private set
    // وضعیت قفل ماکت از روی آخرین دکمه‌ی ریموت (null = هنوز چیزی نفرستاده‌ایم)
    var locked by mutableStateOf<Boolean?>(null); private set
    var statusType by mutableStateOf(St.IDLE); private set
    var statusArg by mutableStateOf(""); private set
    // گوشی الان به یک شبکه‌ی وای‌فای وصل است؟ (باید به وای‌فای ماکت وصل باشد)
    var wifiReady by mutableStateOf(false); private set

    // زبان برنامه: "fa" یا "en"
    var lang by mutableStateOf(settings.getString("lang", "fa") ?: "fa"); private set
    val strings: Strings get() = if (lang == "en") EnStrings else FaStrings

    // درصد باتری ماکت (فقط وقتی ESP عدد بفرستد؛ در کد ماکت ENABLE_BATTERY = 1 باشد)
    var battery by mutableStateOf<Int?>(null); private set

    // تب فعلی منو: 0 کنترل ، 1 چراغ‌ها ، 2 منو (حالت کارخانه) ، 3 فرمان‌ها
    var tab by mutableStateOf(0); private set
    // true = فرمان «ورود به حالت کارخانه» برای ماکت فرستاده شده و هنوز خارج نشده‌ایم
    var factoryActive by mutableStateOf(false); private set
    var showroomOn by mutableStateOf(false); private set

    // 0 دستی (سرووها دست توست) ، 1 بازی (گوشی سرووها رو میچرخونه) ؛ مثل md در کد ماکت v27
    var ctrlMode by mutableStateOf(0); private set
    private var modeSetAt = 0L

    // وضعیت ماکت که با #GET می‌خوانیم (کلیدها: rf rb xf xb mf mb pf pb lk fa sh mo od lt tm fx bo bp bv bl lo cr ca bs bc v)
    var info by mutableStateOf<Map<String, Int>>(emptyMap()); private set

    // چراغ‌ها (هم با فشردن دکمه‌ها عوض می‌شوند هم از #GET هماهنگ می‌شوند)
    var lightSmall by mutableStateOf(false); private set
    var lightHigh by mutableStateOf(false); private set
    var lightRear by mutableStateOf(false); private set
    var turnMode by mutableStateOf(0); private set     // 0 خاموش 1 راست 2 چپ 3 فلاشر 4 نوبتی 5 افکت
    var lightFx by mutableStateOf(0); private set

    // v5.9: اگه خودت قطع نکردی و اتصال پرید ، برنامه خودش چند بار دوباره وصل میشه
    var pingMs by mutableStateOf(-1); private set            // تاخیر رفت‌وبرگشت تا ماکت (میلی‌ثانیه) ؛ -1 = نامعلوم
    private var pingSentAt = 0L
    private var lastShades = -10 * 60 * 1000L
    // ---- واکنش به خاموشی ماکت (v5.9) ----
    private var seenBeforeConnect = 0L
    private var pendingAway: Long? = null
    private var awayJob: Job? = null

    // ---- ابزارها (v5.9): ماکرو ، پریست سروو ، یادآور شارژ ----
    val tools = ToolsStore(app)
    var macroRunning by mutableStateOf(""); private set
    private var macroJob: Job? = null

    fun runMacro(m: Macro) {
        if (!connected) { setStatus(St.NEED_CONNECT); return }
        macroJob?.cancel()
        macroRunning = m.id
        macroJob = viewModelScope.launch {
            try {
                for (st in m.steps) { sendQuiet(st.send); delay(st.waitMs) }
            } finally { macroRunning = "" }
        }
    }

    fun stopMacro() {
        macroJob?.cancel()
        sendQuiet("#SLOW:S\n")
        sendQuiet("0")
    }

    // ---- حالت شستشو (v5.9) ----
    var washOn by mutableStateOf(false); private set
    var washMood by mutableStateOf(-1); private set          // -1 = قاطی ، وگرنه شماره‌ی WASH_MOODS
    var washLine by mutableStateOf(""); private set
    private var washJob: Job? = null
    private val washRecent = ArrayDeque<String>()

    private fun washSay(l: WashLine) {
        washLine = l.t
        sendQuiet("#WS:${l.pose},${l.t}\n")
    }

    private fun washPick(list: List<WashLine>): WashLine {               // پنج جمله‌ی آخر تکرار نمیشن
        val pool = list.filter { it.t !in washRecent }.ifEmpty { list }
        val l = pool.random()
        washRecent.addLast(l.t)
        while (washRecent.size > 5) washRecent.removeFirst()
        return l
    }

    private fun washBank(): List<WashLine> =
        if (washMood in WASH_MOODS.indices) WASH_MOODS[washMood].lines else WASH_MOODS.flatMap { it.lines }

    private suspend fun washAutoLoop() {
        while (washOn && connected) {
            delay(kotlin.random.Random.nextLong(8000L, 12000L))
            if (washOn && connected) washSay(washPick(washBank()))
        }
    }

    private fun washLaunch(block: suspend () -> Unit) {
        washJob?.cancel()
        washJob = viewModelScope.launch {
            block()
            washAutoLoop()
        }
    }

    fun washStart(): Boolean {
        if (!connected) { setStatus(St.NEED_CONNECT); return false }
        washOn = true
        washLine = ""
        sendQuiet("#WASH:1\n")
        washLaunch { delay(700); washSay(washPick(WASH_ENTER)) }
        return true
    }

    fun washStop() {
        if (!washOn) return
        washOn = false
        washJob?.cancel()
        sendQuiet("#SLOW:S\n")
        sendQuiet("0")
        sendQuiet("#WASH:0\n")
    }

    fun washSetMood(i: Int) {
        washMood = i
        washLaunch { washSay(washPick(washBank())) }
    }

    fun washSlow(dir: Char, ms: Int) {
        sendQuiet("#SLOW:$dir,$ms\n")
        washLaunch { washSay(washPick(if (dir == 'U') WASH_UP else WASH_DOWN)) }
    }

    fun washStopNow() {
        sendQuiet("#SLOW:S\n")
        sendQuiet("0")
        washLaunch { washSay(washPick(WASH_STOP)) }
    }

    fun washStock() {
        sendQuiet("#STOCK\n")
        washLaunch { washSay(WASH_STOCK.first()) }
    }

    fun washDone() {
        sendQuiet("#STOCK\n")
        washLaunch { washSay(WASH_DONE.first()) }
    }

    private fun slow(dir: Char, ms: Int) = sendQuiet("#SLOW:$dir,$ms\n")
    private fun slowStop() = sendQuiet("#SLOW:S\n")

    fun washDunk() = washLaunch {
        for ((l, wait) in WASH_DUNK) { washSay(l); delay(wait) }
    }

    // خشک کردن: فن روشن + چند بار تکون خوردن (جهت وسط راه عوض میشه)
    fun washDry() = washLaunch {
        washSay(WashLine("فن رادیاتور روشن!", 7)); delay(1800)
        washSay(WashLine("لرز لرز لرز", 30))
        repeat(4) { slow('U', 15); delay(650); slow('D', 15); delay(650) }
        slowStop()
        washSay(WashLine("خشک شدم ، برق میزنم", 29))
    }

    // رقص کف: سه بار بالا پایین تند و شاد
    fun washDance() = washLaunch {
        washSay(WashLine("رقص کف شروع شد!", 9)); delay(1500)
        repeat(3) { slow('U', 18); delay(420); slow('D', 18); delay(420) }
        slowStop()
        washSay(WashLine("خسته شدم ، دینامم تموم", 25)); delay(2500)
    }

    // تست لرزش: لرزش‌های ریز و سریع مثل تست کمک‌فنر
    fun washTickle() = washLaunch {
        washSay(WashLine("تست لرزش بدنه شروع شد", 33)); delay(1800)
        repeat(6) { slow('U', 12); delay(200); slow('D', 12); delay(200) }
        slowStop()
        washSay(WashLine("کمک‌فنرها: واکنش عالی", 20)); delay(2600)
        washSay(WashLine("تست تموم شد ، همه‌چی سالمه", 7)); delay(2000)
    }

    // ناز: آروم میشینه (مثل تکیه دادن به دست) ، خرخر موتور ، بعد برمیگرده
    fun washPet() = washLaunch {
        washSay(WashLine("موتورم خرخر میکنه", 28))
        slow('D', 70); delay(1700); slowStop()
        delay(1800); washSay(WashLine("دور آرام ۸۰۰ ، خرخر", 31)); delay(3200)
        washSay(WashLine("رفیق ، تو بهترینی", 28)); delay(2800)
        slow('U', 70); delay(1700); slowStop()
    }

    // تعظیم
    fun washBow() = washLaunch {
        washSay(WashLine("با اجازه ، تعظیم", 20))
        slow('D', 25); delay(900); slowStop(); delay(1000)
        slow('U', 25); delay(1100); slowStop()
        washSay(WashLine("بنده در خدمتم", 20)); delay(2200)
    }

    // نفس عمیق: مثل باد کردن لاستیک
    fun washBreathe() = washLaunch {
        washSay(WashLine("نفس عمیق ، پمپ باد", 33))
        repeat(2) { slow('U', 60); delay(1500); slow('D', 60); delay(1500) }
        slowStop()
        washSay(WashLine("فشار باد ۳۲ پوند ، عالی", 7)); delay(2600)
        washSay(WashLine("آخیش ، شل شدم", 31)); delay(2000)
    }

    // عینک آفتابی (صحنه‌ی ماکت v37 ؛ تو حالت شستشو کار نمیکنه)
    fun setQuiet(on: Boolean) {
        tools.updateQuiet(on)
        sendQuiet("#QUIET:${if (on) 1 else 0}\n")
    }

    fun showShades() {
        if (!connected) { setStatus(St.NEED_CONNECT); return }
        sendQuiet("#CINE:7\n")
    }

    // ---- رفاقت: شمارش روزها ، پیام نقاط عطف و تولد ----
    // بعد از باز شدن قفل: مدت خاموشی رو به ماکت میگه و ماکت واکنش نشون میده
    private fun awayHello() {
        val off = pendingAway ?: return
        pendingAway = null
        awayJob?.cancel()
        awayJob = viewModelScope.launch {
            delay(24000)                                       // انیمیشن باز شدن قفل + صحنه‌های استارت/صبح تموم بشن
            runAway(off)
        }
    }

    private suspend fun runAway(off: Long) {
        if (!connected || washOn) return
        val plan = Away.plan(off)
        plan.scene?.let { sendQuiet("#CINE:$it\n"); delay(if (it == 8) 7200L else 4000L) }
        if (!connected || washOn) return
        sendQuiet("#AS:${plan.line.pose},${plan.line.text}\n")
        plan.follow?.let {
            delay(9000)
            if (connected && !washOn) sendQuiet("#AS:${it.pose},${it.text}\n")
        }
    }

    // تست از کارت ابزارها: مثل این بود که ماکت «seconds» ثانیه خاموش بوده
    fun awayTest(seconds: Long) {
        if (!connected) { setStatus(St.NEED_CONNECT); return }
        awayJob?.cancel()
        awayJob = viewModelScope.launch { runAway(seconds * 1000L) }
    }

    private fun friendHello() {
        viewModelScope.launch {
            delay(40000)                                       // بعد از انیمیشن باز شدن قفل ، صحنه‌های استارت/صبح و واکنش خاموشی
            val n = tools.friendNote() ?: return@launch
            if (connected && locked == false && !washOn) {
                sendQuiet("#SAY:${n.first}\n")
                tools.friendMarkShown()
                if (n.second) { delay(3500); sendQuiet("#CINE:0\n") }     // سالگرد = صحنه‌ی تولد
            }
        }
    }

    // پریست سرووها فقط روی گوشی ذخیره میشه ؛ رم ماکت مصرف نمیشه
    fun savePreset(slot: Int): Boolean {
        val ks = listOf("rf", "rb", "xf", "xb", "mf", "mb")
        if (ks.any { !info.containsKey(it) }) return false
        tools.savePreset(slot, ks.map { info[it] ?: 0 })
        return true
    }

    fun applyPreset(slot: Int) {
        val v = tools.preset(slot) ?: return
        if (!connected) { setStatus(St.NEED_CONNECT); return }
        applyServos(v[0], v[1], v[2], v[3], v[4], v[5])
    }
    private var wantConnected = false
    private var reconnectJob: Job? = null
    var lockWifi by mutableStateOf(bt.lockWifi); private set
    val canLockWifi: Boolean get() = bt.canLock

    private var factoryScreen = false     // الان تب کارخانه باز است؟
    var foreground by mutableStateOf(true); private set   // برنامه جلوی چشم کاربر است؟
    private var readJob: Job? = null

    // صف ارسال: بایت‌ها دقیقاً به ترتیب فشردن/رها کردن فرستاده می‌شوند
    private val outbox = Channel<String>(Channel.UNLIMITED)

    init {
        viewModelScope.launch {
            for (t in outbox) {
                bt.send(t).onFailure { lostConnection(St.SEND_FAILED) }
            }
        }
        viewModelScope.launch {
            while (true) {
                sim.tick(SystemClock.uptimeMillis())
                delay(10)
            }
        }
        viewModelScope.launch {
            while (true) {
                delay(30)
                testSenderTick()
            }
        }
        // هر ۴ ثانیه یک PING؛ ماکت PONG برمی‌گرداند و اگر اتصال مرده باشد سریع می‌فهمیم
        viewModelScope.launch {
            while (true) {
                delay(4000)
                if (connected) { pingSentAt = SystemClock.elapsedRealtime(); outbox.trySend("#PING\n") }
            }
        }
        bt.onNetworkLost = { viewModelScope.launch { if (connected) lostConnection(St.IDLE) } }
        refreshNetwork()
    }

    private fun setStatus(t: St, arg: String = "") {
        statusType = t
        statusArg = arg
    }

    private fun lostConnection(why: St) {
        live.clear()
        readJob?.cancel()
        connected = false
        battery = null
        factoryActive = false
        showroomOn = false
        game.leave()
        ctrlMode = 0
        info = emptyMap()
        pingMs = -1
        chgSeen = false
        if (washOn) { washOn = false; washJob?.cancel() }
        lightDemoJob?.cancel()
        macroJob?.cancel()
        setStatus(why)
        bt.disconnect()
        scheduleReconnect()
    }

    // تلاش دوباره‌ی خودکار (فقط وقتی برنامه جلوی چشمه ؛ ۱٫۵ ، ۳ ، ۵ ، ۸ ثانیه ...)
    private fun scheduleReconnect() {
        if (!wantConnected || reconnectJob?.isActive == true) return
        reconnectJob = viewModelScope.launch {
            val waits = longArrayOf(1500, 3000, 5000, 8000, 8000, 12000, 12000, 15000)
            var i = 0
            while (wantConnected && !connected && i < waits.size) {
                delay(waits[i])
                if (!wantConnected || connected) break
                if (!foreground) continue                  // برنامه پشت صحنه‌ست: صبر کن تا برگردی (شمارنده نمیره جلو)
                if (!connecting) { doConnect(quiet = true); i++ }
            }
            if (wantConnected && !connected) setStatus(St.FAIL_NOCAR)
        }
    }

    // ---------------- زبان ----------------
    fun switchLang(l: String) {
        lang = if (l == "en") "en" else "fa"
        settings.edit().putString("lang", lang).apply()
    }

    // ---------------- اتصال (وای‌فای) ----------------
    fun refreshNetwork() {
        wifiReady = bt.hasWifi || (bt.canLock && bt.lockWifi)   // با «قفل وای‌فای» لازم نیست از قبل دستی وصل باشی
    }

    fun changeLockWifi(on: Boolean) {
        bt.lockWifi = on
        lockWifi = on
        if (!on) bt.releaseNetwork()
        refreshNetwork()
    }

    private fun failStatus(e: Throwable) {
        val m = e.message ?: e.javaClass.simpleName
        when {
            m == "NO_WIFI" -> setStatus(St.FAIL_NOWIFI)
            e is java.net.SocketTimeoutException || e is java.net.ConnectException ||
                e is java.net.NoRouteToHostException -> setStatus(St.FAIL_NOCAR)
            else -> setStatus(St.FAIL_RAW, m)
        }
    }

    fun connect() = viewModelScope.launch {
        wantConnected = true
        doConnect(quiet = false)
    }

    private suspend fun doConnect(quiet: Boolean) {
        if (connecting) return
        connecting = true
        seenBeforeConnect = tools.lastSeenMs()          // آخرین لحظه‌ای که ماکت رو دیده بودیم (قبل از این اتصال)
        setStatus(St.CONNECTING)
        bt.connect()
            .onSuccess {
                connected = true
                locked = null
                wifiReady = true
                setStatus(St.CONNECTED, WifiClient.NAME)
                startReader()
                // مطمئن شو ماکت از جلسه‌ی قبلی تو حالت کارخانه گیر نکرده باشد
                factoryActive = factoryScreen && foreground
                outbox.trySend(if (factoryActive) factoryOnCmd() else factoryOffCmd())
                outbox.trySend("#MODE:0\n")                 // همیشه از حالت دستی شروع کن (ماکت ممکنه از جلسه‌ی قبل تو بازی/رقص مونده باشه)
                outbox.trySend("#EV:0\n")
                outbox.trySend("#GET\n")                    // وضعیت ماکت را بخوان
                outbox.trySend(timeLine())                   // ساعت گوشی + روز سال
                brain.savedScore()?.let { outbox.trySend("#SCORE:$it\n") }   // ماکت امتیازها و رابطه رو «یادش میاد»
                outbox.trySend("#HAB:" + brain.habLine() + "\n")            // عادت اومدن (ساعت‌های اتصال)
                outbox.trySend("#BR:1\n")                   // گزارش‌های مغز (ST: S: V: AC:) رو بفرست
                outbox.trySend("#QUIET:${if (tools.quiet) 1 else 0}\n")
                outbox.trySend("#DIAG\n")                   // دلیل آخرین ریست ماکت + حافظه (تشخیص ریست‌های ناخواسته)
            }
            .onFailure {
                connected = false
                refreshNetwork()
                if (!quiet) failStatus(it)
            }
        connecting = false
    }

    // اتصال سریع: اگر گوشی به وای‌فای وصل است همان لحظه وصل می‌شود؛ وگرنه false تا راهنمای اتصال نشان داده شود
    fun connectQuick(): Boolean {
        refreshNetwork()
        if (!wifiReady) return false
        connect()
        return true
    }

    fun disconnect() = viewModelScope.launch {
        wantConnected = false
        reconnectJob?.cancel()
        if (connected && (factoryActive || ctrlMode != 0)) {   // قبل از قطع شدن، ماکت را از کارخانه / بازی بیرون بیاور
            game.leave()
            if (ctrlMode != 0) bt.send("#MODE:0\n")
            if (factoryActive) bt.send(factoryOffCmd())
            delay(150)
        }
        readJob?.cancel()
        bt.disconnectAll()                         // سوکت + قفل وای‌فای ← گوشی به وای‌فای معمولی‌اش برمیگردد
        connected = false
        battery = null
        info = emptyMap()
        factoryActive = false
        showroomOn = false
        ctrlMode = 0
        setStatus(St.IDLE)
    }

    // خطوطی که ماکت می‌فرستد؛ مثلا BAT:87
    private fun startReader() {
        readJob?.cancel()
        readJob = viewModelScope.launch {
            bt.lines().collect { line -> parseLine(line) }
            // جریان تمام شد = اتصال قطع شده (مثلا ماژول خاموش شد)
            if (connected) lostConnection(St.IDLE)
        }
    }

    private fun parseLine(line: String) {
        tools.touchSeen()                                // هر خطی که از ماکت میاد = ماکت الان روشنه
        if (line == "PONG") {
            if (pingSentAt != 0L) {
                val r = (SystemClock.elapsedRealtime() - pingSentAt).toInt()
                pingSentAt = 0L
                if (r in 0..5000) pingMs = r
            }
            return
        }
        if (line.startsWith("ST:")) { brain.onStatus(line); return }
        if (line.startsWith("HB:")) { brain.onHab(line); return }
        if (line.startsWith("DG:")) {
            brain.onDiag(line, lang == "en")
            val up = line.removePrefix("DG:").split(',').getOrNull(6)?.trim()?.toLongOrNull()
            if (brain.rebootedNow && up != null && seenBeforeConnect > 0L) {          // ماکت خاموش/روشن شده: از آخرین دیدار تا لحظه‌ی بوت
                val offMs = (System.currentTimeMillis() - up * 1000L - seenBeforeConnect).coerceAtLeast(1000L)
                tools.addOffEvent(seenBeforeConnect, offMs)
                pendingAway = offMs
                if (locked == false) awayHello()
            }
            return
        }
        if (line.startsWith("CH:")) {
            val a = line.substring(3).split(',')
            if (a.size >= 5) {
                chgSeen = true
                chgVolts = (a[0].toIntOrNull() ?: 0) / 100f
                chgCharging = a[1] == "1"
                chgStep = (a[2].toIntOrNull() ?: 0) / 100f
                chgReading = a[3] == "1"
                chgModeNow = a[4].toIntOrNull() ?: 2
            }
            return
        }
        if (line.startsWith("S:")) {
            val txt = line.substring(2)
            voiceCmd.pauseFor(1200L + txt.length * 110L)          // ماکت داره حرف میزنه ؛ فرمان صوتی صدای خودش رو نشنوه
            game.voice.speakText(txt, lang == "en")
            return
        }
        if (line.startsWith("V:")) { line.substring(2).toIntOrNull()?.let { brain.buzz(it) }; return }
        if (line.startsWith("AC:")) {
            val i = line.substring(3).toIntOrNull() ?: return
            val names = if (lang == "en") BrainState.ACH_EN else BrainState.ACH_FA
            brain.showNote("🏆 " + (names.getOrNull(i) ?: ""))
            return
        }
        if (line.startsWith("CH:done")) { brain.showNote(if (lang == "en") "✅ Daily challenge done!" else "✅ چالش امروز تموم شد!"); return }
        if (line.startsWith("EV:")) {
            game.onEvent(line, lang == "en")
        } else if (line.startsWith("GS:")) {
            live.onLine(line)
        } else if (line.startsWith("BAT:")) {
            val v = line.substring(4).trim().toIntOrNull()
            battery = if (v == null || v < 0) null else v.coerceIn(0, 100)
            tools.onBattery(battery)
        } else if (line.length > 3 && line[0] == 'I' && line[2] == ':') {
            val m = HashMap(info)
            for (part in line.substring(3).split(';')) {
                val kv = part.split('=')
                if (kv.size == 2) kv[1].trim().toIntOrNull()?.let { m[kv[0].trim()] = it }
            }
            info = m
            if (line[1] == '2') {                           // وضعیت چراغ‌ها از ماکت
                m["md"]?.let {
                    if (SystemClock.uptimeMillis() - modeSetAt > 1500L) {   // پاسخ قدیمی وسط عوض کردن حالت رو نادیده بگیر
                        ctrlMode = it
                        if (it == 1 && !game.on) game.enter(m) else if (it != 1 && game.on) game.leave()
                    }
                }
                val lt = m["lt"] ?: 0
                lightSmall = (lt and 1) != 0
                lightHigh = (lt and 2) != 0
                lightRear = (lt and 4) != 0
                turnMode = m["tm"] ?: 0
                lightFx = m["fx"] ?: 0
            }
            if (line[1] == '3') {                           // باتری
                battery = if ((m["bo"] ?: 0) == 1) (m["bp"] ?: 0).coerceIn(0, 100) else null
            }
        }
    }

    fun send(text: String) {
        if (!connected) { setStatus(St.NEED_CONNECT); return }
        outbox.trySend(text)
    }

    // برای حالت بازی: بدون پیغام خطا (وقتی وصل نیستیم هیچ‌کاری نمیکند)
    fun sendQuiet(text: String) {
        if (connected) outbox.trySend(text)
    }

    // ---------------- چت: متن فارسی روی نمایشگر ماکت (ماکت خودش حروف را شکل می‌دهد) ----------------
    val chatLog = androidx.compose.runtime.mutableStateListOf<String>()

    fun say(text: String) {
        val t = text.replace('\n', ' ').replace('\r', ' ').trim().take(90)
        if (t.isEmpty()) return
        if (!connected) { setStatus(St.NEED_CONNECT); return }
        outbox.trySend("#SAY:" + t + "\n")
        if (!washOn && listOf("خوشگل", "قشنگ", "خفن", "باحال", "جذاب", "تیپ", "عینک", "ماشین").any { t.contains(it) } &&
            SystemClock.elapsedRealtime() - lastShades > 10 * 60 * 1000L) {
            lastShades = SystemClock.elapsedRealtime()                // تعریف شنید ← عینک میزنه و خودنمایی میکنه
            viewModelScope.launch { delay(4500); sendQuiet("#CINE:7\n") }
        }
        chatLog.add(t)
        if (chatLog.size > 30) chatLog.removeAt(0)
    }

    // ساعت گوشی را به ماکت می‌فرستد (صبح بخیر / شب بخیر / خواب‌آلودی شبانه)
    fun syncClock() = sendQuiet(timeLine())

    // #TIME:ساعت,دقیقه,روزسال (روزسال برای چالش روزانه‌ی ماکت)
    private fun timeLine(): String {
        val c = java.util.Calendar.getInstance()
        return "#TIME:" + c.get(java.util.Calendar.HOUR_OF_DAY) + "," + c.get(java.util.Calendar.MINUTE) + "," + c.get(java.util.Calendar.DAY_OF_YEAR) + "\n"
    }

    // کاراکتری که شبیه‌ساز باید ببیند (مطابق کد آردوینو، مستقل از فرمانی که کاربر ویرایش کرده)
    private fun canon(c: Cmd): Char = when (c.action) {
        "F_UP_S" -> 'F'
        "F_DN_S" -> 'B'
        "R_UP_S" -> 'R'
        "R_DN_S" -> 'L'
        "F_UP_F" -> '2'
        "F_DN_F" -> '1'
        "R_UP_F" -> 'Z'
        "R_DN_F" -> 'X'
        "M_ON" -> 'M'
        "M_OFF" -> 'N'
        "BOTH_UP" -> 'W'
        "BOTH_DN" -> 'D'
        "STOP" -> '0'
        else -> c.command.firstOrNull() ?: '\u0000'
    }

    // فشردن یک دکمه: هم فرمان می‌فرستد، هم همان را در شبیه‌ساز اجرا می‌کند (حتی بدون اتصال)
    fun press(c: Cmd) {
        send(c.command)
        sim.receive(canon(c))
    }

    // رها کردن دکمه‌ی حرکت آرام: فرمان توقف (در کد آردوینو هر کاراکتر دیگری حرکت را متوقف می‌کند)
    fun pressUp() {
        val stop = commands.firstOrNull { it.action == "STOP" }
        send(stop?.command ?: "0")
        sim.receive('0')
    }

    private fun cmdFor(action: String): Cmd? = commands.firstOrNull { it.action == action }

    // فرمان‌های چندبایتی (مثل «هر دو بالا»: هر بایت جدا و با فاصله‌ی کوتاه فرستاده می‌شود)
    fun pressMulti(c: Cmd) {
        viewModelScope.launch {
            for (ch in c.command) {
                send(ch.toString())
                sim.receive(ch)
                delay(40)
            }
        }
    }

    // ارتفاع فابریک = وضعیت استراحتِ سرووها (جلو 80، عقب 84). اگر میباخ روشن است با فرمان توقفش برمی‌گردد
    fun factory(c: Cmd) {
        // ماکت به ارتفاع فابریک (متوسط) می‌رود، نه کف
        if (sim.maybachOn) cmdFor("M_OFF")?.let { press(it) }
        send(c.command)
        sim.jumpTo(info["mf"] ?: 96, info["mb"] ?: 100)
    }

    // ---------------- ریموت پژو ----------------
    fun remoteLock() {
        send(cmdFor("LOCK")?.command ?: "K")
        if (connected) locked = true
    }

    fun remoteUnlock() {
        send(cmdFor("UNLOCK")?.command ?: "U")
        if (connected) locked = false
        if (connected) { awayHello(); friendHello() }
    }

    // ---------------- حالت کارخانه ----------------
    // وارد تب «کارخانه» که شدی فرمان ورود (Y) و وقتی از آن خارج شدی یا برنامه را بستی فرمان خروج (V) فرستاده می‌شود
    private fun factoryOnCmd(): String = cmdFor("FACTORY_ON")?.command ?: "Y"
    private fun factoryOffCmd(): String = cmdFor("FACTORY_OFF")?.command ?: "V"

    fun selectTab(i: Int) {
        tab = i
        factoryScreen = (i == 2)
        syncFactory()
    }

    fun updateForeground(fg: Boolean) {
        foreground = fg
        syncFactory()
        voiceCmd.setForeground(fg)                  // میکروفون فقط وقتی برنامه جلوی چشمه روشن میمونه
        if (fg && wantConnected && !connected) scheduleReconnect()
    }

    private fun syncFactory() {
        val want = factoryScreen && connected && foreground
        if (want == factoryActive) return
        factoryActive = want
        if (want) showroomOn = false           // ماکت موقع ورود به کارخانه نمایشگاهی را می‌بندد
        if (connected) outbox.trySend(if (want) factoryOnCmd() else factoryOffCmd())
    }

    // ---------------- فرمان‌های خطی منو (با # شروع و با Enter تمام می‌شوند) ----------------
    fun sendLine(cmd: String) = send("#" + cmd + "\n")

    fun requestInfo() {
        if (connected) outbox.trySend("#GET\n")
    }

    // ---- تشخیص شارژ (گزارش CH: از ماکت v37) ----
    var chgSeen by mutableStateOf(false); private set
    var chgVolts by mutableStateOf(0f); private set
    var chgCharging by mutableStateOf(false); private set
    var chgStep by mutableStateOf(0f); private set          // تغییر ولتاژ تو ۶ ثانیه‌ی اخیر
    var chgReading by mutableStateOf(false); private set    // خوندن باتری روشنه؟
    var chgModeNow by mutableStateOf(2); private set
    fun changeChargeMode(m: Int) = sendLine("CHG:$m")

    // ارتفاع جلو/عقب (۰..۱) از شبیه‌ساز برنامه (بدون پرسیدن از ماکت ← فرمان نگه‌داشتن دکمه قطع نمیشه)
    fun fracF(): Float = ((sim.dispF - 80f) / 32f).coerceIn(0f, 1f)
    fun fracB(): Float = ((sim.dispB - 84f) / 31f).coerceIn(0f, 1f)

    // ---------------- چراغ‌ها ----------------
    fun setSmall(on: Boolean) { send(if (on) "3" else "4"); if (connected) lightSmall = on }
    fun setHigh(on: Boolean) { send(if (on) "5" else "6"); if (connected) lightHigh = on }
    fun setRear(on: Boolean) { send(if (on) "9" else "a"); if (connected) lightRear = on }

    // راهنماها: دوباره زدنِ همان دکمه خاموشش می‌کند. 1 راست ، 2 چپ ، 3 فلاشر ، 4 نوبتی
    fun toggleTurn(mode: Int) {
        val off = (turnMode == mode)
        val ch = when (mode) {
            1 -> if (off) "f" else "e"
            2 -> if (off) "h" else "g"
            3 -> if (off) "8" else "7"
            else -> if (off) "j" else "i"
        }
        send(ch)
        if (connected) turnMode = if (off) 0 else mode
    }

    fun toggleFx(fx: Int) {
        if (turnMode == 5 && lightFx == fx) {
            send("p")
            if (connected) turnMode = 0
        } else {
            sendLine("LFX:$fx")
            if (connected) { turnMode = 5; lightFx = fx }
        }
    }

    // ---- نمایش همه‌ی حالت‌های چراغ پشت‌سرهم (چرخه) ----
    var lightDemoOn by mutableStateOf(false); private set
    var lightDemoName by mutableStateOf(""); private set
    var lightDemoSec by mutableStateOf(5); private set
    private var lightDemoJob: Job? = null

    fun changeLightDemoSec(sec: Int) { lightDemoSec = sec.coerceIn(2, 12) }

    fun lightDemoStart() {
        if (!connected) { setStatus(St.NEED_CONNECT); return }
        lightDemoJob?.cancel()
        lightDemoOn = true
        lightDemoJob = viewModelScope.launch {
            try {
                // پلیسی ، استروب ، موج ، نوبتی ، سریع ، ضربان قلب ، عربی (و بعد از اول)
                val steps = listOf("👮 پلیسی" to 1, "⚡ استروب" to 2, "🌊 موج" to 3, "🔀 نوبتی" to -1,
                    "🏁 سریع" to 5, "💓 ضربان قلب" to 4, "🚨 عربی" to 0)
                while (lightDemoOn && connected) {
                    for ((name, fx) in steps) {
                        if (!lightDemoOn || !connected) break
                        lightDemoName = name
                        if (fx < 0) { sendQuiet("i"); turnMode = 4 } else { sendLine("LFX:$fx"); turnMode = 5; lightFx = fx }   // نوبتی = i
                        delay(lightDemoSec * 1000L)
                        if (fx < 0) { sendQuiet("j") }
                    }
                }
            } finally {
                lightDemoOn = false
                lightDemoName = ""
            }
        }
    }

    fun lightDemoStop() {
        lightDemoOn = false
        lightDemoJob?.cancel()
        if (connected) { sendLine("LOFF"); lightSmall = false; lightHigh = false; lightRear = false; turnMode = 0 }
    }

    fun lightsOff() {
        sendLine("LOFF")
        if (connected) { lightSmall = false; lightHigh = false; lightRear = false; turnMode = 0 }
    }

    // ---------------- منوی ماکت ----------------
    // زاویه‌ی خواسته‌شده و آخرین زاویه‌ی فرستاده‌شده‌ی هر سروو (0 = جلو ، 1 = عقب)
    private val testWant = intArrayOf(-1, -1)
    private val testSent = intArrayOf(-1, -1)

    // هر مقدار جدید فقط «زاویه‌ی خواسته‌شده» را عوض می‌کند؛ هر ۳۰ میلی‌ثانیه فقط آخرین مقدار فرستاده می‌شود،
    // پس پشت‌سرهم زدن دکمه یا کشیدن اسلایدر صف درست نمی‌کند و سروو همیشه به آخرین زاویه می‌رود
    fun testServo(front: Boolean, angle: Int, force: Boolean = false) {
        testWant[if (front) 0 else 1] = angle
    }

    private fun testSenderTick() {
        if (!connected) return
        for (i in 0..1) {
            val w = testWant[i]
            if (w >= 0 && w != testSent[i]) {
                testSent[i] = w
                outbox.trySend("#" + (if (i == 0) "TF:" else "TB:") + w + "\n")
            }
        }
    }

    fun releaseServos() {
        testWant[0] = -1; testWant[1] = -1
        testSent[0] = -1; testSent[1] = -1
        sendLine("TX")
    }

    // با هر بار «برگشت به پیش‌فرض» یکی زیاد می‌شود تا صفحه‌های منو عددها را از ماکت دوباره بخوانند
    var syncTick by mutableStateOf(0); private set

    // فقط روی ماکت اعمال میشه (RAM) ؛ چیزی ذخیره نمیشه
    fun applyServos(rf: Int, rb: Int, xf: Int, xb: Int, mf: Int, mb: Int) {
        viewModelScope.launch {
            for ((k, v) in listOf("rf" to rf, "rb" to rb, "xf" to xf, "xb" to xb, "mf" to mf, "mb" to mb)) {
                sendLine("SET:$k=$v")
                delay(120)
            }
            delay(150)
            requestInfo()
        }
    }

    fun applyBattery(lo: Int, cr: Int, ca: Int) {
        viewModelScope.launch {
            sendLine("SET:cr=$cr")
            delay(120)
            sendLine("SET:lo=$lo")
            delay(120)
            sendLine("SET:ca=$ca")
            delay(150)
            requestInfo()
        }
    }

    fun resetCarDefaults() {
        viewModelScope.launch {
            releaseServosQuiet()
            sendLine("DEFAULTS")
            delay(1800)                 // ماکت نرم روی کف می‌نشیند
            requestInfo()
            delay(500)
            syncTick++                  // عددهای اسلایدرها دوباره از ماکت خوانده می‌شوند
        }
    }

    private fun releaseServosQuiet() {
        testWant[0] = -1; testWant[1] = -1
        testSent[0] = -1; testSent[1] = -1
    }

    fun restartCar() = sendLine("RESET")

    fun setBatteryEnabled(on: Boolean) {
        viewModelScope.launch {
            sendLine("BATON:" + (if (on) 1 else 0))
            delay(300)
            requestInfo()
        }
    }

    fun simBattery(pct: Int) {
        viewModelScope.launch {
            sendLine("BATSIM:$pct")
            delay(500)
            requestInfo()
        }
    }

    fun previewEyes(on: Boolean) {
        if (connected) outbox.trySend("#PV:" + (if (on) 1 else 0) + "\n")
    }
    fun preview(kind: String, id: Int) = sendLine("$kind:$id")

    // ---------------- حالت کنترل: دستی / بازی ----------------
    fun setMode(m: Int) {
        if (!connected) { setStatus(St.NEED_CONNECT); return }
        if (m == ctrlMode) return
        modeSetAt = SystemClock.uptimeMillis()
        if (m == 1) {
            if (sim.maybachOn) sim.receive('N')
            if (showroomOn) {                                   // نمایشگاهی با بازی جور نیست
                outbox.trySend(cmdFor("SHOW_OFF")?.command ?: "E")
                showroomOn = false
            }
            outbox.trySend("#MODE:1\n")
            ctrlMode = 1
            game.enter(info)
        } else {
            game.leave()
            outbox.trySend("#MODE:0\n")
            ctrlMode = 0
        }
    }

    // ---------------- حالت نمایشگاهی ----------------
    fun toggleShowroom() {
        if (!connected) { setStatus(St.NEED_CONNECT); return }
        if (showroomOn) {
            outbox.trySend(cmdFor("SHOW_OFF")?.command ?: "E")
            showroomOn = false
        } else {
            outbox.trySend(cmdFor("SHOW_ON")?.command ?: "S")
            showroomOn = true
        }
    }

    // ---------------- ویرایش فرمان‌ها ----------------
    fun upsert(c: Cmd) {
        val i = commands.indexOfFirst { it.id == c.id }
        commands = if (i >= 0) commands.toMutableList().also { it[i] = c } else commands + c
        store.save(commands)
    }

    fun delete(id: String) { commands = commands.filter { it.id != id }; store.save(commands) }

    fun resetDefaults() { store.reset(); commands = DEFAULT_COMMANDS }

    override fun onCleared() { wantConnected = false; shake.stop(); voiceCmd.stop(); game.shutdown(); bt.disconnectAll() }
}
