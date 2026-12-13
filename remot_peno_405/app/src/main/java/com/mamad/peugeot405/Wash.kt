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
        WashLine("اوه کف!", Pz.WOW), WashLine("قلقلکم میاد", Pz.LAUGH), WashLine("حمام کف عالیه", Pz.HAPPY),
        WashLine("بوی صابون میاد", Pz.CUTE), WashLine("من برفی شدم", Pz.BIGHAPPY), WashLine("کف تو چشمم نره", Pz.SCARED),
        WashLine("خیلی خوشم اومد", Pz.LOVE), WashLine("کف بیشتر بریز", Pz.EXCITED), WashLine("لباس کفی پوشیدم", Pz.SMUG)
    )),
    WashMood("🤗 ناز", "🤗 Pets", listOf(
        WashLine("نازم کن", Pz.CUTE), WashLine("آخیش", Pz.HAPPY), WashLine("همینجا خوبه", Pz.SHY),
        WashLine("دستت درد نکنه", Pz.LOVE), WashLine("دوستت دارم", Pz.LOVE), WashLine("چه نرم", Pz.SHY),
        WashLine("ناز شدم", Pz.HAPPY), WashLine("بیشتر نازم کن", Pz.CUTE), WashLine("ممنون که مراقبمی", Pz.LOVE)
    )),
    WashMood("🚿 آب", "🚿 Water", listOf(
        WashLine("آب سرده!", Pz.SCARED), WashLine("وای دوش!", Pz.SURPRISED), WashLine("بارون اومد", Pz.WOW),
        WashLine("آب تو گوشمه", Pz.CONFUSED), WashLine("پاک شدم", Pz.HAPPY), WashLine("نه نه آب نه", Pz.SCARED),
        WashLine("خنک شدم", Pz.SMUG), WashLine("آب بازی عالیه", Pz.LAUGH)
    )),
    WashMood("🤖 مکانیکی", "🤖 Mechanical", listOf(
        WashLine("شستشوی بدنه", Pz.FOCUS), WashLine("سنسورها ضدآب شد", Pz.FOCUS), WashLine("پمپ آماده است", Pz.FOCUS),
        WashLine("تمیزی ۷۰ درصد", Pz.FOCUS), WashLine("تایرها بعدی", Pz.SUSPECT), WashLine("حذف گرد و خاک", Pz.FOCUS),
        WashLine("سیستم ضدزنگ فعال", Pz.FOCUS), WashLine("فیلتر چشم تمیز", Pz.FOCUS), WashLine("در حال شستشو", Pz.FOCUS)
    )),
    WashMood("☀️ خشک", "☀️ Drying", listOf(
        WashLine("خشک شدم", Pz.HAPPY), WashLine("آفتاب خوبه", Pz.SMUG), WashLine("لرز لرز", Pz.DIZZY),
        WashLine("دستمال کو؟", Pz.SUSPECT), WashLine("خشکم کن", Pz.CUTE), WashLine("تمیز تمیز", Pz.STAR),
        WashLine("برق میزنم", Pz.STAR), WashLine("عطسه‌ام میاد", Pz.CONFUSED)
    ))
)

val WASH_ENTER = listOf(WashLine("وقت حمامه!", Pz.BIGHAPPY), WashLine("آماده‌ی حمامم", Pz.HAPPY))
val WASH_UP = listOf(WashLine("بلند میشم", Pz.RISE), WashLine("بالا بالا", Pz.EXCITED), WashLine("قد کشیدم", Pz.BIGHAPPY))
val WASH_DOWN = listOf(WashLine("میشینم", Pz.LOWER), WashLine("پایین پایین", Pz.LOWER), WashLine("نشستم", Pz.SMUG))
val WASH_STOP = listOf(WashLine("وایسا!", Pz.SURPRISED), WashLine("ایست", Pz.FOCUS), WashLine("اوکی وایسادم", Pz.SMUG))
val WASH_STOCK = listOf(WashLine("ارتفاع خودمه", Pz.HAPPY))
val WASH_DONE = listOf(WashLine("تمیز شدم! برق میزنم", Pz.STAR))
val WASH_DUNK = listOf(
    WashLine("آب بالا اومد!", Pz.SCARED) to 2300L, WashLine("دارم غرق میشم", Pz.DIZZY) to 2700L,
    WashLine("قلپ قلپ قلپ", Pz.SAD) to 2500L, WashLine("کمک!", Pz.SCARED) to 2300L,
    WashLine("شوخی بود! خوبم", Pz.LAUGH) to 0L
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
            ToolChip(tr("🎲 قاطی", "🎲 Mix"), active = vm.washMood == -1, modifier = Modifier.fillMaxWidth()) { vm.washSetMood(-1) }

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

            Text(tr("شیطنت‌ها", "Playful"), color = Steel, fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                ToolChip(tr("🌊 غرق شدن", "🌊 Drowning"), modifier = Modifier.weight(1f)) { vm.washDunk() }
                ToolChip(tr("💨 خشک کردن", "💨 Dry shake"), modifier = Modifier.weight(1f)) { vm.washDry() }
            }
            ToolChip(tr("✨ تمیز شد!", "✨ All clean!"), Gold, modifier = Modifier.fillMaxWidth()) { vm.washDone() }
            ToolChip(tr("خروج از حالت شستشو", "Leave wash mode"), Steel, modifier = Modifier.fillMaxWidth()) { onClose() }
        }
    }
}
