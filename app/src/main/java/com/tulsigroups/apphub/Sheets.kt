package com.tulsigroups.apphub

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ---- The frame of every sheet: slides up with a drag handle, swipe down to close, a scrim behind

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppSheet(onDismiss: () -> Unit, content: @Composable ColumnScope.(close: () -> Unit) -> Unit) {
    val c = LocalColors.current
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val close: () -> Unit = { scope.launch { state.hide() }.invokeOnCompletion { onDismiss() } }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        containerColor = c.card,
        contentColor = c.ink,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        scrimColor = Color.Black.copy(alpha = 0.32f),
        dragHandle = { Box(Modifier.padding(vertical = 12.dp).size(36.dp, 4.dp).background(c.soft.copy(alpha = 0.4f), CircleShape)) },
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().navigationBarsPadding()
                .padding(horizontal = 20.dp).padding(bottom = 16.dp),
        ) { content(close) }
    }
}

@Composable
fun SheetTitle(text: String, subtitle: String? = null) {
    val c = LocalColors.current
    Column(Modifier.padding(bottom = 8.dp)) {
        Text(text, color = c.ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        if (subtitle != null) Text(subtitle, color = c.soft, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
fun SheetRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leading: (@Composable () -> Unit)? = null,
    selected: Boolean = false,
    danger: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
) {
    val c = LocalColors.current
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).heightIn(min = 52.dp).padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) { leading(); Spacer(Modifier.width(12.dp)) }
        Column(Modifier.weight(1f)) {
            Text(title, color = if (danger) Color(0xFFB3261E) else c.ink, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, color = c.soft, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (selected) GlyphIcon(Glyph.Check, c.gold)
        trailing?.invoke()
    }
}

/** A row of light pills, one chosen (gold outline of the chosen, never a green). */
@Composable
fun ChipRow(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val c = LocalColors.current
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEachIndexed { i, text ->
            val on = i == selected
            Box(
                Modifier.weight(1f).heightIn(min = 44.dp).clip(CircleShape)
                    .background(if (on) c.gold.copy(alpha = 0.2f) else c.pill)
                    .clickable { onSelect(i) }.padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) { Text(text, color = c.ink, fontSize = 13.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}

@Composable
fun GoldSwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
    val c = LocalColors.current
    Switch(
        checked = checked, onCheckedChange = onChange,
        colors = SwitchDefaults.colors(
            checkedThumbColor = Color.White, checkedTrackColor = c.gold, checkedBorderColor = c.gold,
            uncheckedThumbColor = c.soft, uncheckedTrackColor = c.pill, uncheckedBorderColor = c.line,
        ),
    )
}

@Composable
fun ConfirmDialog(title: String, confirm: String, danger: Boolean, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val c = LocalColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.card,
        shape = RoundedCornerShape(28.dp),
        title = { Text(title, color = c.ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold) },
        confirmButton = { Text(confirm, color = if (danger) Color(0xFFB3261E) else c.ink, fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(CircleShape).clickable { onConfirm(); onDismiss() }.padding(horizontal = 16.dp, vertical = 10.dp)) },
        dismissButton = { Text(stringResource(R.string.cancel), color = c.soft, modifier = Modifier.clip(CircleShape).clickable(onClick = onDismiss).padding(horizontal = 16.dp, vertical = 10.dp)) },
    )
}

fun cardTitle(context: Context, card: CardUi, manager: AppWidgetManager): String = when (card.type) {
    Shelf.GROUP -> Groups.get(card.value).title + " · " + context.getString(R.string.view_apps)
    Shelf.NOTES -> Groups.get(card.value).title + " · " + context.getString(R.string.view_notes)
    Shelf.NOTE -> card.value.trim().lines().firstOrNull().orEmpty().let { first ->
        if (first.isEmpty()) context.getString(R.string.card_note) else context.getString(R.string.card_note) + " · " + first
    }
    Shelf.CLOCK -> context.getString(R.string.card_clock)
    Shelf.STORAGE -> context.getString(R.string.card_storage)
    Shelf.STEPS -> context.getString(R.string.card_steps)
    Shelf.SHORTS -> context.getString(R.string.card_shorts)
    Shelf.WEATHER -> context.getString(R.string.card_weather)
    Shelf.SLOT -> context.getString(R.string.slot_title)
    Shelf.APP -> Apps.label(context, card.value)
    Shelf.WIDGET -> card.widgetId?.let { id ->
        try { manager.getAppWidgetInfo(id)?.loadLabel(context.packageManager) } catch (e: RuntimeException) { null }
    } ?: context.getString(R.string.widget_gone)
    else -> card.type
}

// ---- Add a card

@Composable
fun AddSheet(onDismiss: () -> Unit, onAdd: (type: String, value: String, size: Int) -> Unit, onOtherWidgets: () -> Unit, onMyWidgets: () -> Unit, onSections: () -> Unit) {
    AppSheet(onDismiss) { close ->
        SheetTitle(stringResource(R.string.shelf_add))
        SheetRow(stringResource(R.string.card_weather), subtitle = stringResource(R.string.card_weather_more), onClick = { close(); onAdd(Shelf.WEATHER, "", Shelf.HALF) })
        SheetRow(stringResource(R.string.card_shorts), subtitle = stringResource(R.string.card_shorts_more), onClick = { close(); onAdd(Shelf.SHORTS, "", Shelf.WIDE) })
        SheetRow(stringResource(R.string.my_widgets), subtitle = stringResource(R.string.my_widgets_more), onClick = { close(); onMyWidgets() })
        SheetRow(stringResource(R.string.other_widgets), subtitle = stringResource(R.string.other_widgets_more), onClick = { close(); onOtherWidgets() })
        SheetRow(stringResource(R.string.shelf_groups), subtitle = stringResource(R.string.shelf_groups_more), onClick = { close(); onSections() })
        SheetRow(stringResource(R.string.card_note), onClick = { close(); onAdd(Shelf.NOTE, "", Shelf.HALF) })
        SheetRow(stringResource(R.string.card_clock), onClick = { close(); onAdd(Shelf.CLOCK, "", Shelf.HALF) })
        SheetRow(stringResource(R.string.card_storage), onClick = { close(); onAdd(Shelf.STORAGE, "", Shelf.HALF) })
        SheetRow(stringResource(R.string.card_steps), onClick = { close(); onAdd(Shelf.STEPS, "", Shelf.HALF) })
        for (group in Groups.ALL) {
            SheetRow(group.title + " · " + stringResource(R.string.view_apps), onClick = { close(); onAdd(Shelf.GROUP, group.id, Shelf.HALF) })
            if (group.id != Groups.BANKING)
                SheetRow(group.title + " · " + stringResource(R.string.view_notes), onClick = { close(); onAdd(Shelf.NOTES, group.id, Shelf.WIDE) })
        }
    }
}

// ---- Options of one card

@Composable
fun OptionsSheet(
    card: CardUi,
    state: ShelfState,
    manager: AppWidgetManager,
    onDismiss: () -> Unit,
    onEditNote: () -> Unit,
    onPick: (String) -> Unit,
    onHideApp: () -> Unit,
    onRemove: () -> Unit,
) {
    val context = LocalContext.current
    AppSheet(onDismiss) { close ->
        SheetTitle(cardTitle(context, card, manager))
        if (card.type == Shelf.NOTE) {
            SheetRow(stringResource(R.string.card_edit), onClick = { close(); onEditNote() })
            if (card.value.isNotEmpty())
                SheetRow(stringResource(if (card.pinned) R.string.card_unpin else R.string.card_pin), onClick = { close(); state.togglePin(card.id) })
        }
        if (card.type != Shelf.WIDGET || true) {
            Text(stringResource(R.string.card_size), color = LocalColors.current.soft, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
            ChipRow(listOf(stringResource(R.string.half), stringResource(R.string.wide), stringResource(R.string.large)), card.size) { state.resize(card.id, it) }
        }
        if ((card.type == Shelf.GROUP || card.type == Shelf.NOTES) && card.value != Groups.BANKING) {
            Text(stringResource(R.string.card_view), color = LocalColors.current.soft, fontSize = 13.sp)
            ChipRow(listOf(stringResource(R.string.view_apps), stringResource(R.string.view_notes)), if (card.type == Shelf.GROUP) 0 else 1) {
                state.switchView(card.id, if (it == 0) Shelf.GROUP else Shelf.NOTES)
            }
        }
        if (card.type == Shelf.GROUP || card.type == Shelf.NOTES)
            SheetRow(stringResource(if (card.value == Groups.FREQUENT) R.string.frequent_pin else R.string.card_apps), onClick = { close(); onPick(card.value) })
        if (card.type == Shelf.GROUP && card.value == Groups.FREQUENT) {
            SheetRow(stringResource(R.string.frequent_hide), onClick = { close(); onHideApp() })
            if (Usage.hidden(context).isNotEmpty())
                SheetRow(stringResource(R.string.frequent_show), onClick = { close(); Usage.showAll(context); state.reload() })
        }
        SheetRow(stringResource(R.string.shelf_hide), leading = { GlyphIcon(Glyph.EyeOff, LocalColors.current.soft) }, onClick = { close(); state.setHidden(card.id, true) })
        SheetRow(stringResource(R.string.card_remove), danger = true, onClick = { close(); onRemove() })
    }
}

// ---- Write or change a note

@Composable
fun NoteSheet(card: CardUi, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    val c = LocalColors.current
    var field by remember { mutableStateOf(TextFieldValue(card.value, TextRange(card.value.length))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AppSheet(onDismiss) { close ->
        SheetTitle(stringResource(R.string.card_note))
        TextField(
            value = field, onValueChange = { field = it },
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
            placeholder = { Text(stringResource(R.string.note_write), color = c.soft) },
            minLines = 4, maxLines = 10,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            shape = RoundedCornerShape(20.dp),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = c.pill, unfocusedContainerColor = c.pill, focusedTextColor = c.ink, unfocusedTextColor = c.ink,
                cursorColor = c.gold, focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
            ),
        )
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            val list = Notes.isChecklist(field.text)
            Box(
                Modifier.weight(1f).heightIn(min = 48.dp).clip(CircleShape).background(c.pill).clickable {
                    val text = if (list) Notes.toPlain(field.text) else Notes.toChecklist(field.text)
                    field = TextFieldValue(text, TextRange(text.length))
                },
                contentAlignment = Alignment.Center,
            ) { Text(stringResource(if (list) R.string.note_plain else R.string.note_checklist), color = c.ink, fontSize = 14.sp) }
            Box(
                Modifier.weight(1f).heightIn(min = 48.dp).clip(CircleShape).background(c.gold).clickable { onSave(field.text); close() },
                contentAlignment = Alignment.Center,
            ) { Text(stringResource(R.string.save), color = Color(0xFF111111), fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
        }
    }
}

// ---- Show, hide and order the cards

@Composable
fun SectionsSheet(state: ShelfState, manager: AppWidgetManager, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val c = LocalColors.current
    AppSheet(onDismiss) { close ->
        SheetTitle(stringResource(R.string.shelf_groups), stringResource(R.string.shelf_groups_more))
        val cards = state.cards.toList()
        cards.forEachIndexed { i, card ->
            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    cardTitle(context, card, manager), color = if (card.hidden) c.soft else c.ink, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(start = 4.dp),
                )
                RoundIconButton(Glyph.Up, stringResource(R.string.move_up), { if (i > 0) { state.moveBy(card.id, -1) } }, active = i > 0)
                RoundIconButton(Glyph.Down, stringResource(R.string.move_down), { if (i < cards.size - 1) { state.moveBy(card.id, 1) } }, active = i < cards.size - 1)
                RoundIconButton(if (card.hidden) Glyph.EyeOff else Glyph.Eye, stringResource(if (card.hidden) R.string.shelf_show else R.string.shelf_hide), { state.setHidden(card.id, !card.hidden) }, active = !card.hidden)
            }
        }
        Spacer(Modifier.height(8.dp))
        SheetRow(stringResource(R.string.finish), onClick = close, selected = false)
    }
}

// ---- Choose the apps of a group

@Composable
fun PickerSheet(group: String, onDismiss: () -> Unit, onAddWidget: () -> Unit) {
    val context = LocalContext.current
    val c = LocalColors.current
    val scope = rememberCoroutineScope()
    val groupInfo = Groups.get(group)
    var query by remember { mutableStateOf("") }
    val all by produceState<List<Apps.App>?>(null) {
        val first = withContext(Dispatchers.IO) { AppCache.cached(context) }
        if (first.isNotEmpty()) value = first
        value = AppCache.refresh(context)
    }
    var picked by remember { mutableStateOf<List<String>?>(null) }
    LaunchedEffect(group) { picked = withContext(Dispatchers.IO) { Apps.chosen(context, group) } }

    fun keep(list: List<String>) {
        picked = list
        scope.launch(Dispatchers.IO) { Apps.save(context, group, list) }
    }

    AppSheet(onDismiss) { close ->
        SheetTitle(groupInfo.title, if (group == Groups.FREQUENT) stringResource(R.string.frequent_empty) else null)
        SheetRow(stringResource(R.string.add_widget), onClick = { close(); onAddWidget() }, leading = { GlyphIcon(Glyph.Plus, c.ink) })
        TextField(
            value = query, onValueChange = { query = it }, singleLine = true,
            placeholder = { Text(stringResource(R.string.search), color = c.soft) },
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), shape = RoundedCornerShape(20.dp),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = c.pill, unfocusedContainerColor = c.pill, focusedTextColor = c.ink, unfocusedTextColor = c.ink,
                cursorColor = c.gold, focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
            ),
        )
        val list = all
        val ticks = picked
        if (list == null || ticks == null) {
            repeat(5) { Box(Modifier.fillMaxWidth().padding(vertical = 6.dp).height(40.dp).clip(RoundedCornerShape(12.dp)).skeleton()) }
        } else {
            val word = query.trim().lowercase()
            val byId = list.associateBy { it.component.flattenToString() }
            val rows = remember(list, ticks, word) {
                val first = ticks.mapNotNull { byId[it] }
                val rest = list.filter { it.component.flattenToString() !in ticks }
                (first + rest).filter { word.isEmpty() || it.label.lowercase().contains(word) }
            }
            // a list this long scrolls inside the sheet
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                items(rows, key = { it.component.flattenToString() }) { app ->
                    val id = app.component.flattenToString()
                    val on = id in ticks
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { keep(if (on) ticks - id else ticks + id) }.padding(vertical = 6.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AppIcon(app.component.packageName, app.component, 36.dp)
                        Text(app.label, color = c.ink, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = 12.dp))
                        if (on) {
                            val at = ticks.indexOf(id)
                            if (at > 0) RoundIconButton(Glyph.Up, stringResource(R.string.move_up), { keep(ticks.toMutableList().also { it.removeAt(at); it.add(at - 1, id) }) }, active = true)
                            Box(Modifier.size(28.dp).background(c.gold, CircleShape), contentAlignment = Alignment.Center) { GlyphIcon(Glyph.Check, Color(0xFF111111), size = 18.dp) }
                        } else {
                            Box(Modifier.size(28.dp).background(c.pill, CircleShape))
                        }
                    }
                }
            }
        }
    }
}

