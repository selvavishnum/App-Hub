package com.tulsigroups.apphub

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.os.Environment
import android.os.StatFs
import android.text.format.DateFormat
import android.text.format.DateUtils
import android.text.format.Formatter
import android.view.View
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
private fun CardTitle(text: String, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val c = LocalColors.current
    Text(
        text, color = c.ink, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 4.dp),
    )
}

/** A label read off the screen thread. */
@Composable
fun rememberLabel(packageName: String): String {
    val context = LocalContext.current
    val label by produceState("", packageName) { value = withContext(Dispatchers.IO) { Apps.label(context, packageName) } }
    return label
}

// ---- Apps of a group

@Composable
fun GroupCard(
    card: CardUi,
    apps: List<ComponentName>?,
    counts: Map<String, Int>,
    showNames: Boolean,
    iconSize: Dp,
    onOpen: (ComponentName) -> Unit,
    onPick: () -> Unit,
) {
    val c = LocalColors.current
    val auto = card.value == Groups.FREQUENT
    Column(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
        CardTitle(Groups.get(card.value).title, onClick = onPick)
        when {
            apps == null -> Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                repeat(if (card.size == Shelf.HALF) 2 else 4) { Box(Modifier.size(iconSize).clip(RoundedCornerShape(iconSize * 0.28f)).skeleton()) }
            }
            apps.isEmpty() -> Box(Modifier.fillMaxSize().then(if (auto) Modifier else Modifier.clickable(onClick = onPick)), contentAlignment = Alignment.Center) {
                Text(stringResource(if (auto) R.string.frequent_empty else R.string.no_apps), color = c.soft, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(12.dp))
            }
            else -> LazyVerticalGrid(
                columns = GridCells.Fixed(if (card.size == Shelf.HALF) 2 else 4),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 6.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(apps, key = { it.flattenToString() }) { component ->
                    val label = rememberLabel(component.packageName)
                    val count = counts[component.packageName] ?: 0
                    Column(
                        Modifier.clip(RoundedCornerShape(14.dp)).clickable { onOpen(component) }.padding(vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        // A box of a fixed size, a little wider and higher than the icon: the badge sits on the corner INSIDE it,
                        // so the cell never cuts it.
                        Box(Modifier.size(width = iconSize + 14.dp, height = iconSize + 7.dp)) {
                            AppIcon(component.packageName, component, iconSize, Modifier.align(Alignment.BottomCenter))
                            if (count > 0) CountBadge(count, Modifier.align(Alignment.TopEnd))
                        }
                        if (showNames) Text(label, color = c.ink, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp, start = 2.dp, end = 2.dp))
                    }
                }
            }
        }
    }
}

// ---- Notifications of a group

private fun noteTime(context: Context, time: Long): String =
    if (DateUtils.isToday(time)) DateFormat.getTimeFormat(context).format(Date(time))
    else DateUtils.formatDateTime(context, time, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_ALL)

