package com.tulsigroups.apphub

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** What the screens may ask the activity to do. */
class Actions(
    val manager: AppWidgetManager,
    val host: AppWidgetHost,
    val openApp: (ComponentName) -> Unit,
    val openNote: (NotifyService.Note) -> Unit,
    val askSteps: () -> Unit,
    val stepsDenied: () -> Boolean,
    val bindWidget: (AppWidgetProviderInfo) -> Unit,
    val addWidgetToHome: (group: String, view: String, sizeIndex: Int) -> Unit,
    val setDark: (Boolean) -> Unit,
    val toast: (Int) -> Unit,
    val bindMany: (List<AppWidgetProviderInfo>) -> Unit = {},
)

/** Something that Android (or a widget) asked the shelf to open. */
class Command(val name: String, val group: String? = null)

sealed interface Sheet {
    data object Menu : Sheet
    data object Add : Sheet
    data object Sections : Sheet
    data object Goal : Sheet
    data object OtherWidgets : Sheet
    data object MyWidgets : Sheet
    data class City(val id: Long) : Sheet
    data object HideApp : Sheet
    data class Options(val id: Long) : Sheet
    data class NoteEdit(val id: Long) : Sheet
    data class Picker(val group: String) : Sheet
    data class WidgetSetup(val group: String) : Sheet
    data class AppMenu(val component: ComponentName) : Sheet
}