// ---- Add a widget of this app to the Home screen

@Composable
fun WidgetSetupSheet(group: String, onDismiss: () -> Unit, onAdd: (view: String, sizeIndex: Int) -> Unit) {
    val context = LocalContext.current
    var view by remember { mutableStateOf(Groups.VIEWS.indexOf(Groups.usualView(group)).coerceAtLeast(0)) }
    var size by remember { mutableStateOf(Store.lastSizeIndex(context)) }
    val c = LocalColors.current
    AppSheet(onDismiss) { close ->
        SheetTitle(stringResource(R.string.add_widget), Groups.get(group).title)
        Text(stringResource(R.string.view), color = c.soft, fontSize = 13.sp)
        ChipRow(listOf(stringResource(R.string.view_mix), stringResource(R.string.view_apps), stringResource(R.string.view_notes)), view) { view = it }
        Text(stringResource(R.string.size), color = c.soft, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
        ChipRow(listOf(stringResource(R.string.size_small), stringResource(R.string.size_medium), stringResource(R.string.size_large), stringResource(R.string.size_full)), size) { size = it }
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(CircleShape).background(c.gold).clickable { close(); onAdd(Groups.VIEWS[view], size) },
            contentAlignment = Alignment.Center,
        ) { Text(stringResource(R.string.add_widget), color = Color(0xFF111111), fontWeight = FontWeight.SemiBold, fontSize = 16.sp) }
    }
}

