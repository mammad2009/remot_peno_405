package com.mamad.peugeot405

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

// ---------------------------------------------------------------------------------
//  v5.9 — حالت شستشو
//  جمله‌ها و حالت چشم‌ها از اینجا به نمایشگر ماکت میرن (#WS:شماره_حالت,جمله). ماکت v37 تو این حالت
//  نگهبانی ، واکنش تصادفی ، صحنه‌ها و خوابیدن رو خاموش میکنه و فقط چشم‌ها + جمله‌ها هستن.
//  جمله‌ها کوتاه و فقط با حروف فارسیِ نمایشگر نوشته شدن (لاتین/ایموجی/٪ روی نمایشگر نیست).
// ---------------------------------------------------------------------------------

// شماره‌ی حالت‌های چشم (ترتیب enum کد ماکت)
private object Pz {
    const val HAPPY = 7; const val BIGHAPPY = 8; const val EXCITED = 9; const val SAD = 11
    const val SURPRISED = 14; const val SCARED = 15; const val SUSPECT = 18; const val CONFUSED = 19
    const val SMUG = 20; const val CUTE = 21; const val RISE = 22; const val LOWER = 23
    const val LAUGH = 25; const val WOW = 26; const val LOVE = 28; const val STAR = 29
    const val DIZZY = 30; const val SHY = 31; const val FOCUS = 33
}

class WashLine(val t: String, val pose: Int)
class WashMood(val fa: String, val en: String, val lines: List<WashLine>)

val WASH_MOODS = listOf(
    WashMood("🫧 کف", "🫧 Foam", listOf(
        WashLine("اوه کف!", Pz.WOW), WashLine("کف رفت تو سنسورها!", Pz.SCARED), WashLine("شامپو بدنه؟ بوی گل میده", Pz.HAPPY),
        WashLine("رنگ سفیدم برف شد", Pz.BIGHAPPY), WashLine("باربندم رو هم کف بزن", Pz.EXCITED),
        WashLine("رینگ‌هام رو بیشتر بشور", Pz.SMUG), WashLine("شیشه‌هام ، بدون خط لطفا", Pz.SUSPECT),
        WashLine("کف رو کاپوتم ، چه حس خوبی", Pz.LOVE), WashLine("واکس بعدش یادت نره", Pz.SMUG)
    )),
    WashMood("🤗 ناز", "🤗 Pets", listOf(
        WashLine("نازم کن", Pz.CUTE), WashLine("موتورم خرخر میکنه", Pz.LOVE), WashLine("دور آرام ۸۰۰ ، خرخر", Pz.SHY),
        WashLine("دستت گرمه ، مثل دینام", Pz.HAPPY), WashLine("کاپوتم رو ناز کن", Pz.CUTE),
        WashLine("با همین دستا منو ساختی", Pz.LOVE), WashLine("رفیق ، تو بهترینی", Pz.LOVE),
        WashLine("شاسی‌م آروم شد", Pz.SHY), WashLine("دوستت دارم", Pz.LOVE)
    )),
    WashMood("🚿 آب", "🚿 Water", listOf(
        WashLine("آب سرده!", Pz.SCARED), WashLine("برف‌پاک‌کنم خوشحاله", Pz.HAPPY), WashLine("اگزوزم رو آب نده!", Pz.SCARED),
        WashLine("چشمام ضدآب نیستن!", Pz.SCARED), WashLine("فیلتر هوام خیس نشه", Pz.SUSPECT),
        WashLine("شیشه‌شور فعال شد", Pz.FOCUS), WashLine("قطره‌ها رو کاپوت ، چه قشنگ", Pz.WOW),
        WashLine("شسته شدم ، سبک شدم", Pz.HAPPY), WashLine("پاک شدم", Pz.HAPPY)
    )),
    WashMood("🤖 تخصصی", "🤖 Technical", listOf(
        WashLine("فشار پمپ ۸۰ بار نرمال", Pz.FOCUS), WashLine("دمای رادیاتور ۸۵ درجه", Pz.FOCUS),
        WashLine("مهره‌ی چرخ‌ها سفت", Pz.FOCUS), WashLine("سیستم پنوماتیک فشار خوبه", Pz.FOCUS),
        WashLine("انژکتورها خشک بمونن", Pz.SUSPECT), WashLine("شاسی خیس ، موتور خشک", Pz.FOCUS),
        WashLine("تعلیق بالا پایین تست شد", Pz.FOCUS), WashLine("ضدیخ سالمه ، چک شد", Pz.FOCUS),
        WashLine("دیفرانسیل حمام نمیخواد", Pz.SMUG)
    )),
    WashMood("☀️ خشک", "☀️ Drying", listOf(
        WashLine("فن رادیاتور روشن!", Pz.HAPPY), WashLine("خشک شدم ، برق میزنم", Pz.STAR),
        WashLine("دستمال میکروفایبر کو؟", Pz.SUSPECT), WashLine("واکس نوبته رفیق", Pz.CUTE),
        WashLine("آفتاب خوبه ، موتورم گرم", Pz.SMUG), WashLine("لرز لرز ، فن روشن", Pz.DIZZY),
        WashLine("کاپوتم هنوز خیسه", Pz.CONFUSED)
    )),
    WashMood("🔧 شوخی", "🔧 Jokes", listOf(
        WashLine("هزار و هشتصد سی‌سی جون", Pz.SMUG), WashLine("تسمه‌تایمم رو سفت کن", Pz.SUSPECT),
        WashLine("من آب نمیخورم ، بنزین میخورم", Pz.SMUG), WashLine("پژو ۴۰۵ ، یه افسانه", Pz.STAR),
        WashLine("ریست شدم؟ نه ، شوخی", Pz.LAUGH), WashLine("دنده‌عقب نمیرم ، فقط جلو", Pz.SMUG),
        WashLine("کلاچم رو نصفه ول نکن", Pz.SCARED), WashLine("چراغ چکم روشنه ، عاشقم", Pz.LOVE)
    ))
)