private val SheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppRoot(state: ShelfState, actions: Actions, command: State<Command?>, onCommandDone: () -> Unit) {
    val c = LocalColors.current
    val context = LocalContext.current
    val reduced = LocalReducedMotion.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var menuOpen by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf<Sheet?>(null) }
    var confirmRemove by remember { mutableStateOf<CardUi?>(null) }
    var confirmReset by remember { mutableStateOf(false) }
    var intro by rememberSaveable { mutableStateOf(true) }
    LaunchedEffect(state.ready) { if (state.ready) { delay(900); intro = false } }
    // Once, on a new shelf: offer the usual widgets, if this phone has any of them.
    LaunchedEffect(state.ready) {
        if (!state.ready || state.cards.any { it.type == Shelf.WIDGET }) return@LaunchedEffect
        val prefs = context.getSharedPreferences("shelf", android.content.Context.MODE_PRIVATE)
        if (prefs.getBoolean("widgets_offered", false)) return@LaunchedEffect
        prefs.edit().putBoolean("widgets_offered", true).apply()
        val any = withContext(Dispatchers.IO) { usualWidgets(context, actions.manager).isNotEmpty() }
        if (any) { delay(1200); if (sheet == null) sheet = Sheet.MyWidgets }
    }

    val tabs = listOf(
        NavTab(Glyph.Home, stringResource(R.string.nav_home)),
        NavTab(Glyph.Groups, stringResource(R.string.nav_groups)),
        NavTab(Glyph.Steps, stringResource(R.string.nav_steps)),
        NavTab(Glyph.Settings, stringResource(R.string.nav_settings)),
    )

    // what a widget, the tile or Settings asked
    val cmd = command.value
    LaunchedEffect(cmd) {
        if (cmd != null) {
            when (cmd.name) {
                ShelfActivity.STEPS -> { tab = 2; if (Steps.status(context) == Steps.NEEDS_PERMISSION) actions.askSteps() }
                ShelfActivity.GROUPS -> { tab = 1; cmd.group?.let { sheet = Sheet.Picker(it) } }
                ShelfActivity.ADD -> sheet = Sheet.Add
                ShelfActivity.SECTIONS, ShelfActivity.ARRANGE -> sheet = Sheet.Sections
            }
            onCommandDone()
        }
    }

    BackHandler(enabled = searching || tab != 0) {
        if (searching) { searching = false; query = "" } else tab = 0
    }

    fun addCard(type: String, value: String, size: Int) {
        val id = state.add(type, value, size)
        tab = 0
        if (type == Shelf.NOTE) sheet = Sheet.NoteEdit(id) // a new note opens its editor at once
    }

    Box(Modifier.fillMaxSize().background(c.bg)) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            TopBar(
                title = tabs[tab].label, searching = searching, query = query, onQuery = { query = it },
                onMenu = { sheet = Sheet.Menu },
                onSearch = { if (searching) { searching = false; query = "" } else searching = true },
                menuOpen = menuOpen, onMenuOpen = { menuOpen = it },
                onAdd = { sheet = Sheet.Add }, onSections = { sheet = Sheet.Sections }, onReset = { confirmReset = true },
            )
            Box(
                Modifier.weight(1f).fillMaxWidth().clip(SheetShape).background(c.sheet).border(1.dp, c.line, SheetShape),
            ) {
                if (searching && query.isNotBlank()) {
                    SearchResults(query, actions, onMenu = { sheet = Sheet.AppMenu(it) })
                } else {
                    val slide = with(LocalDensity.current) { 24.dp.roundToPx() }
                    AnimatedContent(
                        targetState = tab,
                        transitionSpec = {
                            if (reduced) EnterTransition.None togetherWith ExitTransition.None
                            else {
                                val dir = if (targetState > initialState) 1 else -1 // back reverses it
                                (slideInHorizontally(tween(250, easing = FastOutSlowInEasing)) { dir * slide } + fadeIn(tween(250, easing = FastOutSlowInEasing))) togetherWith
                                    fadeOut(tween(150, easing = FastOutSlowInEasing))
                            }
                        },
                        label = "tabs",
                    ) { t ->
                        when (t) {
                            0 -> HomeScreen(state, actions, intro, onOptions = { sheet = Sheet.Options(it.id) }, onRemove = { if (it.type == Shelf.NOTE && it.value.isNotEmpty()) confirmRemove = it else state.remove(it.id) }, onAdd = { sheet = Sheet.Add }, onPick = { sheet = Sheet.Picker(it) }, onEditNote = { sheet = Sheet.NoteEdit(it) }, onGoal = { sheet = Sheet.Goal }, onCity = { sheet = Sheet.City(it) })
                            1 -> GroupsScreen(state, intro, onPick = { sheet = Sheet.Picker(it) })
                            2 -> StepsScreen(state, actions, onGoal = { sheet = Sheet.Goal })
                            else -> SettingsScreen(state, actions, onGoal = { sheet = Sheet.Goal }, onSections = { sheet = Sheet.Sections }, onAdd = { sheet = Sheet.Add }, onReset = { confirmReset = true })
                        }
                    }
                }
            }
        }
    }

    // ---- sheets and questions
    when (val s = sheet) {
        null -> {}
        Sheet.Menu -> AppSheet({ if (sheet == s) sheet = null }) { close ->
            SheetTitle(stringResource(R.string.app_name))
            SheetRow(stringResource(R.string.shelf_add), leading = { GlyphIcon(Glyph.Plus, c.ink) }, onClick = { close(); sheet = Sheet.Add })
            SheetRow(stringResource(R.string.shelf_groups), subtitle = stringResource(R.string.shelf_groups_more), leading = { GlyphIcon(Glyph.Eye, c.ink) }, onClick = { close(); sheet = Sheet.Sections })
            if (tab != 0) SheetRow(stringResource(R.string.nav_home), leading = { GlyphIcon(Glyph.Home, c.ink) }, onClick = { close(); tab = 0 })
            SheetRow(stringResource(R.string.nav_groups), leading = { GlyphIcon(Glyph.Groups, c.ink) }, onClick = { close(); tab = 1 })
            SheetRow(stringResource(R.string.nav_steps), leading = { GlyphIcon(Glyph.Steps, c.ink) }, onClick = { close(); tab = 2 })
            SheetRow(stringResource(R.string.nav_settings), leading = { GlyphIcon(Glyph.Settings, c.ink) }, onClick = { close(); tab = 3 })
        }
        Sheet.Add -> AddSheet({ if (sheet == s) sheet = null }, onAdd = ::addCard, onOtherWidgets = { sheet = Sheet.OtherWidgets }, onMyWidgets = { sheet = Sheet.MyWidgets }, onSections = { sheet = Sheet.Sections })
        Sheet.Sections -> SectionsSheet(state, actions.manager) { if (sheet == s) sheet = null }
        Sheet.Goal -> GoalSheet({ if (sheet == s) sheet = null }) { state.stepTick++ }
        Sheet.MyWidgets -> MyWidgetsSheet(actions.manager, { if (sheet == s) sheet = null }, onAdd = actions.bindMany)
        Sheet.OtherWidgets -> OtherWidgetsSheet(actions.manager, { if (sheet == s) sheet = null }, onBind = actions.bindWidget)
        is Sheet.City -> CitySheet({ if (sheet == s) sheet = null }) { place -> state.setValue(s.id, place.pack()) }
        Sheet.HideApp -> HideAppSheet({ if (sheet == s) sheet = null }) { state.reload() }
        is Sheet.Options -> state.card(s.id)?.let { card ->
            OptionsSheet(
                card, state, actions.manager, { if (sheet == s) sheet = null },
                onEditNote = { sheet = Sheet.NoteEdit(card.id) },
                onPick = { sheet = Sheet.Picker(it) },
                onHideApp = { sheet = Sheet.HideApp },
                onRemove = { if (card.type == Shelf.NOTE && card.value.isNotEmpty()) confirmRemove = card else state.remove(card.id) },
            )
        } ?: run { if (sheet == s) sheet = null }
        is Sheet.NoteEdit -> state.card(s.id)?.let { card -> NoteSheet(card, { if (sheet == s) sheet = null }) { state.editNote(card.id, it) } } ?: run { if (sheet == s) sheet = null }
        is Sheet.Picker -> PickerSheet(s.group, { if (sheet == s) sheet = null }, onAddWidget = { sheet = Sheet.WidgetSetup(s.group) })
        is Sheet.WidgetSetup -> WidgetSetupSheet(s.group, { if (sheet == s) sheet = null }) { view, size -> actions.addWidgetToHome(s.group, view, size) }
        is Sheet.AppMenu -> AppMenuSheet(s.component, { if (sheet == s) sheet = null }, onOpen = { actions.openApp(s.component) }, onPinChanged = { pin -> pinApp(context, state, s.component, pin) },
            onMakeCard = { tab = 0; state.add(Shelf.APP, s.component.packageName, Shelf.WIDE) })
    }
    confirmRemove?.let { card -> ConfirmDialog(stringResource(R.string.note_ask), stringResource(R.string.card_remove), true, { state.remove(card.id) }, { confirmRemove = null }) }
    if (confirmReset) ConfirmDialog(stringResource(R.string.s_reset_ask), stringResource(R.string.s_reset_yes), true, { state.reset() }, { confirmReset = false })
}

