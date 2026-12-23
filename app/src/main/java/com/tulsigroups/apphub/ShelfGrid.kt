package com.tulsigroups.apphub

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChangeIgnoreConsumed
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.hypot

/** The place of each card in two columns: {row, column}. A half card takes the first gap, so no hole stays. */
fun places(sizes: List<Int>): List<IntArray> {
    val result = ArrayList<IntArray>()
    val taken = ArrayList<BooleanArray>()
    for (size in sizes) {
        val high = if (size == Shelf.LARGE) 2 else 1
        var row = 0
        var place: IntArray? = null
        while (place == null) {
            while (taken.size < row + high) taken.add(BooleanArray(2))
            if (size == Shelf.HALF) {
                val here = taken[row]
                if (!here[0]) place = intArrayOf(row, 0) else if (!here[1]) place = intArrayOf(row, 1)
                if (place != null) here[place[1]] = true
            } else {
                var free = true
                for (r in row until row + high) free = free && !taken[r][0] && !taken[r][1]
                if (free) {
                    for (r in row until row + high) { taken[r][0] = true; taken[r][1] = true }
                    place = intArrayOf(row, 0)
                }
            }
            row++
        }
        result.add(place)
    }
    return result
}

/** The finger that holds a card: where the card was, and how far the finger went. Read inside layers, not in composition. */
class GridDrag {
    var id by mutableLongStateOf(-1L)
    var originX by mutableFloatStateOf(0f)
    var originY by mutableFloatStateOf(0f)
    var grabX = 0f
    var grabY = 0f
    var dx by mutableFloatStateOf(0f)
    var dy by mutableFloatStateOf(0f)
    var scrollAtStart = 0
    var moved = false
    var lastHit = -1L
}

/** Waits for a hold on the card. It looks before the card's own content, so a widget of another app cannot hide it. */
private suspend fun PointerInputScope.detectHoldDrag(onHold: (Offset) -> Unit, onDrag: (Offset) -> Unit, onEnd: () -> Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val slop = viewConfiguration.touchSlop
        val ended = withTimeoutOrNull<Boolean>(viewConfiguration.longPressTimeoutMillis) {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id }
                if (change == null || !change.pressed || (change.position - down.position).getDistance() > slop) return@withTimeoutOrNull true
            }
            @Suppress("UNREACHABLE_CODE") false
        }
        if (ended != null) return@awaitEachGesture // a tap or a scroll: not a hold
        onHold(down.position)
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            // The move is read BEFORE the change is consumed: positionChange() answers zero for a consumed change,
            // which made every drag a drag of nothing (a held card never moved and opened its options on release).
            val delta = change.positionChangeIgnoreConsumed()
            change.consume() // what lies under the finger must not take this
            if (!change.pressed) break
            onDrag(delta)
        }
        onEnd()
    }
}

/**
 * The shelf: cards in 2 columns, sizes 1x1, 2x1 and 2x2. A hold lifts a card (a gentle 1.05 and a tick). Drag it to move it,
 * or onto the Remove zone. A hold with no move opens the options of the card. Cards move only by translation.
 */
