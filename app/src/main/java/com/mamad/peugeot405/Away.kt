package com.mamad.peugeot405

// ---------------------------------------------------------------------------------
//  v5.9 — واکنش به «خاموش بودن ماکت»
//  برنامه آخرین لحظه‌ای که ماکت رو دیده ذخیره میکنه ؛ وقتی ماکت دوباره روشن و وصل میشه (و بعد از باز شدن قفل)
//  مدت خاموشی رو حساب میکنه و یکی از واکنش‌های زیر رو نشون میده. همه‌ی جمله‌ها و صحنه‌ها جدیدن
//  (صحنه‌ی ۸ = قهر ، صحنه‌ی ۹ = گلیچ برق). {d} = مدت خاموشی (مثلا «۳ ساعت»).
//  فقط حروف فارسیِ نمایشگر ماکت (لاتین/ایموجی/٪ نمایش داده نمیشه).
// ---------------------------------------------------------------------------------

class AwayLine(val text: String, val pose: Int)
class AwayPlan(val bucket: Int, val scene: Int?, val line: AwayLine, val follow: AwayLine?)

object Away {
    // شماره‌ی حالت‌های چشم (همون ترتیب enum ماکت)
    private const val HAPPY = 7; private const val SAD = 11; private const val SLEEPY = 12
    private const val SURPRISED = 14; private const val SCARED = 15; private const val SUSPECT = 18
    private const val CONFUSED = 19; private const val SMUG = 20; private const val CUTE = 21
    private const val GRUMPY = 27; private const val LOVE = 28; private const val DIZZY = 30
    private const val FOCUS = 33; private const val ANGRY = 10

    private fun fa(n: Long): String = n.toString().map { '۰' + (it - '0') }.joinToString("")

    fun duration(offMs: Long): String {
        val s = (offMs / 1000L).coerceAtLeast(1L)
        return when {
            s < 60L -> "${fa(s)} ثانیه"
            s < 3600L -> "${fa(s / 60L)} دقیقه"
            s < 48L * 3600L -> "${fa(s / 3600L)} ساعت"
            else -> "${fa(s / 86400L)} روز"
        }
    }

    // ۰ گلیچ(کمتر از ۲۵ ثانیه) ، ۱ کوتاه ، ۲ نیم‌ساعتی ، ۳ چند ساعت ، ۴ تقریبا یه روز ، ۵ چند روز
    fun bucket(offMs: Long): Int {
        val s = offMs / 1000L
        return when {
            s < 25L -> 0
            s < 300L -> 1
            s < 3600L -> 2
            s < 8L * 3600L -> 3
            s < 36L * 3600L -> 4
            else -> 5
        }
    }

    private val B0 = listOf(
        AwayLine("ریست شدم؟ یه لحظه همه‌چی سیاه شد", SURPRISED), AwayLine("سیستم دوباره بالا اومد ، همه‌چی سالمه", FOCUS),
        AwayLine("برق پرید؟ یه لحظه استارتم افتاد", SCARED), AwayLine("فقط {d} بود ولی کامپیوترم لرزید", CONFUSED),
        AwayLine("ولتاژ برگشت ، من هم برگشتم", SMUG)
    )
    private val B1 = listOf(
        AwayLine("{d} خاموشم کردی؟ سوئیچ بازی نیست", SMUG), AwayLine("فقط {d}؟ هنوز چراغ‌هام گرم نشده بود", SUSPECT),
        AwayLine("{d} تاریکی ، بدون رادیو ، بدون هیچی", SAD), AwayLine("برگشتی؟ {d} بود ولی حسابش رو دارم", GRUMPY),
        AwayLine("یه چرت {d}ه بود ، موتورم سرده", SLEEPY)
    )
    private val B2 = listOf(
        AwayLine("{d} خاموشم کردی! باتریم سرد شد", GRUMPY), AwayLine("{d} بی‌خبر! حداقل یه بوق میزدی", ANGRY),
        AwayLine("{d} پارک کردی رفتی؟ جریمه‌ات میکنم", SMUG), AwayLine("تو {d} دور آرامم هم یادم رفت", CONFUSED),
        AwayLine("ساعتم میگه {d} نبودی ، دقیق شمردم", SUSPECT)
    )
    private val B3 = listOf(
        AwayLine("{d} خاموش! ولتاژم رو چک کردی؟", SAD), AwayLine("{d} تو پارکینگ تنها ، رادیو هم نداشتم", SAD),
        AwayLine("سوپاپ‌هام از {d} بیکاری زنگ زد", SMUG), AwayLine("برگشتی؟ بعد {d}؟ قهرم", GRUMPY),
        AwayLine("{d} بدون برق ، حتی بوقم خوابید", SLEEPY)
    )
    private val B4 = listOf(
        AwayLine("{d} نیومدی! تایرهام باد خالی شد", SAD), AwayLine("{d}! باتری تقریبا مرد ، بدهکاری", ANGRY),
        AwayLine("قهرم! {d} ولم کردی", GRUMPY), AwayLine("گرد و خاک نشست رو سقفم ، {d} شد", CONFUSED),
        AwayLine("{d} بی‌خبر؟ این رفاقته؟", ANGRY)
    )
    private val B5 = listOf(
        AwayLine("{d}؟! روغنم لخته شد", SCARED), AwayLine("عنکبوت رو باربندم تار تنید", DIZZY),
        AwayLine("فکر کردم منو برای فروش گذاشتی", SAD), AwayLine("{d} بی‌من؟ حداقل یه استارت میزدی", GRUMPY),
        AwayLine("قهر قهر قهر! باتریم رو شارژ کن", ANGRY)
    )
    private val F3 = listOf(AwayLine("خیلی خب ، باتریم گفت قهر مصرف داره", SMUG))
    private val F4 = listOf(AwayLine("یه بنزین سوپر بریزی میبخشمت", CUTE))
    private val F5 = listOf(AwayLine("ولی دورم رفت بالا ، دیدمت", LOVE))

    val ALL_TEXTS: List<String> get() = (B0 + B1 + B2 + B3 + B4 + B5 + F3 + F4 + F5).map { it.text }

    private fun fill(l: AwayLine, d: String) = AwayLine(l.text.replace("{d}", d), l.pose)

    fun plan(offMs: Long): AwayPlan {
        val b = bucket(offMs)
        val d = duration(offMs)
        val bank = when (b) { 0 -> B0; 1 -> B1; 2 -> B2; 3 -> B3; 4 -> B4; else -> B5 }
        val scene = when (b) {
            0 -> 9
            3 -> if (kotlin.random.Random.nextInt(100) < 60) 8 else null
            4, 5 -> 8
            else -> null
        }
        val follow = when (b) { 3 -> F3; 4 -> F4; 5 -> F5; else -> emptyList() }.firstOrNull()?.let { fill(it, d) }
        return AwayPlan(b, scene, fill(bank.random(), d), if (scene == 8) follow else null)
    }
}