/** The favourites are the apps of "My apps". Pinning makes sure that its card stands on the shelf. */
private fun pinApp(context: android.content.Context, state: ShelfState, component: ComponentName, pin: Boolean) {
    val id = component.flattenToString()
    // off the screen thread: the list of the group is read from the phone the first time
    Thread {
        val ids = Apps.picked(context, Groups.MY)
        if (pin && !ids.contains(id)) ids.add(id) else if (!pin) ids.remove(id)
        Apps.save(context, Groups.MY, ids)
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            if (pin) {
                val mine = state.cards.firstOrNull { c -> c.type == Shelf.GROUP && c.value == Groups.MY }
                if (mine == null) state.add(Shelf.GROUP, Groups.MY, Shelf.WIDE) else if (mine.hidden) state.setHidden(mine.id, false)
            }
            state.reload()
        }
    }.start()
}

// ---- The bar at the top: round buttons on light pills, no toolbar

@Composable
private fun TopBar(
    title: String, searching: Boolean, query: String, onQuery: (String) -> Unit,
    onMenu: () -> Unit, onSearch: () -> Unit, menuOpen: Boolean, onMenuOpen: (Boolean) -> Unit,
    onAdd: () -> Unit, onSections: () -> Unit, onReset: () -> Unit,
) {
    val c = LocalColors.current
    val focus = remember { FocusRequester() }
    LaunchedEffect(searching) { if (searching) focus.requestFocus() }
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        RoundIconButton(Glyph.Menu, stringResource(R.string.menu), onMenu, background = c.pill, active = true)
        Box(Modifier.weight(1f).padding(horizontal = 12.dp).heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
            Crossfade(searching, animationSpec = fadeSpec(200), label = "titleOrSearch") { on ->
                if (on) {
                    TextField(
                        value = query, onValueChange = onQuery, singleLine = true,
                        placeholder = { Text(stringResource(R.string.search), color = c.soft) },
                        modifier = Modifier.fillMaxWidth().focusRequester(focus), shape = CircleShape,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = c.pill, unfocusedContainerColor = c.pill, focusedTextColor = c.ink, unfocusedTextColor = c.ink,
                            cursorColor = c.gold, focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                        ),
                    )
                } else {
                    Text(title, color = c.ink, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
        Row(Modifier.background(c.pill, CircleShape)) {
            RoundIconButton(if (searching) Glyph.Close else Glyph.Search, stringResource(if (searching) R.string.close else R.string.search), onSearch, active = true)
            Box {
                RoundIconButton(Glyph.More, stringResource(R.string.more), { onMenuOpen(true) }, active = true)
                DropdownMenu(expanded = menuOpen, onDismissRequest = { onMenuOpen(false) }, containerColor = c.card, shape = RoundedCornerShape(20.dp)) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.shelf_add), color = c.ink) }, onClick = { onMenuOpen(false); onAdd() })
                    DropdownMenuItem(text = { Text(stringResource(R.string.shelf_groups), color = c.ink) }, onClick = { onMenuOpen(false); onSections() })
                    DropdownMenuItem(text = { Text(stringResource(R.string.s_reset), color = Color(0xFFB3261E)) }, onClick = { onMenuOpen(false); onReset() })
                }
            }
        }
    }
}

