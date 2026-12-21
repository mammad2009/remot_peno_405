package com.mamad.peugeot405

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp

// v5.9 — صفحه‌ی اصلی: فقط شیر پژو (خلوت و شیک). یه هاله‌ی خیلی ملایم پشتشه که تو حالت میباخ طلایی میشه ،
// و شیر با تغییر ارتفاع جلو/عقب خیلی کم کج میشه.
@Composable
fun LionHero(vm: MainViewModel, modifier: Modifier = Modifier) {
    val accent by animateColorAsState(if (vm.sim.maybachOn) Gold else Cyan, tween(700), label = "lionAccent")
    val inf = rememberInfiniteTransition(label = "lion")
    val pulse by inf.animateFloat(
        0f, 1f, infiniteRepeatable(tween(3600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "lionPulse"
    )
    Box(modifier.fillMaxWidth().height(210.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2f, size.height * 0.5f)
            val r = size.height * 0.62f
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(accent.copy(alpha = 0.09f + 0.05f * pulse), Color.Transparent), center = c, radius = r
                ),
                radius = r, center = c
            )
        }
        Image(
            painterResource(R.drawable.peugeot_lion), null,
            Modifier.size(width = 112.dp, height = 112.dp * LION_RATIO)
                .graphicsLayer { rotationZ = -(vm.fracF() - vm.fracB()) * 5f }
        )
    }
}