// ---- The goal of steps

@Composable
fun GoalSheet(onDismiss: () -> Unit, onChanged: () -> Unit) {
    val context = LocalContext.current
    var goal by remember { mutableStateOf(Steps.goal(context)) }
    AppSheet(onDismiss) { close ->
        SheetTitle(stringResource(R.string.s_goal))
        for (option in Steps.GOALS) {
            SheetRow(stringResource(R.string.steps_goal_choice, Steps.format(option)), selected = option == goal, onClick = {
                goal = option
                Steps.setGoal(context, option)
                onChanged()
                close()
            })
        }
    }
}

// ---- An app found by search: open it, or keep it in "My apps"

@Composable
fun AppMenuSheet(component: ComponentName, onDismiss: () -> Unit, onOpen: () -> Unit, onPinChanged: (Boolean) -> Unit, onMakeCard: () -> Unit) {
    val context = LocalContext.current
    val label = rememberLabel(component.packageName)
    val pinned by produceState(false, component) { value = withContext(Dispatchers.IO) { Apps.picked(context, Groups.MY).contains(component.flattenToString()) } }
    AppSheet(onDismiss) { close ->
        SheetTitle(label)
        SheetRow(stringResource(R.string.app_open), onClick = { close(); onOpen() })
        SheetRow(stringResource(if (pinned) R.string.app_unpin else R.string.app_pin), selected = pinned, onClick = { close(); onPinChanged(!pinned) })
        SheetRow(stringResource(R.string.app_make_card), subtitle = stringResource(R.string.app_make_card_more), onClick = { close(); onMakeCard() })
    }
}