// ---- Home: the shelf

@Composable
private fun HomeScreen(
    state: ShelfState, actions: Actions, intro: Boolean,
    onOptions: (CardUi) -> Unit, onRemove: (CardUi) -> Unit, onAdd: () -> Unit,
    onPick: (String) -> Unit, onEditNote: (Long) -> Unit, onGoal: () -> Unit, onCity: (Long) -> Unit,
) {
    val c = LocalColors.current
    val context = LocalContext.current
    val scroll = rememberScrollState()
    var dragging by remember { mutableStateOf(false) }
    var overRemove by remember { mutableStateOf(false) }
    var viewport by remember { mutableStateOf<Rect?>(null) }
    var zone by remember { mutableStateOf<Rect?>(null) }
    val visible = state.cards.filter { !it.hidden }
    val zoneAlpha by animateFloatAsState(if (dragging) 1f else 0f, fadeSpec(200), label = "zone")
    val zoneRise = with(LocalDensity.current) { 24.dp.toPx() }
    val showNames = Look.on(context, Look.NAMES)
    val iconSize = Look.ICONS[Look.step(context, Look.ICON)].dp
    val badges = Look.on(context, Look.BADGES)
    val tick = state.notifTick + state.resumeTick + state.stepTick

    Box(Modifier.fillMaxSize().onGloballyPositioned { viewport = it.boundsInRoot() }) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 32.dp)) {
            when {
                !state.ready -> repeat(2) {
                    Row(Modifier.padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        repeat(2) { Box(Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(28.dp)).skeleton()) }
                    }
                }
                visible.isEmpty() -> EmptyState(Glyph.Groups, stringResource(R.string.empty_shelf))
                else -> ShelfGrid(
                    cards = visible, scroll = scroll, viewport = { viewport }, removeZone = { zone },
                    onReorder = { id, target -> state.moveTo(id, state.cards.indexOfFirst { it.id == target.id }, persist = false) },
                    onOptions = onOptions, onRemove = onRemove, onDragEnd = { state.save() },
                    onDragging = { dragging = it }, onOverRemove = { overRemove = it }, playIntro = intro,
                ) { card ->
                    when (card.type) {
                        Shelf.GROUP -> GroupCard(
                            card, state.groupApps[card.value],
                            remember(tick, card.value, badges) { if (badges) NotifyService.counts(context, card.value) else emptyMap() },
                            showNames, iconSize, onOpen = actions.openApp, onPick = { onPick(card.value) },
                        )
                        Shelf.NOTES -> NotesCard(card, tick, onPick = { onPick(card.value) }, onOpenNote = actions.openNote,
                            onAllow = { if (!Apps.openAccess(context)) actions.toast(R.string.not_installed) }, onAppInfo = { Apps.openAppInfo(context) })
                        Shelf.NOTE -> NoteCard(card, onEdit = { onEditNote(card.id) }, onToggle = { state.toggleLine(card.id, it) })
                        Shelf.CLOCK -> ClockCard(card, onClick = { try { context.startActivity(Intent("android.intent.action.SHOW_ALARMS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: RuntimeException) { actions.toast(R.string.not_installed) } })
                        Shelf.STORAGE -> StorageCard(state.resumeTick, onClick = { try { context.startActivity(Intent(android.provider.Settings.ACTION_INTERNAL_STORAGE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: RuntimeException) { actions.toast(R.string.not_installed) } })
                        Shelf.STEPS -> StepsCard(card, tick, actions.stepsDenied(), onAsk = actions.askSteps, onGoal = onGoal)
                        Shelf.SLOT -> SlotCard(card, actions.manager, onBind = actions.bindWidget)
                        Shelf.WEATHER -> WeatherCard(card, tick, onSetCity = { onCity(card.id) })
                        Shelf.APP -> AppCard(card, tick, onOpen = actions.openApp, onOpenNote = actions.openNote)
                        Shelf.SHORTS -> ShortsCard(onOpen = { pkg, link ->
                            context.startActivity(Intent(context, OpenActivity::class.java).putExtra(OpenActivity.PACKAGE, pkg).putExtra(OpenActivity.LINK, link).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        })
                        Shelf.WIDGET -> HostedWidget(card, actions.host, actions.manager)
                        else -> {}
                    }
                }
            }
            if (state.ready) {
                Box(
                    Modifier.fillMaxWidth().padding(top = 16.dp).height(56.dp).clip(RoundedCornerShape(28.dp)).border(1.dp, c.line, RoundedCornerShape(28.dp)).clickable(onClick = onAdd),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GlyphIcon(Glyph.Plus, c.soft)
                        Text(stringResource(R.string.shelf_add), color = c.soft, fontSize = 15.sp)
                    }
                }
            }
        }
        // the Remove zone: it appears at the top while a card is held
        Box(
            Modifier.align(Alignment.TopCenter).padding(top = 12.dp)
                .graphicsLayer { alpha = zoneAlpha; translationY = (1f - zoneAlpha) * -zoneRise }
                .onGloballyPositioned { zone = it.boundsInRoot() }
                .background(if (overRemove) Color(0xFFB3261E) else c.ink, CircleShape)
                .padding(horizontal = 24.dp, vertical = 14.dp),
        ) { Text(stringResource(R.string.drop_remove), color = if (c.dark && !overRemove) Color(0xFF111111) else Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
    }
}

// ---- Groups

@Composable
private fun GroupsScreen(state: ShelfState, intro: Boolean, onPick: (String) -> Unit) {
    val c = LocalColors.current
    val context = LocalContext.current
    val counts by produceState<Map<String, List<ComponentName>>?>(null, state.resumeTick) {
        value = withContext(Dispatchers.IO) {
            Groups.ALL.associate { g ->
                g.id to Apps.picked(context, g.id).mapNotNull { ComponentName.unflattenFromString(it) }.filter { Apps.launchIntent(context, it) != null }
            }
        }
    }
    val data = counts
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        itemsIndexed(Groups.ALL, key = { _, g -> g.id }) { index, group ->
            Row(
                Modifier.fillMaxWidth().riseIn(index, intro).softCard(c).clip(RoundedCornerShape(28.dp)).clickable { onPick(group.id) }.padding(20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(group.title, color = c.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    if (data == null) Box(Modifier.padding(top = 6.dp).size(64.dp, 14.dp).clip(RoundedCornerShape(6.dp)).skeleton())
                    else Text(context.resources.getQuantityString(R.plurals.apps_count, data[group.id]?.size ?: 0, data[group.id]?.size ?: 0), color = c.soft, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy((-8).dp)) {
                    for (component in data?.get(group.id).orEmpty().take(4)) AppIcon(component.packageName, component, 32.dp)
                }
                GlyphIcon(Glyph.Chevron, c.soft, Modifier.padding(start = 12.dp))
            }
        }
    }
}

// ---- Steps

@Composable
private fun StepsScreen(state: ShelfState, actions: Actions, onGoal: () -> Unit) {
    val c = LocalColors.current
    val context = LocalContext.current
    val tick = state.stepTick + state.resumeTick
    val status = remember(tick) { Steps.status(context) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        when (status) {
            Steps.NO_SENSOR -> EmptyState(Glyph.Steps, stringResource(R.string.steps_none))
            Steps.NEEDS_PERMISSION -> {
                EmptyState(Glyph.Steps, stringResource(if (actions.stepsDenied()) R.string.steps_denied else R.string.steps_allow))
                Box(Modifier.clip(CircleShape).background(c.gold).clickable(onClick = actions.askSteps).padding(horizontal = 28.dp, vertical = 14.dp)) {
                    Text(stringResource(R.string.steps_chip_allow), color = Color(0xFF111111), fontWeight = FontWeight.SemiBold)
                }
            }
            else -> {
                val today = remember(tick) { Steps.today(context) }
                val goal = remember(tick) { Steps.goal(context) }
                val percent = remember(tick) { Steps.percent(context) }
                val progress by animateFloatAsState((today.toFloat() / goal).coerceIn(0f, 1f), fadeSpec(600), label = "ring")
                Box(Modifier.size(232.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize()) {
                        val stroke = 16.dp.toPx()
                        val inset = stroke / 2
                        val arc = Size(size.width - stroke, size.height - stroke)
                        drawArc(c.pill, 0f, 360f, false, androidx.compose.ui.geometry.Offset(inset, inset), arc, style = Stroke(stroke, cap = StrokeCap.Round))
                        drawArc(c.gold, -90f, 360f * progress, false, androidx.compose.ui.geometry.Offset(inset, inset), arc, style = Stroke(stroke, cap = StrokeCap.Round))
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(Steps.format(today), color = c.ink, fontSize = 44.sp, fontWeight = FontWeight.Bold)
                        Text(stringResource(R.string.steps_of, Steps.format(goal), percent), color = c.soft, fontSize = 13.sp, textAlign = TextAlign.Center)
                    }
                }
                Spacer(Modifier.height(24.dp))
                Row(Modifier.fillMaxWidth().softCard(c).clip(RoundedCornerShape(28.dp)).clickable(onClick = onGoal).padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.s_goal), color = c.ink, fontSize = 16.sp, modifier = Modifier.weight(1f))
                    Text(stringResource(R.string.steps_goal_choice, Steps.format(goal)), color = c.soft, fontSize = 14.sp)
                    GlyphIcon(Glyph.Chevron, c.soft, Modifier.padding(start = 8.dp))
                }
                Spacer(Modifier.height(16.dp))
                Column(Modifier.fillMaxWidth().softCard(c).padding(20.dp)) {
                    Text(stringResource(R.string.steps_week), color = c.soft, fontSize = 13.sp)
                    Spacer(Modifier.height(12.dp))
                    WeekBars(remember(tick) { Steps.week(context) }, goal)
                }
            }
        }
    }
}

// ---- Settings

@Composable
private fun SettingsCard(title: String, content: @Composable () -> Unit) {
    val c = LocalColors.current
    Text(title, color = c.gold, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 8.dp, top = 20.dp, bottom = 8.dp))
    Column(Modifier.fillMaxWidth().softCard(c).clip(RoundedCornerShape(28.dp)).padding(vertical = 8.dp, horizontal = 12.dp)) { content() }
}

@Composable
private fun LookSwitch(title: String, more: String?, key: String) {
    val context = LocalContext.current
    var on by remember { mutableStateOf(Look.on(context, key)) }
    SheetRow(title, subtitle = more, onClick = { on = !on; Look.set(context, key, on) }, trailing = { GoldSwitch(on) { on = it; Look.set(context, key, it) } })
}

@Composable
private fun SettingsScreen(state: ShelfState, actions: Actions, onGoal: () -> Unit, onSections: () -> Unit, onAdd: () -> Unit, onReset: () -> Unit) {
    val c = LocalColors.current
    val context = LocalContext.current
    var dark by remember { mutableStateOf(Look.dark(context)) }
    val allowed = remember(state.resumeTick) { Apps.canReadNotifications(context) }
    var iconStep by remember { mutableIntStateOf(Look.step(context, Look.ICON)) }
    val version = remember { try { context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "" } catch (e: Exception) { "" } }
    var confirmUsage by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp)) {
        SettingsCard(stringResource(R.string.s_look)) {
            SheetRow(stringResource(R.string.s_dark), subtitle = stringResource(R.string.s_dark_more), onClick = { dark = !dark; actions.setDark(dark) }, trailing = { GoldSwitch(dark) { dark = it; actions.setDark(it) } })
            LookSwitch(stringResource(R.string.s_names), null, Look.NAMES)
            Text(stringResource(R.string.s_icons), color = c.soft, fontSize = 13.sp, modifier = Modifier.padding(start = 4.dp, top = 8.dp))
            ChipRow(listOf(stringResource(R.string.s_small), stringResource(R.string.s_medium), stringResource(R.string.s_large)), iconStep) { iconStep = it; Look.setStep(context, Look.ICON, it) }
        }
        SettingsCard(stringResource(R.string.s_notifications)) {
            SheetRow(stringResource(R.string.s_access), subtitle = stringResource(if (allowed) R.string.s_access_on else R.string.s_access_off),
                onClick = { if (!Apps.openAccess(context)) actions.toast(R.string.not_installed) }, trailing = { GlyphIcon(Glyph.Chevron, c.soft) })
            if (!allowed) SheetRow(stringResource(R.string.notify_restricted), subtitle = stringResource(R.string.notify_restricted_more), onClick = { Apps.openAppInfo(context) })
            LookSwitch(stringResource(R.string.s_texts), stringResource(R.string.s_texts_more), Look.TEXTS)
            LookSwitch(stringResource(R.string.s_badges), null, Look.BADGES)
        }
        SettingsCard(stringResource(R.string.s_shelf)) {
            SheetRow(stringResource(R.string.shelf_groups), subtitle = stringResource(R.string.shelf_groups_more), onClick = onSections, trailing = { GlyphIcon(Glyph.Chevron, c.soft) })
            SheetRow(stringResource(R.string.shelf_add), subtitle = stringResource(R.string.s_add_more), onClick = onAdd, trailing = { GlyphIcon(Glyph.Chevron, c.soft) })
            SheetRow(stringResource(R.string.s_goal), subtitle = stringResource(R.string.steps_goal_choice, Steps.format(Steps.goal(context))), onClick = onGoal, trailing = { GlyphIcon(Glyph.Chevron, c.soft) })
            LookSwitch(stringResource(R.string.s_usage), stringResource(R.string.s_usage_more), Look.USAGE)
            SheetRow(stringResource(R.string.s_usage_reset), subtitle = stringResource(R.string.s_usage_reset_more), onClick = { confirmUsage = true })
            SheetRow(stringResource(R.string.s_reset), subtitle = stringResource(R.string.s_reset_more), danger = true, onClick = onReset)
        }
        SettingsCard(stringResource(R.string.s_about)) {
            SheetRow(stringResource(R.string.app_name), subtitle = stringResource(R.string.s_about_more, version), onClick = {})
        }
        // the privacy policy, at the bottom
        SettingsCard(stringResource(R.string.privacy_title)) {
            val policy = stringArrayResource(R.array.privacy)
            Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                for (i in 0 until policy.size - 1 step 2) {
                    Text(policy[i], color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = if (i == 0) 6.dp else 14.dp, bottom = 2.dp))
                    Text(policy[i + 1], color = c.soft, fontSize = 14.sp, lineHeight = 20.sp)
                }
            }
        }
    }
    if (confirmUsage) ConfirmDialog(stringResource(R.string.s_usage_reset), stringResource(R.string.s_usage_reset_yes), true, { Usage.reset(context); state.reload() }, { confirmUsage = false })
}

