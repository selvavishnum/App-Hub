package com.tulsigroups.apphub

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One of the owner's usual widgets: its key, the apps that may own it, a word of its name, and its size on the shelf. */
private class Usual(val key: String, val packages: List<String>, val hint: String?, val size: Int)

private val AMAZON = listOf("in.amazon.mShop.android.shopping", "com.amazon.mShop.android.shopping")

/** In the order of the owner's own shelf (screenshots of 23 Dec 2026). They are widgets of those apps: App Hub only hosts them. */
private val USUAL = listOf(
    Usual("screentime", listOf("com.google.android.apps.wellbeing"), null, Shelf.HALF),
    Usual("agenda", listOf("com.google.android.calendar"), "agenda|schedule", Shelf.HALF),
    Usual("music", listOf("com.amazon.mp3"), null, Shelf.WIDE),
    Usual("deals", AMAZON, "deal", Shelf.LARGE),
    Usual("month", listOf("com.google.android.calendar"), "month", Shelf.LARGE),
    Usual("gemini", listOf("com.google.android.apps.bard"), null, Shelf.LARGE),
    Usual("contacts", listOf("com.google.android.contacts"), null, Shelf.HALF),
    Usual("amazon2", AMAZON, "shortcut|icon|search", Shelf.HALF),
    Usual("gmail", listOf("com.google.android.gm"), null, Shelf.LARGE),
    Usual("photos", listOf("com.google.android.apps.photos"), null, Shelf.WIDE),
    Usual("search", listOf("com.google.android.googlequicksearchbox"), "search", Shelf.WIDE),
)

/** The widget of this phone for each usual key (a key is left out when the phone has no such widget). Call off the screen thread. */
private fun usualPicks(context: Context, manager: AppWidgetManager): Map<String, AppWidgetProviderInfo> {
    val installed = try { manager.installedProviders } catch (e: RuntimeException) { emptyList() }
    val pm = context.packageManager
    val used = HashSet<String>()
    val picks = LinkedHashMap<String, AppWidgetProviderInfo>()
    for (one in USUAL) {
        val own = installed.filter { it.provider.packageName in one.packages }.sortedBy { it.loadLabel(pm).lowercase() }
            .filter { it.provider.flattenToString() !in used }
        if (own.isEmpty()) continue
        val pick = (if (one.hint == null) null else own.firstOrNull { Regex(one.hint).containsMatchIn(it.loadLabel(pm).lowercase()) }) ?: own.first()
        used.add(pick.provider.flattenToString())
        picks[one.key] = pick
    }
    return picks
}

/** The usual widgets that this phone has. Call off the screen thread. */
fun usualWidgets(context: Context, manager: AppWidgetManager): List<AppWidgetProviderInfo> = usualPicks(context, manager).values.toList()

/** For the first shelf (Java): the provider of a usual widget on this phone, or null. */
fun usualProvider(context: Context, key: String): String? = usualPicks(context, AppWidgetManager.getInstance(context))[key]?.provider?.flattenToString()

/** For the first shelf (Java): the size that the owner gave this widget on his own shelf. */
fun usualSize(key: String): Int = USUAL.firstOrNull { it.key == key }?.size ?: Shelf.HALF

@Composable
fun MyWidgetsSheet(manager: AppWidgetManager, onDismiss: () -> Unit, onAdd: (List<AppWidgetProviderInfo>) -> Unit) {
    val c = LocalColors.current
    val context = LocalContext.current
    val found by produceState<List<AppWidgetProviderInfo>?>(null) { value = withContext(Dispatchers.IO) { usualWidgets(context, manager) } }
    var off by remember { mutableStateOf(setOf<String>()) }
    AppSheet(onDismiss) { close ->
        SheetTitle(stringResource(R.string.my_widgets), stringResource(R.string.my_widgets_more))
        val list = found
        if (list == null) repeat(4) { Box(Modifier.fillMaxWidth().padding(vertical = 6.dp).height(40.dp).clip(RoundedCornerShape(12.dp)).skeleton()) }
        else if (list.isEmpty()) Text(stringResource(R.string.my_widgets_none), color = c.soft, modifier = Modifier.padding(vertical = 12.dp))
        else {
            for (info in list) {
                val key = info.provider.flattenToString()
                SheetRow(
                    info.loadLabel(context.packageManager).toString(), subtitle = Apps.label(context, info.provider.packageName),
                    selected = key !in off, onClick = { off = if (key in off) off - key else off + key },
                    leading = { AppIcon(info.provider.packageName, null, 36.dp) },
                )
            }
            val chosen = list.filter { it.provider.flattenToString() !in off }
            Box(
                Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 48.dp).clip(CircleShape)
                    .background(if (chosen.isEmpty()) c.pill else c.gold)
                    .clickable(enabled = chosen.isNotEmpty()) { close(); onAdd(chosen) },
                contentAlignment = Alignment.Center,
            ) { Text(stringResource(R.string.my_widgets_add, chosen.size), color = if (chosen.isEmpty()) c.soft else Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium) }
        }
    }
}
