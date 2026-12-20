package com.mamad.peugeot405

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

// ---------------------------------------------------------------------------------
//  v5.9 — «شبح» : نمای کناری پژو ۴۰۵ سفید (باربند روی سقف ، رینگ ۱۰ پره ، نمایشگر تو شیشه‌ی جلو)
//  • بدنه با تعلیق واقعی بالا/پایین میره و کج میشه (از ارتفاع جلو و عقب)
//  • چراغ‌ها ، راهنما و چراغ ترمز پشت با وضعیت چراغ‌های ماکت روشن میشن
//  • چشم‌های ربات تو نمایشگر شیشه پلک میزنن و این‌ور اون‌ور نگاه میکنن
//  • حالت میباخ = بدنه‌ی شامپاینی
//  هیچ درصد و عددی نیست ؛ خود ماکت نشون داده میشه.
// ---------------------------------------------------------------------------------

@Composable
fun Car405Hero(vm: MainViewModel, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(24.dp)
    val inf = rememberInfiniteTransition(label = "car405")
    val t by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(4200, easing = LinearEasing), RepeatMode.Restart), label = "t")
    val bodyTarget = if (vm.sim.maybachOn) Color(0xFFE8D2A0) else Color(0xFFF1F2F4)
    val body by animateColorAsState(bodyTarget, tween(700), label = "body")

    Box(
        modifier.fillMaxWidth().height(200.dp).clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xFF141A22), Color(0xFF0B0E13))))
            .border(1.dp, Hair, shape)
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val u = minOf(w * 0.0084f, h * 0.0155f)           // واحد طول: ماشین ۱۰۰ واحد طول دارد
            val x0 = (w - 100f * u) / 2f
            val groundY = h * 0.84f
            val wheelR = 8.4f * u
            val wheelCy = groundY - wheelR
            val baseY0 = groundY - 7.5f * u                   // خط پایین بدنه (وقتی تعلیق وسطه)

            // ---- زمین و سایه ----
            drawLine(Color(0xFF2A323D), Offset(0f, groundY + 1.dp.toPx()), Offset(w, groundY + 1.dp.toPx()), 2.dp.toPx())
            drawRoundRect(
                Color.Black.copy(alpha = 0.55f), Offset(x0 + 4f * u, groundY - 1.2f * u), Size(92f * u, 2.6f * u), CornerRadius(1.3f * u)
            )
            // خط‌چین جاده‌ی متحرک وقتی چراغ/حرکتی هست (فقط تزئین)
            val dashOff = (t * 14f * u)
            var dx = -dashOff
            while (dx < w) {
                drawLine(Color(0xFF3A4452), Offset(dx, groundY + 9.dp.toPx()), Offset(dx + 7f * u, groundY + 9.dp.toPx()), 2.dp.toPx())
                dx += 14f * u
            }

            // ---- تعلیق: ارتفاع جلو/عقب ← بالا آمدن و کج شدن بدنه ----
            val fF = vm.fracF()
            val fB = vm.fracB()
            val clearF = (0.4f + 4.8f * fF) * u
            val clearB = (0.4f + 4.8f * fB) * u
            val lift = (clearF + clearB) / 2f
            val tilt = Math.toDegrees(atan2((clearF - clearB).toDouble(), (60f * u).toDouble())).toFloat()

            fun p(x: Float, y: Float) = Offset(x0 + x * u, baseY0 - y * u)   // مختصات بدنه (y رو به بالا)

            val bodyPath = Path().apply {
                moveTo(p(3f, 0f).x, p(3f, 0f).y)
                lineTo(p(0f, 9f).x, p(0f, 9f).y)         // سپر عقب
                lineTo(p(1f, 17f).x, p(1f, 17f).y)
                lineTo(p(6f, 22f).x, p(6f, 22f).y)       // صندوق
                lineTo(p(25f, 24f).x, p(25f, 24f).y)
                lineTo(p(34f, 37f).x, p(34f, 37f).y)     // شیشه‌ی عقب
                lineTo(p(38f, 40f).x, p(38f, 40f).y)     // سقف
                lineTo(p(60f, 40f).x, p(60f, 40f).y)
                lineTo(p(74f, 26f).x, p(74f, 26f).y)     // شیشه‌ی جلو
                lineTo(p(78f, 24f).x, p(78f, 24f).y)     // کاپوت
                lineTo(p(95f, 20f).x, p(95f, 20f).y)
                lineTo(p(99f, 14f).x, p(99f, 14f).y)
                lineTo(p(100f, 6f).x, p(100f, 6f).y)     // سپر جلو
                lineTo(p(97f, 0f).x, p(97f, 0f).y)
                close()
            }

            withTransform({
                translate(0f, -lift)
                rotate(-tilt, pivot = Offset(x0 + 50f * u, baseY0))
            }) {
                // بدنه
                drawPath(bodyPath, body)
                drawPath(bodyPath, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.22f), Color.Transparent, Color.Black.copy(alpha = 0.18f)),
                    startY = p(0f, 40f).y, endY = p(0f, 0f).y))
                // دور چرخ‌ها (قوس) ، فقط داخل بدنه
                clipPath(bodyPath) {
                    drawCircle(Color(0xFF12161C), 9.8f * u, p(20f, 0.9f))
                    drawCircle(Color(0xFF12161C), 9.8f * u, p(80f, 0.9f))
                }
                // بدنه: خط درها و دستگیره
                val seam = Color.Black.copy(alpha = 0.28f)
                drawLine(seam, p(50f, 38f), p(50f, 4f), 1.2f)
                drawLine(seam, p(33f, 36f), p(31f, 5f), 1.2f)
                drawLine(seam, p(72f, 28f), p(74f, 5f), 1.2f)
                drawRoundRect(Color(0xFFB9BEC6), p(44f, 19f), Size(5f * u, 1.1f * u), CornerRadius(0.5f * u))
                drawRoundRect(Color(0xFFB9BEC6), p(66f, 19f), Size(5f * u, 1.1f * u), CornerRadius(0.5f * u))
                // خط جانبی مشکی (قاب‌های دور ماشین)
                drawLine(Color(0xFF1B1F26), p(10f, 8f), p(92f, 8f), 1.6f * u)

                // شیشه‌ها
                val glass = Path().apply {
                    moveTo(p(30f, 25f).x, p(30f, 25f).y)
                    lineTo(p(36f, 37f).x, p(36f, 37f).y)
                    lineTo(p(60f, 37f).x, p(60f, 37f).y)
                    lineTo(p(71f, 27f).x, p(71f, 27f).y)
                    lineTo(p(71f, 25f).x, p(71f, 25f).y)
                    close()
                }
                drawPath(glass, Color(0xFF1C2631))
                drawLine(Color(0xFF0D1218), p(50f, 37f), p(50f, 25f), 2.2f)         // ستون وسط

                // ---- نمایشگر تو شیشه‌ی جلو + چشم‌های ربات ----
                val sx = 52f; val sy = 35.5f; val sw = 17f; val sh = 9f
                drawRoundRect(Color(0xFF070B10), p(sx, sy), Size(sw * u, sh * u), CornerRadius(1.2f * u))
                drawRoundRect(Color(0xFF2B84C8).copy(alpha = 0.55f), p(sx, sy), Size(sw * u, sh * u), CornerRadius(1.2f * u),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.2f))
                val blink = t > 0.93f || (t in 0.45f..0.48f)                         // پلک زدن
                val look = (sin(t * 6.2831853f) * 1.3f)                              // نگاه این‌ور اون‌ور
                val eyeH = if (blink) 0.7f else 4.6f
                for (ex in floatArrayOf(sx + 4.6f, sx + 12.4f)) {
                    drawRoundRect(
                        Color(0xFFEAF6FF), p(ex + look, sy - 4.5f + (4.6f - eyeH) / 2f), Size(3.6f * u, eyeH * u), CornerRadius(1.2f * u)
                    )
                }

                // ---- باربند روی سقف ----
                val rack = Color(0xFF14171C)
                drawLine(rack, p(40f, 40.8f), p(58f, 40.8f), 1.1f * u)
                drawLine(rack, p(43f, 40f), p(43f, 43f), 1.2f * u)
                drawLine(rack, p(55f, 40f), p(55f, 43f), 1.2f * u)
                drawRoundRect(rack, p(38f, 43f), Size(24f * u, 1.3f * u), CornerRadius(0.6f * u))

                // ---- چراغ‌ها ----
                val head = vm.lightSmall || vm.lightHigh
                val tail = vm.lightRear || vm.lightSmall
                val signalOn = vm.turnMode != 0 && t % 0.25f < 0.125f                // چشمک راهنما
                if (head) {
                    val beamLen = if (vm.lightHigh) 44f else 24f
                    val beam = Path().apply {
                        moveTo(p(99f, 15f).x, p(99f, 15f).y)
                        lineTo(p(99f + beamLen, 21f).x, p(99f + beamLen, 21f).y)
                        lineTo(p(99f + beamLen, 4f).x, p(99f + beamLen, 4f).y)
                        lineTo(p(99f, 11f).x, p(99f, 11f).y)
                        close()
                    }
                    drawPath(beam, Brush.horizontalGradient(
                        listOf(Color(0xFFFFF2B0).copy(alpha = if (vm.lightHigh) 0.55f else 0.35f), Color.Transparent),
                        startX = p(99f, 0f).x, endX = p(99f + beamLen, 0f).x))
                }
                drawRoundRect(if (head) Color(0xFFFFF6C8) else Color(0xFFD7DCE3), p(96.5f, 17f), Size(3.2f * u, 4.2f * u), CornerRadius(0.9f * u))
                drawRoundRect(if (signalOn) Color(0xFFFFA726) else Color(0xFFC98A2A).copy(alpha = 0.6f), p(96f, 12.5f), Size(3.4f * u, 1.8f * u), CornerRadius(0.6f * u))
                if (tail) drawCircle(Color(0xFFFF2D2D).copy(alpha = 0.30f), 5.5f * u, p(1.6f, 16f))
                drawRoundRect(if (tail) Color(0xFFFF3B3B) else Color(0xFF8A2A2A), p(0.2f, 18.6f), Size(3.2f * u, 4.2f * u), CornerRadius(0.9f * u))
                drawRoundRect(if (signalOn) Color(0xFFFFA726) else Color(0xFFC98A2A).copy(alpha = 0.6f), p(0.2f, 14f), Size(3.2f * u, 1.8f * u), CornerRadius(0.6f * u))
            }

            // ---- رینگ‌ها (۱۰ پره) ، روی زمین ثابت ----
            for (cx in floatArrayOf(x0 + 20f * u, x0 + 80f * u)) {
                val c = Offset(cx, wheelCy)
                drawCircle(Color(0xFF0C0E11), wheelR, c)                      // لاستیک
                drawCircle(Color(0xFFB4BAC4), wheelR * 0.70f, c)               // رینگ
                drawCircle(Color(0xFF21262E), wheelR * 0.60f, c)
                for (k in 0 until 10) {
                    val a = k * (6.2831853f / 10f) + 0.2f
                    drawLine(Color(0xFFC9CED6), c, Offset(c.x + cos(a) * wheelR * 0.66f, c.y + sin(a) * wheelR * 0.66f), 1.6f * u / 3f)
                }
                drawCircle(Color(0xFF8D94A0), wheelR * 0.17f, c)
                drawCircle(Color(0xFFE5E8ED), wheelR * 0.08f, c)
            }
        }
        Text(
            "SHABAH  ·  PEUGEOT 405", color = Steel, fontSize = 9.sp, letterSpacing = 3.sp, fontWeight = FontWeight.Medium,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp)
        )
    }
}