// ---- Search: every app of the phone, by name

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SearchResults(query: String, actions: Actions, onMenu: (ComponentName) -> Unit) {
    val c = LocalColors.current
    val context = LocalContext.current
    val apps by produceState<List<Apps.App>?>(null) {
        val first = withContext(Dispatchers.IO) { AppCache.cached(context) }
        if (first.isNotEmpty()) value = first
        value = AppCache.refresh(context) // fresh in the background
    }
    val hits = remember(apps, query) {
        val word = query.trim().lowercase()
        apps.orEmpty().filter { it.label.lowercase().contains(word) }
    }
    when {
        apps == null -> Row(Modifier.padding(20.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) { repeat(4) { Box(Modifier.size(56.dp).clip(RoundedCornerShape(16.dp)).skeleton()) } }
        hits.isEmpty() -> EmptyState(Glyph.Search, stringResource(R.string.no_results), Modifier.padding(top = 48.dp))
        else -> LazyVerticalGrid(
            columns = GridCells.Fixed(4), modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(hits, key = { it.component.flattenToString() }) { app ->
                Column(
                    Modifier.clip(RoundedCornerShape(14.dp)).combinedClickable(onClick = { actions.openApp(app.component) }, onLongClick = { onMenu(app.component) }).padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    AppIcon(app.component.packageName, app.component, 48.dp)
                    Text(app.label, color = c.ink, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp, start = 2.dp, end = 2.dp))
                }
            }
        }
    }
}