val WASH_ENTER = listOf(WashLine("وقت حمامه!", Pz.BIGHAPPY), WashLine("سیستم شستشو آماده", Pz.FOCUS))
val WASH_UP = listOf(WashLine("بلند میشم", Pz.RISE), WashLine("جک‌ها فعال ، بالا!", Pz.EXCITED), WashLine("قد کشیدم", Pz.BIGHAPPY))
val WASH_DOWN = listOf(WashLine("میشینم", Pz.LOWER), WashLine("جک‌ها آزاد ، پایین", Pz.LOWER), WashLine("نشستم ، افتاده‌ام", Pz.SMUG))
val WASH_STOP = listOf(WashLine("وایسا!", Pz.SURPRISED), WashLine("ایست", Pz.FOCUS), WashLine("اوکی وایسادم", Pz.SMUG))
val WASH_STOCK = listOf(WashLine("ارتفاع خودمه", Pz.HAPPY))
val WASH_DONE = listOf(WashLine("تمیز شدم! برق میزنم", Pz.STAR))
val WASH_DUNK = listOf(
    WashLine("آب تا کف شاسی رسید!", Pz.SCARED) to 2400L, WashLine("اگزوزم قلپ قلپ میکنه", Pz.DIZZY) to 2700L,
    WashLine("من ناو نیستم ، ماشینم!", Pz.SCARED) to 2500L, WashLine("کمک! کیلومترشمارم خیسه", Pz.SAD) to 2400L,
    WashLine("شوخی بود ، ضدزنگم کردی", Pz.LAUGH) to 0L
)