@Composable
fun NotesCard(card: CardUi, tick: Int, onPick: () -> Unit, onOpenNote: (NotifyService.Note) -> Unit, onAllow: () -> Unit, onAppInfo: () -> Unit) {
    val c = LocalColors.current
    val context = LocalContext.current
    val notes = remember(tick, card.value) { NotifyService.notes(context, card.value) }
    val allowed = remember(tick) { Apps.canReadNotifications(context) }
    val hidden = !Look.on(context, Look.TEXTS)
    Column(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
        CardTitle(Groups.get(card.value).title + if (notes.isEmpty()) "" else " · " + notes.size, onClick = onPick)
        if (notes.isEmpty()) {
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                if (allowed) {
                    GlyphIcon(Glyph.Note, c.soft.copy(alpha = 0.35f), size = 40.dp)
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.no_notifications), color = c.soft, fontSize = 13.sp, textAlign = TextAlign.Center)
                } else {
                    Text(stringResource(R.string.allow_notifications), color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center,
                        modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onAllow).padding(12.dp))
                    Text(stringResource(R.string.notify_restricted_more), color = c.soft, fontSize = 12.sp, textAlign = TextAlign.Center,
                        modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onAppInfo).padding(horizontal = 12.dp, vertical = 4.dp))
                }
            }
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 12.dp)) {
                items(notes.take(40), key = { it.key }) { note ->
                    val label = rememberLabel(note.packageName)
                    val bank = hidden || Groups.isBank(note.packageName, label)
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { onOpenNote(note) }.padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AppIcon(note.packageName, null, 28.dp)
                        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (note.important) Box(Modifier.padding(end = 6.dp).size(7.dp).background(c.gold, androidx.compose.foundation.shape.CircleShape))
                                Text(if (bank || note.title.isEmpty()) label else note.title, color = c.ink, fontSize = 14.sp, fontWeight = if (note.important) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text(if (bank) stringResource(R.string.bank_hidden) else note.text, color = c.soft, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text(noteTime(context, note.time), color = c.soft, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

// ---- A note of the person

@Composable
fun NoteCard(card: CardUi, onEdit: () -> Unit, onToggle: (Int) -> Unit) {
    val c = LocalColors.current
    val lines = remember(card.value) { card.value.split("\n") }
    Column(Modifier.fillMaxSize().clickable(onClick = onEdit).padding(16.dp)) {
        CardTitle(stringResource(if (card.pinned) R.string.pinned_note else R.string.card_note))
        Spacer(Modifier.height(2.dp))
        when {
            card.value.isEmpty() -> Text(stringResource(R.string.note_hint), color = c.soft, fontSize = 15.sp)
            Notes.isChecklist(card.value) -> {
                val room = if (card.size == Shelf.LARGE) 14 else 5
                var shown = 0
                lines.forEachIndexed { i, line ->
                    val todo = line.matches(Regex("^\\[[ xX]\\]( .*)?$"))
                    if (shown >= room || (!todo && line.isBlank())) return@forEachIndexed
                    shown++
                    val done = todo && line[1] != ' '
                    val text = if (todo) (if (done) "\u2611 " else "\u2610 ") + (if (line.length > 4) line.substring(4) else "") else line
                    Text(
                        text, color = if (done) c.soft else c.ink, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        textDecoration = if (done) androidx.compose.ui.text.style.TextDecoration.LineThrough else null,
                        modifier = Modifier.fillMaxWidth().then(if (todo) Modifier.clip(RoundedCornerShape(8.dp)).clickable { onToggle(i) } else Modifier).padding(vertical = 3.dp),
                    )
                }
            }
            else -> Text(card.value, color = c.ink, fontSize = 15.sp, maxLines = if (card.size == Shelf.LARGE) 14 else 5, overflow = TextOverflow.Ellipsis)
        }
    }
}

// ---- Clock and storage

@Composable
fun ClockCard(card: CardUi, onClick: () -> Unit) {
    val c = LocalColors.current
    val context = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(60_000 - now % 60_000 + 50) // wakes once a minute, only while the shelf is on the screen
        }
    }
    val date = remember(now) { SimpleDateFormat("EEE, d MMM", Locale.getDefault()).format(Date(now)) }
    if (card.size == Shelf.HALF) {
        // A small card is a round clock face, like the clock widgets of the phone makers.
        val measurer = rememberTextMeasurer()
        val cal = remember(now) { java.util.Calendar.getInstance().apply { timeInMillis = now } }
        val minute = cal.get(java.util.Calendar.MINUTE)
        val hour = cal.get(java.util.Calendar.HOUR) + minute / 60f
        Box(Modifier.fillMaxSize().clickable(onClick = onClick).padding(12.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val r = size.minDimension / 2f
                val mid = Offset(size.width / 2f, size.height / 2f)
                for (i in 0 until 60) {
                    val big = i % 5 == 0
                    val a = Math.toRadians(i * 6.0)
                    val from = r * (if (big) 0.86f else 0.92f)
                    drawLine(
                        if (big) c.ink else c.soft.copy(alpha = 0.5f),
                        Offset(mid.x + (Math.sin(a) * from).toFloat(), mid.y - (Math.cos(a) * from).toFloat()),
                        Offset(mid.x + (Math.sin(a) * r * 0.99f).toFloat(), mid.y - (Math.cos(a) * r * 0.99f).toFloat()),
                        strokeWidth = if (big) 2.2.dp.toPx() else 1.dp.toPx(), cap = StrokeCap.Round,
                    )
                }
                val style = TextStyle(color = c.ink, fontSize = (r * 0.2f).toSp(), fontWeight = FontWeight.Medium)
                for (n in intArrayOf(12, 3, 6, 9)) {
                    val a = Math.toRadians(n % 12 * 30.0)
                    val laid = measurer.measure(n.toString(), style)
                    drawText(laid, topLeft = Offset(
                        mid.x + (Math.sin(a) * r * 0.68f).toFloat() - laid.size.width / 2f,
                        mid.y - (Math.cos(a) * r * 0.68f).toFloat() - laid.size.height / 2f,
                    ))
                }
                fun hand(turn: Float, length: Float, width: Float, color: Color) {
                    val a = Math.toRadians(turn * 360.0)
                    drawLine(color, mid, Offset(mid.x + (Math.sin(a) * r * length).toFloat(), mid.y - (Math.cos(a) * r * length).toFloat()), strokeWidth = width, cap = StrokeCap.Round)
                }
                hand(hour / 12f, 0.5f, 5.dp.toPx(), c.ink)
                hand(minute / 60f, 0.74f, 3.5.dp.toPx(), c.ink)
                drawCircle(c.gold, 5.dp.toPx(), mid)
            }
        }
    } else {
        val time = remember(now) { SimpleDateFormat(if (DateFormat.is24HourFormat(context)) "H:mm" else "h:mm", Locale.getDefault()).format(Date(now)) }
        Column(Modifier.fillMaxSize().clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(time, color = c.ink, fontSize = 64.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(date, color = c.soft, fontSize = 15.sp)
        }
    }
}

@Composable
fun StorageCard(tick: Int, onClick: () -> Unit) {
    val c = LocalColors.current
    val context = LocalContext.current
    val disk by produceState<Pair<Long, Long>?>(null, tick) {
        value = withContext(Dispatchers.IO) {
            try {
                val stat = StatFs(Environment.getDataDirectory().path)
                stat.totalBytes to stat.availableBytes
            } catch (e: RuntimeException) {
                null // the disk cannot be read now: nothing is better than a wrong number
            }
        }
    }
    Column(Modifier.fillMaxSize().clickable(onClick = onClick).padding(16.dp)) {
        CardTitle(stringResource(R.string.card_storage))
        val d = disk
        if (d == null) {
            Box(Modifier.padding(top = 8.dp).size(96.dp, 28.dp).clip(RoundedCornerShape(8.dp)).skeleton())
        } else {
            Text(Formatter.formatShortFileSize(context, d.second), color = c.ink, fontSize = 26.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(stringResource(R.string.storage_free), color = c.soft, fontSize = 13.sp)
            Spacer(Modifier.weight(1f))
            Text(Formatter.formatShortFileSize(context, d.first - d.second) + " / " + Formatter.formatShortFileSize(context, d.first), color = c.soft, fontSize = 12.sp, maxLines = 1, modifier = Modifier.padding(bottom = 6.dp))
            Bar(if (d.first > 0) (d.first - d.second).toFloat() / d.first else 0f)
        }
    }
}

/** A bar that fills by scale (transform only). */
@Composable
fun Bar(fraction: Float, modifier: Modifier = Modifier) {
    val c = LocalColors.current
    val shown by animateFloatAsState(fraction.coerceIn(0f, 1f), fadeSpec(350), label = "bar")
    Box(modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(c.pill)) {
        Box(Modifier.fillMaxSize().graphicsLayer { scaleX = shown; transformOrigin = TransformOrigin(0f, 0.5f) }.background(c.gold))
    }
}

// ---- Steps

@Composable
fun StepsCard(card: CardUi, tick: Int, denied: Boolean, onAsk: () -> Unit, onGoal: () -> Unit) {
    val c = LocalColors.current
    val context = LocalContext.current
    val status = remember(tick) { Steps.status(context) }
    Column(Modifier.fillMaxSize().padding(if (card.size == Shelf.HALF && status != Steps.NEEDS_PERMISSION && status != Steps.NO_SENSOR) 10.dp else 16.dp)) {
        if (card.size != Shelf.HALF || status == Steps.NEEDS_PERMISSION || status == Steps.NO_SENSOR) CardTitle(stringResource(R.string.card_steps))
        when (status) {
            Steps.NO_SENSOR -> Text(stringResource(R.string.steps_none), color = c.soft, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
            Steps.NEEDS_PERMISSION -> Text(
                stringResource(if (denied) R.string.steps_denied else R.string.steps_allow), color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onAsk).padding(vertical = 8.dp),
            )
            else -> {
                val today = remember(tick) { Steps.today(context) }
                val goal = remember(tick) { Steps.goal(context) }
                val percent = remember(tick) { Steps.percent(context) }
                if (card.size == Shelf.HALF) {
                    StepsRing(today, goal, onGoal)
                    return@Column
                }
                Column(Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)).clickable(onClick = onGoal)) {
                    Text(Steps.format(today), color = c.ink, fontSize = if (card.size == Shelf.HALF) 28.sp else 40.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text(stringResource(R.string.steps_of, Steps.format(goal), percent), color = c.soft, fontSize = 13.sp, maxLines = 1)
                    Spacer(Modifier.height(10.dp))
                    Bar(today.toFloat() / goal)
                    if (card.size == Shelf.LARGE) {
                        Spacer(Modifier.height(12.dp))
                        WeekBars(remember(tick) { Steps.week(context) }, goal, Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

/** The small Steps card: a gold ring that fills toward the goal, the count and an estimated distance inside it. */
@Composable
fun StepsRing(today: Int, goal: Int, onClick: () -> Unit) {
    val c = LocalColors.current
    val sweep by animateFloatAsState((today.toFloat() / goal.coerceAtLeast(1)).coerceIn(0f, 1f), fadeSpec(350), label = "ring")
    // an average stride of 0.72 m: a guess, so it is shown with "about"
    val km = today * 0.00072
    Box(Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().padding(2.dp)) {
            val stroke = 10.dp.toPx()
            val side = size.minDimension - stroke
            val topLeft = Offset((size.width - side) / 2f, (size.height - side) / 2f)
            drawArc(c.pill, 135f, 270f, false, topLeft, Size(side, side), style = Stroke(stroke, cap = StrokeCap.Round))
            if (sweep > 0f) drawArc(c.gold, 135f, 270f * sweep, false, topLeft, Size(side, side), style = Stroke(stroke, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            GlyphIcon(Glyph.Steps, c.gold, size = 22.dp)
            Text(Steps.format(today), color = c.ink, fontSize = 26.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text("\u2248 " + String.format(Locale.getDefault(), "%.1f km", km), color = c.soft, fontSize = 12.sp, maxLines = 1)
        }
    }
}

/** The last seven days, today on the right. Each bar grows by scale from the bottom. */
@Composable
fun WeekBars(week: IntArray, goal: Int, modifier: Modifier = Modifier) {
    val c = LocalColors.current
    val top = maxOf(goal, week.maxOrNull() ?: 0).coerceAtLeast(1)
    Row(modifier.fillMaxWidth().height(56.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
        week.forEachIndexed { i, value ->
            val ratio by animateFloatAsState((value.toFloat() / top).coerceIn(0.04f, 1f), fadeSpec(350), label = "day$i")
            Box(Modifier.weight(1f).fillMaxHeight()) {
                Box(
                    Modifier.fillMaxSize()
                        .graphicsLayer { scaleY = ratio; transformOrigin = TransformOrigin(0.5f, 1f) }
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (i == week.size - 1) c.gold else c.gold.copy(alpha = 0.4f)),
                )
            }
        }
    }
}

// ---- A widget of another app

@Composable
fun HostedWidget(card: CardUi, host: AppWidgetHost, manager: AppWidgetManager) {
    val c = LocalColors.current
    val context = LocalContext.current
    val id = card.widgetId
    val info = remember(id) { if (id == null) null else try { manager.getAppWidgetInfo(id) } catch (e: RuntimeException) { null } }
    val view = remember(id, info) {
        if (id == null || info == null) null else try {
            host.createView(context, id, info).also { hostView ->
                // the widget picks its layout by the room that it is told
                hostView.addOnLayoutChangeListener { _: View, l: Int, t: Int, r: Int, b: Int, ol: Int, ot: Int, or: Int, ob: Int ->
                    if (r - l != or - ol || b - t != ob - ot) {
                        val density = context.resources.displayMetrics.density
                        val w = Math.round((r - l) / density)
                        val h = Math.round((b - t) / density)
                        hostView.post { hostView.updateAppWidgetSize(null, w, h, w, h) }
                    }
                }
            }
        } catch (e: RuntimeException) {
            null
        }
    }
    if (view == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.widget_gone), color = c.soft, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(12.dp))
        }
    } else {
        AndroidView(factory = { view }, modifier = Modifier.fillMaxSize())
    }
}

// ---- Reels and Shorts

/**
 * Two keys that open the Reels page of Instagram and the Shorts page of YouTube inside their own apps.
 * A widget or a card cannot play a video of another app, and App Hub has no internet permission, so it opens the app on that page.
 */
@Composable
fun ShortsCard(onOpen: (pkg: String, link: String) -> Unit) {
    val c = LocalColors.current
    Column(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 14.dp)) {
        CardTitle(stringResource(R.string.card_shorts))
        Row(Modifier.fillMaxSize().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            for ((pkg, name, link) in listOf(
                Triple("com.instagram.android", "Reels", "https://www.instagram.com/reels/"),
                Triple("com.google.android.youtube", "Shorts", "https://www.youtube.com/shorts/"),
            )) {
                Column(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(20.dp)).background(c.pill).clickable { onOpen(pkg, link) },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    AppIcon(pkg, null, 44.dp)
                    Text(name, color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
    }
}

// ---- A card made of any app

/**
 * A widget that App Hub makes for an app that has none: its icon, how many new notifications it has, the latest one
 * (the important one first), and a tap that opens the app. An app's own data cannot be read by another app,
 * so notifications are all that can be shown.
 */
@Composable
fun AppCard(card: CardUi, tick: Int, onOpen: (ComponentName) -> Unit, onOpenNote: (NotifyService.Note) -> Unit) {
    val c = LocalColors.current
    val context = LocalContext.current
    val pkg = card.value
    val label = rememberLabel(pkg)
    val component = remember(pkg) { context.packageManager.getLaunchIntentForPackage(pkg)?.component }
    val notes = remember(tick, pkg) { NotifyService.ofPackage(context, pkg) }
    val hide = !Look.on(context, Look.TEXTS) || Groups.isBank(pkg, label)
    Column(Modifier.fillMaxSize().clickable { component?.let(onOpen) }.padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(width = 62.dp, height = 56.dp)) {
                AppIcon(pkg, component, 48.dp, Modifier.align(Alignment.BottomStart))
                if (notes.isNotEmpty()) CountBadge(notes.size, Modifier.align(Alignment.TopEnd))
            }
            Column(Modifier.padding(start = 6.dp)) {
                Text(label, color = c.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (component == null) Text(stringResource(R.string.app_card_gone), color = c.soft, fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(10.dp))
        val latest = notes.firstOrNull()
        if (latest == null) {
            Text(stringResource(R.string.app_card_none), color = c.soft, fontSize = 13.sp)
        } else {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.pill).clickable { onOpenNote(latest) }.padding(12.dp)) {
                Text(if (hide || latest.title.isEmpty()) label else latest.title, color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (hide) stringResource(R.string.bank_hidden) else latest.text, color = c.soft, fontSize = 13.sp, maxLines = if (card.size == Shelf.HALF) 2 else 3, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

// ---- A place kept for a widget of another app

/** Shows which widget goes here. A tap asks Android for the "allow" of that app, and the widget takes this place. */
@Composable
fun SlotCard(card: CardUi, manager: AppWidgetManager, onBind: (android.appwidget.AppWidgetProviderInfo) -> Unit) {
    val c = LocalColors.current
    val context = LocalContext.current
    val info = remember(card.value) { try { manager.installedProviders.firstOrNull { it.provider.flattenToString() == card.value } } catch (e: RuntimeException) { null } }
    Column(
        Modifier.fillMaxSize().clickable(enabled = info != null) { info?.let(onBind) }.padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        if (info == null) {
            Text(stringResource(R.string.slot_gone), color = c.soft, fontSize = 13.sp, textAlign = TextAlign.Center)
        } else {
            AppIcon(info.provider.packageName, null, 44.dp)
            Text(info.loadLabel(context.packageManager).toString(), color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
            Text(stringResource(R.string.slot_tap), color = c.gold, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
        }
    }
}
