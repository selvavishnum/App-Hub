package com.tulsigroups.apphub

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

class NavTab(val glyph: Glyph, val label: String)

/**
 * A pill that floats above the bottom edge. The light highlight under the chosen tab slides to the tab that is tapped
 * (a spring, translation only), and a small label shows above the tab for one second.
 */
@Composable
fun PillNav(tabs: List<NavTab>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val c = LocalColors.current
    val view = LocalView.current
    val tabWidth = 64.dp
    val padding = 8.dp
    val tabWidthPx = with(LocalDensity.current) { tabWidth.toPx() }
    val rise = with(LocalDensity.current) { 4.dp.toPx() }

    var tipTab by remember { mutableIntStateOf(-1) }
    var tipLast by remember { mutableIntStateOf(0) }
    var tipTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(tipTick) {
        if (tipTick > 0) {
            delay(1000)
            tipTab = -1
        }
    }
    val position by animateFloatAsState(selected.toFloat(), springSpec(), label = "pillSlide")
    val tipAlpha by animateFloatAsState(if (tipTab >= 0) 1f else 0f, fadeSpec(200), label = "tipFade")

    Box(modifier.width(tabWidth * tabs.size + padding * 2).height(64.dp)) {
        // the label above the tab
        Box(
            Modifier
                .offset(x = padding + tabWidth * tipLast, y = (-40).dp)
                .width(tabWidth)
                .graphicsLayer { alpha = tipAlpha; translationY = (1f - tipAlpha) * rise },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                tabs[tipLast.coerceIn(0, tabs.size - 1)].label,
                color = if (c.dark) Color(0xFF111111) else Color.White,
                fontSize = 12.sp,
                maxLines = 1,
                modifier = Modifier
                    .wrapContentWidth(unbounded = true)
                    .background(c.ink, CircleShape)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
        // the pill
        Box(
            Modifier
                .matchParentSize()
                .shadow(8.dp, CircleShape, clip = false, ambientColor = Color(0x14000000), spotColor = Color(0x26000000))
                .background(c.card, CircleShape)
                .border(1.dp, c.line, CircleShape),
        )
        // the highlight that slides
        Box(
            Modifier
                .padding(start = padding, top = 8.dp)
                .size(tabWidth, 48.dp)
                .graphicsLayer { translationX = position * tabWidthPx }
                .background(c.pill, CircleShape),
        )
        Row(Modifier.padding(horizontal = padding)) {
            tabs.forEachIndexed { index, tab ->
                Box(Modifier.size(tabWidth, 64.dp), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier
                            .size(56.dp, 48.dp)
                            .clip(CircleShape)
                            .clickable {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                tipLast = index
                                tipTab = index
                                tipTick++
                                onSelect(index)
                            }
                            .semantics { contentDescription = tab.label },
                        contentAlignment = Alignment.Center,
                    ) { GlyphIcon(tab.glyph, if (index == selected) c.ink else c.soft) }
                }
            }
        }
    }
}