@Composable
fun WashDialog(vm: MainViewModel, onClose: () -> Unit) {
    val en = vm.lang == "en"
    fun tr(fa: String, e: String) = if (en) e else fa
    val shape = RoundedCornerShape(18.dp)
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxSize().background(Color(0xFF0B0D10)).padding(18.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(tr("🧽 حالت شستشو", "🧽 Wash mode"), color = Silver, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Text(
                tr("نگهبانی ، واکنش‌های تصادفی و خوابیدن خاموشه (لرزش موقع شستن آلارم نمیده). سرووها فقط با دکمه‌های پایین حرکت میکنن. اگه ارتباط ۳۰ ثانیه قطع بشه ماکت خودش برمیگرده.",
                    "Guard, random reactions and sleep are off (scrubbing won't set the alarm). Servos move only with the buttons below. If the link drops for 30 s the car leaves wash mode by itself."),
                color = Steel, fontSize = 11.5.sp
            )
            Text(
                if (vm.washLine.isEmpty()) "…" else "«${vm.washLine}»", color = Gold, fontSize = 17.sp,
                modifier = Modifier.fillMaxWidth().clip(shape).background(Surface2).border(1.dp, Hair, shape).padding(16.dp)
            )

            Text(tr("حال‌وهوای ماکت (جمله‌ها خودکار هر چند ثانیه)", "Mood (lines appear on their own every few seconds)"), color = Steel, fontSize = 12.sp)
            WASH_MOODS.chunked(2).forEachIndexed { r, row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    row.forEachIndexed { c, m ->
                        val idx = r * 2 + c
                        ToolChip(if (en) m.en else m.fa, active = vm.washMood == idx, modifier = Modifier.weight(1f)) { vm.washSetMood(idx) }
                    }
                }
            }
            ToolChip(tr("🎲 قاطی (همه‌چی)", "🎲 Mix (everything)"), active = vm.washMood == -1, modifier = Modifier.fillMaxWidth()) { vm.washSetMood(-1) }

            Text(tr("سرووها (یک بار بزن ، خودش تا آخر میره)", "Servos (tap once, it goes all the way)"), color = Steel, fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                ToolChip(tr("⬆ آروم بالا", "⬆ Slow up"), modifier = Modifier.weight(1f)) { vm.washSlow('U', 40) }
                ToolChip(tr("⬇ آروم پایین", "⬇ Slow down"), modifier = Modifier.weight(1f)) { vm.washSlow('D', 40) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                ToolChip(tr("⬆ خیلی آروم", "⬆ Very slow"), modifier = Modifier.weight(1f)) { vm.washSlow('U', 110) }
                ToolChip(tr("⬇ خیلی آروم", "⬇ Very slow"), modifier = Modifier.weight(1f)) { vm.washSlow('D', 110) }
            }
            ToolChip(tr("↕ ارتفاع فابریک", "↕ Stock height"), modifier = Modifier.fillMaxWidth()) { vm.washStock() }
            ToolChip(tr("🛑 توقف فوری", "🛑 Stop now"), Danger, modifier = Modifier.fillMaxWidth()) { vm.washStopNow() }

            Text(tr("حرکت‌های بامزه (ماکت جک‌هاش رو حرکت میده)", "Cute moves (the car moves its suspension)"), color = Steel, fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                ToolChip(tr("🕺 رقص کف", "🕺 Foam dance"), modifier = Modifier.weight(1f)) { vm.washDance() }
                ToolChip(tr("🔧 تست لرزش", "🔧 Vibration test"), modifier = Modifier.weight(1f)) { vm.washTickle() }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                ToolChip(tr("🥰 ناز کردن", "🥰 Pet"), modifier = Modifier.weight(1f)) { vm.washPet() }
                ToolChip(tr("🙇 تعظیم", "🙇 Bow"), modifier = Modifier.weight(1f)) { vm.washBow() }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                ToolChip(tr("🫁 نفس عمیق (باد لاستیک)", "🫁 Deep breath (tyre air)"), modifier = Modifier.weight(1f)) { vm.washBreathe() }
                ToolChip(tr("🌊 غرق شدن", "🌊 Drowning"), modifier = Modifier.weight(1f)) { vm.washDunk() }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                ToolChip(tr("💨 خشک کردن", "💨 Dry shake"), modifier = Modifier.weight(1f)) { vm.washDry() }
                ToolChip(tr("✨ تمیز شد!", "✨ All clean!"), Gold, modifier = Modifier.weight(1f)) { vm.washDone() }
            }
            ToolChip(tr("خروج از حالت شستشو", "Leave wash mode"), Steel, modifier = Modifier.fillMaxWidth()) { onClose() }
        }
    }
}

// کارت صفحه‌ی اصلی: ورود به حالت شستشو + عینک آفتابی
@Composable
fun WashEntryCard(vm: MainViewModel) {
    val en = vm.lang == "en"
    val shape = RoundedCornerShape(20.dp)
    var open by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(vm.washOn) { if (!vm.washOn) open = false }
    Row(
        Modifier.fillMaxWidth().clip(shape).background(Surface2).border(1.dp, Hair, shape).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ToolChip(if (en) "🧽 Wash mode" else "🧽 حالت شستشو", Gold, modifier = Modifier.weight(1f)) { if (vm.washStart()) open = true }
        ToolChip(if (en) "😎 Shades" else "😎 عینک بزن", modifier = Modifier.weight(1f)) { vm.showShades() }
    }
    if (open) WashDialog(vm) { open = false; vm.washStop() }
}