// ---- Widgets of other apps: first the app, then its widget

@Composable
fun OtherWidgetsSheet(manager: AppWidgetManager, onDismiss: () -> Unit, onBind: (AppWidgetProviderInfo) -> Unit, weather: Boolean = false) {
    val context = LocalContext.current
    val apps by produceState<Map<String, List<AppWidgetProviderInfo>>?>(null) {
        value = withContext(Dispatchers.IO) {
            val found = java.util.TreeMap<String, MutableList<AppWidgetProviderInfo>>(String.CASE_INSENSITIVE_ORDER)
            for (info in manager.installedProviders) {
                if (info.provider.packageName == context.packageName) continue
                found.getOrPut(Apps.label(context, info.provider.packageName)) { ArrayList() }.add(info)
            }
            found
        }
    }
    var open by remember { mutableStateOf<String?>(null) }
    // The weather needs the internet, which App Hub never has: it shows the weather widget that the phone already has.
    val flat = remember(apps, weather) {
        if (!weather) emptyList() else apps.orEmpty().values.flatten().filter {
            (it.provider.packageName + " " + it.loadLabel(context.packageManager)).contains("weather", ignoreCase = true)
        }
    }
    AppSheet(onDismiss) { close ->
        val list = apps
        val chosen = open
        if (weather && list != null && flat.isNotEmpty()) {
            SheetTitle(stringResource(R.string.card_weather), stringResource(R.string.card_weather_more))
            for (info in flat) {
                SheetRow(info.loadLabel(context.packageManager), leading = { AppIcon(info.provider.packageName, null, 36.dp) }, onClick = { close(); onBind(info) })
            }
        } else if (chosen == null) {
            if (weather && list != null) Text(stringResource(R.string.weather_none), color = LocalColors.current.soft, fontSize = 13.sp, modifier = Modifier.padding(bottom = 8.dp))
            SheetTitle(stringResource(R.string.other_widgets), stringResource(R.string.other_widgets_more))
            if (list == null) repeat(5) { Box(Modifier.fillMaxWidth().padding(vertical = 6.dp).height(40.dp).clip(RoundedCornerShape(12.dp)).skeleton()) }
            else for ((label, widgets) in list) {
                SheetRow(label, subtitle = stringResource(R.string.widget_count, widgets.size), onClick = { open = label },
                    leading = { AppIcon(widgets[0].provider.packageName, null, 36.dp) })
            }
        } else {
            SheetTitle(chosen)
            for (info in list?.get(chosen).orEmpty()) {
                SheetRow(info.loadLabel(context.packageManager), onClick = { close(); onBind(info) })
            }
        }
    }
}

/** The apps that Frequent suggests, so that one tap hides one. Pinned apps stay: unpin them in "Pin apps". */
@Composable
fun HideAppSheet(onDismiss: () -> Unit, onHidden: () -> Unit) {
    val context = LocalContext.current
    val items by produceState<List<ComponentName>?>(null) {
        value = withContext(Dispatchers.IO) {
            val pinned = Apps.pinned(context, Groups.FREQUENT).mapNotNull { ComponentName.unflattenFromString(it)?.packageName }.toSet()
            Apps.picked(context, Groups.FREQUENT).mapNotNull { ComponentName.unflattenFromString(it) }.filter { it.packageName !in pinned }
        }
    }
    AppSheet(onDismiss) { close ->
        SheetTitle(stringResource(R.string.frequent_hide))
        val list = items
        if (list != null && list.isEmpty()) Text(stringResource(R.string.frequent_hide_none), color = LocalColors.current.soft, modifier = Modifier.padding(vertical = 12.dp))
        for (component in list.orEmpty()) {
            val label = rememberLabel(component.packageName)
            SheetRow(label, leading = { AppIcon(component.packageName, component, 36.dp) }, onClick = { close(); Usage.hide(context, component.packageName); onHidden() })
        }
    }
}
