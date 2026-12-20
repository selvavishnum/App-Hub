package com.tulsigroups.apphub

import android.content.ComponentName
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Round 48 dp button. Instant feedback: ripple and a tick, before anything loads. */
@Composable
fun RoundIconButton(
    glyph: Glyph,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    background: Color = Color.Transparent,
) {
    val c = LocalColors.current
    val view = LocalView.current
    Box(
        modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(background)
            .clickable(role = Role.Button) {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                onClick()
            }
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { GlyphIcon(glyph, if (active) c.ink else c.soft) }
}

/** White card, 28 dp corners, a very soft shadow. */
fun Modifier.softCard(colors: AppColors, shape: Shape = RoundedCornerShape(28.dp), elevation: Dp = 2.dp): Modifier =
    this.shadow(elevation, shape, clip = false, ambientColor = Color(0x14000000), spotColor = Color(0x1F000000))
        .background(colors.card, shape)
        .border(1.dp, colors.line, shape)

@Composable
fun EmptyState(glyph: Glyph, text: String, modifier: Modifier = Modifier) {
    val c = LocalColors.current
    Column(
        modifier.fillMaxWidth().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        GlyphIcon(glyph, c.soft.copy(alpha = 0.35f), size = 64.dp)
        Spacer(Modifier.height(16.dp))
        Text(text, color = c.soft, fontSize = 15.sp, textAlign = TextAlign.Center)
    }
}

/** A quiet placeholder that fades in and out (alpha only), instead of a spinner. */
@Composable
fun Modifier.skeleton(): Modifier {
    val c = LocalColors.current
    val reduced = LocalReducedMotion.current
    val pulse = if (reduced) null else rememberInfiniteTransition(label = "skeleton").animateFloat(
        initialValue = 0.45f, targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "skeletonAlpha",
    )
    return this.graphicsLayer { alpha = pulse?.value ?: 0.7f }.background(c.pill)
}

/** Fades in and rises 8 dp, 30 ms after the one before. Only when [play] is true (the first load). */
@Composable
fun Modifier.riseIn(index: Int, play: Boolean): Modifier {
    val reduced = LocalReducedMotion.current
    val doIt = play && !reduced
    val alpha = remember { Animatable(if (doIt) 0f else 1f) }
    val rise = remember { Animatable(if (doIt) 1f else 0f) }
    val px = with(LocalDensity.current) { 8.dp.toPx() }
    LaunchedEffect(Unit) {
        if (doIt) {
            delay(index.coerceAtMost(14) * 30L)
            launch { alpha.animateTo(1f, tween(250, easing = FastOutSlowInEasing)) }
            rise.animateTo(0f, tween(250, easing = FastOutSlowInEasing))
        }
    }
    return this.graphicsLayer {
        this.alpha = alpha.value
        translationY = rise.value * px
    }
}

/** The icon of an app, loaded when it comes into view, never on the screen thread. */
@Composable
fun AppIcon(packageName: String, component: ComponentName?, size: Dp, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val key = AppCache.iconKey(packageName, component, 48)
    var bitmap by remember(key) { mutableStateOf(AppCache.peekIcon(key)) }
    LaunchedEffect(key) {
        if (bitmap == null) bitmap = withContext(Dispatchers.IO) { AppCache.icon(context, packageName, component, 48) }
    }
    val shown = bitmap
    if (shown == null) {
        Box(modifier.size(size).clip(RoundedCornerShape(size * 0.28f)).skeleton())
    } else {
        val image = remember(shown) { shown.asImageBitmap() }
        Image(image, contentDescription = null, modifier = modifier.size(size))
    }
}

/** A small count that pops in with a scale (transform only). */
@Composable
fun CountBadge(count: Int, modifier: Modifier = Modifier) {
    val reduced = LocalReducedMotion.current
    val scale = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(count > 0) { if (!reduced) scale.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 500f)) }
    Box(
        modifier
            .graphicsLayer { scaleX = scale.value; scaleY = scale.value }
            .height(18.dp)
            .background(Color(0xFFB3261E), CircleShape)
            .padding(horizontal = 5.dp),
        contentAlignment = Alignment.Center,
    ) { Text(if (count > 99) "99+" else count.toString(), color = Color.White, fontSize = 11.sp, maxLines = 1) }
}
