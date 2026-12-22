package com.tulsigroups.apphub

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** The weather of the chosen city. Tap it to choose another city. */
@Composable
fun WeatherCard(card: CardUi, tick: Int, onSetCity: () -> Unit) {
    val c = LocalColors.current
    val context = LocalContext.current
    val place = remember(card.value) { Weather.Place.parse(card.value) }
    if (place == null) {
        Column(Modifier.fillMaxSize().clickable(onClick = onSetCity).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            WeatherGlyph("partly", 44.dp)
            Text(stringResource(R.string.weather_choose), color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 8.dp))
        }
        return
    }
    var offline by remember(place) { mutableStateOf(false) }
    val now by produceState<Weather.Now?>(null, place, tick) {
        val cached = withContext(Dispatchers.IO) { Weather.cached(context, place) }
        if (cached != null) value = cached
        if (cached == null || Weather.stale(cached)) {
            val fresh = withContext(Dispatchers.IO) { Weather.refresh(context, place) }
            if (fresh != null) { value = fresh; offline = false } else offline = true
        }
    }
    Column(Modifier.fillMaxSize().clickable(onClick = onSetCity).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(place.name, color = c.soft, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        }
        val w = now
        if (w == null) {
            Box(Modifier.padding(top = 10.dp).size(96.dp, 36.dp).clip(RoundedCornerShape(10.dp)).skeleton())
            if (offline) Text(stringResource(R.string.weather_offline), color = c.soft, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${w.temp.roundToInt()}\u00B0", color = c.ink, fontSize = if (card.size == Shelf.HALF) 40.sp else 52.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1f))
                WeatherGlyph(Weather.kind(w.code), 44.dp)
            }
            Text(Weather.describe(w.code), color = c.ink, fontSize = 14.sp, maxLines = 1)
            Text("H ${w.high.roundToInt()}\u00B0  \u00B7  L ${w.low.roundToInt()}\u00B0", color = c.soft, fontSize = 13.sp, maxLines = 1)
        }
    }
}

/** Sun, cloud, rain, snow, fog and storm, drawn with a few shapes. */
@Composable
fun WeatherGlyph(kind: String, size: Dp) {
    val c = LocalColors.current
    val cloud = Color(0xFFC4C7CD)
    Canvas(Modifier.size(size)) {
        val s = this.size.minDimension
        fun sun(center: Offset, r: Float) {
            drawCircle(c.gold, r, center)
            for (i in 0 until 8) {
                val a = Math.toRadians(i * 45.0)
                drawLine(c.gold, Offset(center.x + (Math.cos(a) * r * 1.45f).toFloat(), center.y + (Math.sin(a) * r * 1.45f).toFloat()),
                    Offset(center.x + (Math.cos(a) * r * 1.8f).toFloat(), center.y + (Math.sin(a) * r * 1.8f).toFloat()), strokeWidth = s * 0.05f, cap = StrokeCap.Round)
            }
        }
        fun cloud(left: Float, top: Float, w: Float) {
            val h = w * 0.55f
            drawCircle(cloud, h * 0.42f, Offset(left + w * 0.3f, top + h * 0.55f))
            drawCircle(cloud, h * 0.55f, Offset(left + w * 0.55f, top + h * 0.4f))
            drawCircle(cloud, h * 0.38f, Offset(left + w * 0.78f, top + h * 0.62f))
            drawRoundRect(cloud, Offset(left + w * 0.15f, top + h * 0.55f), Size(w * 0.7f, h * 0.45f), CornerRadius(h * 0.22f))
        }
        when (kind) {
            "sun" -> sun(Offset(s / 2, s / 2), s * 0.2f)
            "partly" -> { sun(Offset(s * 0.36f, s * 0.36f), s * 0.15f); cloud(s * 0.18f, s * 0.34f, s * 0.78f) }
            "fog" -> { cloud(s * 0.1f, s * 0.12f, s * 0.8f); for (i in 0..1) drawLine(cloud, Offset(s * 0.2f, s * (0.68f + i * 0.14f)), Offset(s * 0.8f, s * (0.68f + i * 0.14f)), s * 0.05f, StrokeCap.Round) }
            "rain" -> { cloud(s * 0.1f, s * 0.1f, s * 0.8f); for (i in 0..2) drawLine(c.gold, Offset(s * (0.32f + i * 0.17f), s * 0.68f), Offset(s * (0.27f + i * 0.17f), s * 0.88f), s * 0.05f, StrokeCap.Round) }
            "snow" -> { cloud(s * 0.1f, s * 0.1f, s * 0.8f); for (i in 0..2) drawCircle(c.gold, s * 0.035f, Offset(s * (0.3f + i * 0.2f), s * (0.74f + (i % 2) * 0.1f))) }
            "storm" -> { cloud(s * 0.1f, s * 0.1f, s * 0.8f); drawLine(c.gold, Offset(s * 0.55f, s * 0.62f), Offset(s * 0.42f, s * 0.8f), s * 0.06f, StrokeCap.Round); drawLine(c.gold, Offset(s * 0.42f, s * 0.8f), Offset(s * 0.56f, s * 0.8f), s * 0.06f, StrokeCap.Round); drawLine(c.gold, Offset(s * 0.56f, s * 0.8f), Offset(s * 0.45f, s * 0.95f), s * 0.06f, StrokeCap.Round) }
            else -> cloud(s * 0.1f, s * 0.2f, s * 0.8f)
        }
    }
}

/** Choose the city. Only the typed name is sent, to Open-Meteo, and nothing else. */
@Composable
fun CitySheet(onDismiss: () -> Unit, onPick: (Weather.Place) -> Unit) {
    val c = LocalColors.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Weather.Place>?>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var searched by remember { mutableStateOf(false) }
    fun search() {
        if (busy) return
        busy = true
        scope.launch {
            results = withContext(Dispatchers.IO) { Weather.search(query) }
            searched = true
            busy = false
        }
    }
    AppSheet(onDismiss) { close ->
        SheetTitle(stringResource(R.string.card_weather), stringResource(R.string.weather_credit))
        TextField(
            value = query, onValueChange = { query = it }, singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(stringResource(R.string.weather_hint), color = c.soft) },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { search() }),
            shape = RoundedCornerShape(20.dp),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = c.pill, unfocusedContainerColor = c.pill, focusedTextColor = c.ink, unfocusedTextColor = c.ink,
                cursorColor = c.gold, focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
            ),
        )
        Box(
            Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 48.dp).clip(CircleShape).background(c.gold).clickable { search() },
            contentAlignment = Alignment.Center,
        ) { Text(stringResource(if (busy) R.string.weather_searching else R.string.weather_search), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium) }
        val list = results
        if (searched && list == null) Text(stringResource(R.string.weather_offline), color = c.soft, modifier = Modifier.padding(top = 12.dp))
        else if (searched && list != null && list.isEmpty()) Text(stringResource(R.string.weather_none_found), color = c.soft, modifier = Modifier.padding(top = 12.dp))
        for (place in list.orEmpty()) {
            SheetRow(place.name, subtitle = place.region.ifEmpty { null }, onClick = { close(); onPick(place) })
        }
    }
}