@Composable
fun ShelfGrid(
    cards: List<CardUi>,
    scroll: ScrollState,
    viewport: () -> Rect?,
    removeZone: () -> Rect?,
    onReorder: (id: Long, target: CardUi) -> Unit,
    onOptions: (CardUi) -> Unit,
    onRemove: (CardUi) -> Unit,
    onDragEnd: () -> Unit,
    onDragging: (Boolean) -> Unit,
    onOverRemove: (Boolean) -> Unit,
    playIntro: Boolean,
    content: @Composable (CardUi) -> Unit,
) {
    val c = LocalColors.current
    val density = LocalDensity.current
    val view = LocalView.current
    val drag = remember { GridDrag() }
    var gridCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val widthPx = with(density) { maxWidth.toPx() }
        val gapPx = with(density) { 12.dp.toPx() }
        val halfPx = (widthPx - gapPx) / 2f
        val slots = remember(cards.map { it.size }) { places(cards.map { it.size }) }
        val rows = slots.indices.maxOfOrNull { i -> slots[i][0] + if (cards[i].size == Shelf.LARGE) 2 else 1 } ?: 0
        val heightPx = if (rows == 0) 0f else rows * (halfPx + gapPx) - gapPx
        val latestCards by rememberUpdatedState(cards)
        val latestSlots by rememberUpdatedState(slots)
        val latestRemove by rememberUpdatedState(removeZone)
        val latestViewport by rememberUpdatedState(viewport)

        fun cardW(card: CardUi) = if (card.size == Shelf.HALF) halfPx else widthPx
        fun cardH(card: CardUi) = if (card.size == Shelf.LARGE) halfPx * 2 + gapPx else halfPx
        fun slotX(i: Int) = latestSlots[i][1] * (halfPx + gapPx)
        fun slotY(i: Int) = latestSlots[i][0] * (halfPx + gapPx)
        fun fingerInGrid() = Offset(
            drag.originX + drag.dx + drag.grabX,
            drag.originY + drag.dy + drag.grabY + (scroll.value - drag.scrollAtStart),
        )

        // every frame while a card is held: scroll near the edges, find the card under the finger, check the Remove zone
        LaunchedEffect(drag.id) {
            if (drag.id < 0) return@LaunchedEffect
            while (isActive) {
                delay(16)
                val me = latestCards.indexOfFirst { it.id == drag.id }
                val grid = gridCoords
                if (me < 0 || grid == null || !grid.isAttached) continue
                val finger = fingerInGrid()
                val fingerRoot = grid.localToRoot(finger)
                latestViewport()?.let { area ->
                    val limit = with(density) { 96.dp.toPx() }
                    val step = with(density) { 14.dp.toPx() }
                    if (fingerRoot.y < area.top + limit) scroll.scrollBy(-step)
                    else if (fingerRoot.y > area.bottom - limit) scroll.scrollBy(step)
                }
                onOverRemove(latestRemove()?.contains(fingerRoot) == true)
                var hit = -1L
                for (j in latestCards.indices) {
                    if (j == me) continue
                    val x = slotX(j)
                    val y = slotY(j)
                    if (finger.x >= x && finger.x < x + cardW(latestCards[j]) && finger.y >= y && finger.y < y + cardH(latestCards[j])) {
                        hit = latestCards[j].id
                        break
                    }
                }
                // once per card, or two cards of unlike size would swap to and fro under the finger
                if (hit >= 0 && hit != drag.lastHit) {
                    drag.lastHit = hit
                    latestCards.firstOrNull { it.id == hit }?.let { onReorder(drag.id, it) }
                }
            }
        }

        Box(
            Modifier
                .fillMaxWidth()
                .height(with(density) { heightPx.toDp() })
                .onGloballyPositioned { gridCoords = it },
        ) {
            cards.forEachIndexed { index, card ->
                key(card.id) {
                    val held = drag.id == card.id
                    val sx = slotX(index)
                    val sy = slotY(index)
                    val ax = remember { Animatable(sx) }
                    val ay = remember { Animatable(sy) }
                    val spring = springSpec<Float>()
                    val scale by animateFloatAsState(if (held) 1.05f else 1f, springSpec(), label = "lift")
                    // at rest the card glides to its place; held, it follows the finger
                    LaunchedEffect(sx, sy, held) {
                        if (!held) {
                            launch { ax.animateTo(sx, spring) }
                            ay.animateTo(sy, spring)
                        }
                    }
                    LaunchedEffect(held) {
                        while (held && isActive) {
                            ax.snapTo(drag.originX + drag.dx)
                            ay.snapTo(drag.originY + drag.dy + (scroll.value - drag.scrollAtStart))
                            delay(8)
                        }
                    }
                    val shape = RoundedCornerShape(28.dp)
                    Box(
                        Modifier
                            .size(with(density) { cardW(card).toDp() }, with(density) { cardH(card).toDp() })
                            .zIndex(if (held) 2f else 0f)
                            .graphicsLayer {
                                translationX = ax.value
                                translationY = ay.value
                                scaleX = scale
                                scaleY = scale
                            }
                            .riseIn(index, playIntro)
                            .pointerInput(card.id) {
                                detectHoldDrag(
                                    onHold = { grab ->
                                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                        drag.originX = ax.value
                                        drag.originY = ay.value
                                        drag.grabX = grab.x
                                        drag.grabY = grab.y
                                        drag.dx = 0f
                                        drag.dy = 0f
                                        drag.scrollAtStart = scroll.value
                                        drag.moved = false
                                        drag.lastHit = -1L
                                        drag.id = card.id
                                        onDragging(true)
                                    },
                                    onDrag = { delta ->
                                        drag.dx += delta.x
                                        drag.dy += delta.y
                                        if (hypot(drag.dx, drag.dy) > with(density) { 16.dp.toPx() }) drag.moved = true
                                    },
                                    onEnd = {
                                        val me = latestCards.firstOrNull { it.id == drag.id }
                                        val zone = latestRemove()
                                        val grid = gridCoords
                                        val fingerRoot = if (grid != null && grid.isAttached) grid.localToRoot(fingerInGrid()) else null
                                        val moved = drag.moved
                                        drag.id = -1L
                                        onDragging(false)
                                        onOverRemove(false)
                                        when {
                                            me != null && moved && zone != null && fingerRoot != null && zone.contains(fingerRoot) -> onRemove(me)
                                            me != null && !moved -> onOptions(me)
                                            else -> onDragEnd()
                                        }
                                    },
                                )
                            }
                            .softCard(c, shape)
                            .clip(shape),
                    ) { content(card) }
                }
            }
        }
    }
}
