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

/**
 * The widgets that the owner uses on the shelf: screen time, calendar (agenda and month), music, shopping deals, Gemini,
 * Gmail, Photos, Google search and contacts. App, and a word of the widget's name when the app has many.
 * They are the widgets of those apps, run by those apps: App Hub only hosts them. Android asks the person once for each app.
 */
private val USUAL = listOf(
    "com.google.android.apps.wellbeing" to null,
    "com.google.android.calendar" to "agenda|schedule",
    "com.google.android.calendar" to "month",
    "com.amazon.mp3" to null,
    "in.amazon.mShop.android.shopping" to null,
    "com.amazon.mShop.android.shopping" to null,
    "com.google.android.apps.bard" to null,
    "com.google.android.gm" to null,
    "com.google.android.apps.photos" to null,
    "com.google.android.googlequicksearchbox" to "search",
    "com.google.android.contacts" to null,
)

/** The usual widgets that this phone has, one per entry of the list above. Call off the screen thread. */
fun usualWidgets(context: Context, manager: AppWidgetManager): List<AppWidgetProviderInfo> {
    val installed = try { manager.installedProviders } catch (e: RuntimeException) { emptyList() }
    val chosen = LinkedHashMap<String, AppWidgetProviderInfo>()
    for ((pkg, hint) in USUAL) {
        val own = installed.filter { it.provider.packageName == pkg }.sortedBy { it.loadLabel(context.packageManager).lowercase() }
        if (own.isEmpty()) continue
        val pick = (if (hint == null) null else own.firstOrNull { Regex(hint).containsMatchIn(it.loadLabel(context.packageManager).lowercase()) }) ?: own.first()
        chosen.putIfAbsent(pick.provider.flattenToString(), pick)
    }
    return chosen.values.toList()
}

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
