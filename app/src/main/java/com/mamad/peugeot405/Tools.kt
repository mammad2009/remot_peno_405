package com.mamad.peugeot405

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

// ---------------------------------------------------------------------------------
//  v5.9 — ابزارها: ماکروها ، پریست سروو (فقط روی گوشی) ، کیفیت اتصال ، لاگ ریست ، یادآور شارژ
//  همه‌ی این‌ها سمت گوشی هستن و رم ماکت رو مصرف نمیکنن.
// ---------------------------------------------------------------------------------

class MacroStep(val send: String, val waitMs: Long)

class Macro(val id: String, val fa: String, val en: String, val descFa: String, val descEn: String, val steps: List<MacroStep>)

// #SLOW:D = هر دو سروو آروم تا آخر پایین ، #SLOW:U = تا آخر بالا (نیاز به ماکت v37)
val MACROS = listOf(
    Macro(
        "park", "🅿️ ورود به پارکینگ", "🅿️ Park it",
        "چراغ کوچک ← آروم تا آخر پایین ← چراغ‌ها خاموش ← قفل", "Small lights → slowly all the way down → lights off → lock",
        listOf(MacroStep("3", 600), MacroStep("#SLOW:D,40\n", 8000), MacroStep("#LOFF\n", 600), MacroStep("K", 0))
    ),
    Macro(
        "leave", "🚗 آماده‌ی حرکت", "🚗 Ready to roll",
        "باز کردن قفل ← آروم تا آخر بالا ← چراغ کوچک", "Unlock → slowly all the way up → small lights",
        listOf(MacroStep("U", 11000), MacroStep("#SLOW:U,40\n", 8000), MacroStep("3", 0))
    ),
    Macro(
        "bow", "🙇 تعظیم و سلام", "🙇 Bow & hello",
        "آروم پایین ← آروم بالا ← ارتفاع فابریک", "Slowly down → slowly up → stock height",
        listOf(MacroStep("#SLOW:D,25\n", 4500), MacroStep("#SLOW:U,25\n", 4500), MacroStep("#STOCK\n", 0))
    ),
    Macro(
        "night", "🌙 شب بخیر", "🌙 Good night",
        "خیلی آروم پایین ← چراغ‌ها خاموش ← قفل", "Very slowly down → lights off → lock",
        listOf(MacroStep("#SLOW:D,60\n", 10000), MacroStep("#LOFF\n", 600), MacroStep("K", 0))
    )
)

class ToolsStore(private val ctx: Context) {
    private val p = ctx.getSharedPreferences("tools", Context.MODE_PRIVATE)

    // ---- رفاقت (v5.9): از اولین باری که برنامه باز شده روزها شمرده میشه ----
    private fun today(): Long {
        val c = java.util.Calendar.getInstance()
        return (c.timeInMillis + c.timeZone.getOffset(c.timeInMillis)) / 86400000L
    }
    private val firstDay: Long = p.getLong("firstDay", 0L).let {
        if (it != 0L) it else today().also { d -> p.edit().putLong("firstDay", d).apply() }
    }
    fun friendDays(): Int = (today() - firstDay + 1).toInt()

    private fun fa(n: Int): String = n.toString().map { '۰' + (it - '0') }.joinToString("")

    // پیام امروز (متن ، آیا سالگرد/تولده) ؛ یا null اگه امروز پیامی نیست یا قبلا نشون داده شده
    fun friendNote(): Pair<String, Boolean>? {
        if (p.getLong("friendShown", 0L) == today()) return null
        val d = friendDays()
        if (d > 1 && (d - 1) % 365 == 0) return "تولدم مبارک! یه سال بزرگ‌تر شدم" to true
        val text = when (d) {
            1 -> "امروز اولین روز رفاقتمونه!"
            7 -> "یه هفته‌ست رفیقیم!"
            30 -> "یه ماهه رفیقیم ، دمت گرم"
            100 -> "صد روز رفاقت! تبریک رفیق!"
            50, 150, 200, 250, 300, 500 -> "${fa(d)} روزه که رفیقیم"
            else -> return null
        }
        return text to false
    }
    fun friendMarkShown() { p.edit().putLong("friendShown", today()).apply() }

    var quiet by mutableStateOf(p.getBoolean("quiet", true)); private set      // سکوت شبانه ۱ تا ۷ صبح (پیش‌فرض روشن)
    fun updateQuiet(on: Boolean) { quiet = on; p.edit().putBoolean("quiet", on).apply() }

    // ---- خاموشی ماکت (v5.9): آخرین لحظه‌ای که ماکت دیده شد + لاگ ۱۰ خاموشی آخر ----
    private var seenWrittenAt = 0L
    fun touchSeen() {
        val n = System.currentTimeMillis()
        if (n - seenWrittenAt > 4000L) { seenWrittenAt = n; p.edit().putLong("lastSeen", n).apply() }
    }
    fun lastSeenMs(): Long = p.getLong("lastSeen", 0L)
    val offLog = androidx.compose.runtime.mutableStateListOf<String>().apply {
        (p.getString("offLog", "") ?: "").split('\n').filter { it.isNotBlank() }.forEach { add(it) }
    }
    fun addOffEvent(fromMs: Long, durMs: Long) {
        val stamp = java.text.SimpleDateFormat("MM/dd HH:mm", java.util.Locale.US).format(java.util.Date(fromMs))
        offLog.add(0, "$stamp · " + Away.duration(durMs))
        while (offLog.size > 10) offLog.removeAt(offLog.size - 1)
        p.edit().putString("offLog", offLog.joinToString("\n")).apply()
    }
    fun clearOffLog() { offLog.clear(); p.edit().putString("offLog", "").apply() }

    var presetTick by mutableStateOf(0); private set
    var chargeAlert by mutableStateOf(p.getBoolean("chgAlert", false)); private set
    var alertLevel by mutableStateOf(p.getInt("chgLevel", 20)); private set
    private var armed = true

    fun preset(slot: Int): List<Int>? =
        p.getString("preset$slot", null)?.split(',')?.mapNotNull { it.toIntOrNull() }?.takeIf { it.size == 6 }

    fun savePreset(slot: Int, v: List<Int>) {
        p.edit().putString("preset$slot", v.joinToString(",")).apply()
        presetTick++
    }

    fun presetText(slot: Int, en: Boolean): String {
        val v = preset(slot) ?: return if (en) "empty" else "خالی"
        return "F ${v[0]}°–${v[2]}°  R ${v[1]}°–${v[3]}°  mid ${v[4]}/${v[5]}"
    }

    fun updateChargeAlert(on: Boolean) {
        chargeAlert = on
        p.edit().putBoolean("chgAlert", on).apply()
        armed = true
    }

    fun updateAlertLevel(v: Int) {
        alertLevel = v
        p.edit().putInt("chgLevel", v).apply()
        armed = true
    }

    // با هر درصد جدید باتری صدا زده میشه ؛ یک بار زیر حد هشدار میده و بعد از ۱۰٪ بالاتر رفتن دوباره فعال میشه
    fun onBattery(level: Int?) {
        if (level == null || !chargeAlert) return
        if (level <= alertLevel) {
            if (armed) { armed = false; notifyLow(level) }
        } else if (level > alertLevel + 10) armed = true
    }

    fun hasNotifPermission(): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    private fun notifyLow(level: Int) {
        if (!hasNotifPermission()) return
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel("battery") == null)
            nm.createNotificationChannel(NotificationChannel("battery", "Battery", NotificationManager.IMPORTANCE_DEFAULT))
        val open = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)?.let {
            PendingIntent.getActivity(ctx, 0, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }
        val n = NotificationCompat.Builder(ctx, "battery")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("🔋 باتری ماکت $level٪")
            .setContentText("وقت شارژه — ماکت رو به شارژر بزن.")
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(4051, n) }
    }
}

@Composable
internal fun ToolChip(text: String, color: Color = Silver, active: Boolean = false, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Text(
        text, color = if (active) Gold else color, fontSize = 12.5.sp,
        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        modifier = modifier.clip(shape).background(Surface3).border(1.dp, if (active) Gold else Hair, shape)
            .clickable { onClick() }.padding(horizontal = 13.dp, vertical = 8.dp)
    )
}

@Composable
fun ToolsCard(vm: MainViewModel) {
    val en = vm.lang == "en"
    fun tr(fa: String, e: String) = if (en) e else fa
    val ctx = LocalContext.current
    val shape = RoundedCornerShape(22.dp)
    val tools = vm.tools
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        tools.updateChargeAlert(ok || tools.hasNotifPermission())
    }
    var presetMsg by androidx.compose.runtime.remember { mutableStateOf("") }

    Column(
        Modifier.fillMaxWidth().clip(shape).background(Surface2).border(1.dp, Hair, shape).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(tr("ابزارها", "Tools"), color = Silver, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)

        // ---- شناسنامه‌ی رفیق ----
        Text(
            tr("🤝 «شبح» · پژو ۴۰۵ GLX · اولین ماکت ساخته‌ی دست ممد · رفاقت: ${tools.friendDays()} روز",
                "🤝 \"Shabah\" · Peugeot 405 GLX · my first build · friends for ${tools.friendDays()} days"),
            color = Gold, fontSize = 13.sp, fontWeight = FontWeight.Medium
        )
        ToolChip(tr("😎 عینک بزن و خودنمایی کن", "😎 Put on shades & show off"), modifier = Modifier.fillMaxWidth()) { vm.showShades() }

        // ---- حالت شستشو ----
        var washOpen by androidx.compose.runtime.remember { mutableStateOf(false) }
        ToolChip(tr("🧽 حالت شستشو (ناز ، کف ، آب ، خشک کردن)", "🧽 Wash mode (pets, foam, water, drying)"), Gold, modifier = Modifier.fillMaxWidth()) {
            if (vm.washStart()) washOpen = true
        }
        androidx.compose.runtime.LaunchedEffect(vm.washOn) { if (!vm.washOn) washOpen = false }
        if (washOpen) WashDialog(vm) { washOpen = false; vm.washStop() }

        // ---- کیفیت اتصال ----
        val ping = vm.pingMs
        val (q, qc) = when {
            !vm.connected -> tr("قطع", "offline") to Danger
            ping < 0 -> tr("در حال اندازه‌گیری…", "measuring…") to Steel
            ping < 80 -> tr("عالی", "great") to Ok
            ping < 250 -> tr("خوب", "good") to Gold
            else -> tr("ضعیف (نزدیک‌تر بیا)", "weak (move closer)") to Danger
        }
        Text(
            tr("📶 اتصال: ", "📶 Link: ") + q + (if (vm.connected && ping >= 0) " · ${ping}ms" else ""),
            color = qc, fontSize = 13.sp
        )

        // ---- ماکروها ----
        Text(tr("ماکروها (چند فرمان پشت‌سرهم)", "Macros (several commands in a row)"), color = Steel, fontSize = 12.sp)
        MACROS.forEach { m ->
            val running = vm.macroRunning == m.id
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    ToolChip(if (en) m.en else m.fa, active = running) { if (running) vm.stopMacro() else vm.runMacro(m) }
                    if (running) ToolChip(tr("⏹ توقف", "⏹ Stop"), Danger) { vm.stopMacro() }
                }
                Text(if (en) m.descEn else m.descFa, color = Steel, fontSize = 11.sp)
            }
        }

        // ---- پریست سروو ----
        Text(tr("پریست‌های سروو (روی گوشی ذخیره میشن)", "Servo presets (stored on the phone)"), color = Steel, fontSize = 12.sp)
        val tick = tools.presetTick
        for (slot in 1..3) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("$slot", color = Gold, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    if (tick >= 0) tools.presetText(slot, en) else "", color = Silver, fontSize = 11.5.sp,
                    modifier = Modifier.weight(1f).padding(horizontal = 4.dp)
                )
                ToolChip(tr("ذخیره", "Save")) {
                    presetMsg = if (vm.savePreset(slot)) tr("پریست $slot ذخیره شد.", "Preset $slot saved.")
                    else tr("اول وصل شو (تنظیمات از ماکت خونده میشه).", "Connect first (values are read from the car).")
                }
                ToolChip(tr("اعمال", "Apply")) {
                    if (tools.preset(slot) == null) presetMsg = tr("این پریست خالیه.", "This preset is empty.") else vm.applyPreset(slot)
                }
            }
        }
        if (presetMsg.isNotEmpty()) Text(presetMsg, color = Gold, fontSize = 11.5.sp)

        // ---- یادآور شارژ ----
        Text(tr("یادآور شارژ", "Charge reminder"), color = Steel, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            ToolChip(
                if (tools.chargeAlert) tr("🔔 روشن", "🔔 On") else tr("🔕 خاموش", "🔕 Off"),
                active = tools.chargeAlert
            ) {
                if (tools.chargeAlert) tools.updateChargeAlert(false)
                else if (tools.hasNotifPermission()) tools.updateChargeAlert(true)
                else if (Build.VERSION.SDK_INT >= 33) permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            ToolChip("−") { tools.updateAlertLevel((tools.alertLevel - 5).coerceAtLeast(10)) }
            Text(tr("زیر ${tools.alertLevel}٪", "below ${tools.alertLevel}%"), color = Silver, fontSize = 13.sp)
            ToolChip("+") { tools.updateAlertLevel((tools.alertLevel + 5).coerceAtMost(50)) }
        }
        Text(
            tr("وقتی برنامه باز و به ماکت وصله و باتری از حد بالا کمتر بشه اعلان میاد (نیاز به روشن بودن باتری تو منوی ماکت).",
                "A notification appears while the app is connected and the battery drops below the level (battery reading must be on in the car menu)."),
            color = Steel, fontSize = 11.sp
        )

        // ---- خاموشی ماکت ----
        Text(tr("خاموشی‌های ماکت (کی خاموش شد ← چقدر خاموش بود)", "Car power-offs (when it went off → how long)"), color = Steel, fontSize = 12.sp)
        if (tools.offLog.isEmpty()) Text(tr("هنوز خاموشی‌ای ثبت نشده.", "No power-offs recorded yet."), color = Silver, fontSize = 11.5.sp)
        else {
            tools.offLog.forEach { Text("• $it", color = Silver, fontSize = 11.5.sp) }
            ToolChip(tr("پاک کردن", "Clear"), Steel) { tools.clearOffLog() }
        }
        Text(tr("تست واکنش خاموشی (ماکت باید بازِ قفل باشه):", "Test the power-off reaction (car must be unlocked):"), color = Steel, fontSize = 11.5.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ToolChip(tr("۱۰ ثانیه", "10 s")) { vm.awayTest(10) }
            ToolChip(tr("۳ دقیقه", "3 min")) { vm.awayTest(180) }
            ToolChip(tr("۳۰ دقیقه", "30 min")) { vm.awayTest(1800) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ToolChip(tr("۳ ساعت", "3 h")) { vm.awayTest(3 * 3600L) }
            ToolChip(tr("۲۰ ساعت", "20 h")) { vm.awayTest(20 * 3600L) }
            ToolChip(tr("۳ روز", "3 days")) { vm.awayTest(3 * 86400L) }
        }

        // ---- لاگ ریست ----
        val log = vm.brain.diagLog
        Text(tr("لاگ ریست‌های ماکت", "Car reset log"), color = Steel, fontSize = 12.sp)
        if (log.isEmpty()) Text(tr("تا حالا ریست ناخواسته‌ای دیده نشده.", "No unexpected resets seen yet."), color = Silver, fontSize = 11.5.sp)
        else {
            log.forEach { Text("• $it", color = Silver, fontSize = 11.5.sp) }
            ToolChip(tr("پاک کردن لاگ", "Clear log"), Steel) { vm.brain.clearDiagLog() }
        }
    }
}
