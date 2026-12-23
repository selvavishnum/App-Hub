package com.tulsigroups.apphub

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * The launcher screen: the shelf. It hosts the widgets of other apps, asks for the step permission when the person taps,
 * and opens what the widgets and the quick tile ask for. What it draws is in Screens.kt.
 */
class ShelfActivity : ComponentActivity() {
    companion object {
        // Read from Java (the widgets), so they are plain constants.
        const val DO = "do"
        const val ARRANGE = "arrange"
        const val ADD = "add"
        const val RESET = "reset"
        const val SECTIONS = "sections"
        const val STEPS = "steps"
        const val GROUPS = "groups"
        const val GROUP = "group"
        private const val HOST = 7001
        private const val BIND = 1
        private const val CONFIGURE = 2
        private const val NO_ID = AppWidgetManager.INVALID_APPWIDGET_ID
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var manager: AppWidgetManager
    private lateinit var host: AppWidgetHost
    private lateinit var state: ShelfState
    private var stepWatch: Steps.Watch? = null
    private var pending = NO_ID
    private val dark = mutableStateOf(false)
    private val reduced = mutableStateOf(false)
    private val command = mutableStateOf<Command?>(null)

    private val askLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        startSteps()
        state.stepTick++
        Store.changed(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        dark.value = Look.dark(this)
        applyBars(dark.value)
        super.onCreate(savedInstanceState)
        manager = AppWidgetManager.getInstance(this)
        host = AppWidgetHost(applicationContext, HOST)
        if (savedInstanceState != null) pending = savedInstanceState.getInt("pending", NO_ID)
        reduced.value = animationsOff(this)

        state = ShelfState(applicationContext, scope)
        state.deleteWidget = { id -> try { host.deleteAppWidgetId(id) } catch (e: RuntimeException) { /* gone already */ } }
        stepWatch = Steps.Watch(this) { state.stepTick++ }

        val actions = Actions(
            manager = manager, host = host,
            openApp = ::openApp, openNote = ::openNote,
            askSteps = ::askSteps, stepsDenied = ::stepsDenied,
            bindWidget = ::bind, bindMany = ::bindMany, addWidgetToHome = ::addWidgetToHome,
            setDark = ::setDark, toast = { Toast.makeText(this, it, Toast.LENGTH_SHORT).show() },
        )
        if (savedInstanceState == null) handleIntent(intent)
        setContent {
            AppTheme(dark.value, reduced.value) {
                AppRoot(state, actions, command, onCommandDone = { command.value = null })
            }
        }
    }

    private fun applyBars(dark: Boolean) {
        val bars = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        // no white flash before the first frame
        window.setBackgroundDrawable(ColorDrawable(if (dark) 0xFF1A1A1A.toInt() else 0xFFFAFAF8.toInt()))
    }

    private fun setDark(on: Boolean) {
        Look.setDark(this, on)
        dark.value = on
        applyBars(on)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent) {
        val what = intent.getStringExtra(DO) ?: return
        command.value = Command(what, intent.getStringExtra(GROUP))
    }

    override fun onStart() {
        super.onStart()
        try {
            host.startListening()
        } catch (e: RuntimeException) {
            // Some phones throw when a widget is too large. The others still show.
        }
        NotifyService.watcher = Runnable { state.notifTick++ }
        // Any save of the shelf, a group or a setting: the screen reads again.
        Store.listener = Runnable { state.reload(); state.resumeTick++ }
        startSteps()
        Usage.warm(this)
    }

    override fun onResume() {
        super.onResume()
        NotifyService.reconnect(this)
        reduced.value = animationsOff(this)
        state.resumeTick++
        state.reload()
        scope.launch { AppCache.refresh(applicationContext) } // the list of apps, fresh in the background
    }

    override fun onStop() {
        try {
            host.stopListening()
        } catch (e: RuntimeException) {
            // Nothing listens then.
        }
        if (NotifyService.watcher != null) NotifyService.watcher = null
        Store.listener = null
        stepWatch?.stop() // the sensor is let go as the screen goes
        super.onStop()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("pending", pending)
    }

    // ---- Apps and notes

    private fun openApp(component: ComponentName) {
        val launch = Apps.launchIntent(this, component)
        if (launch == null) {
            Toast.makeText(this, getString(R.string.app_gone, Apps.label(this, component.packageName)), Toast.LENGTH_SHORT).show()
            state.reload()
            return
        }
        try {
            startActivity(launch)
            Usage.launched(this, component.packageName)
        } catch (e: RuntimeException) {
            Toast.makeText(this, R.string.not_installed, Toast.LENGTH_SHORT).show()
        }
    }

    private fun openNote(note: NotifyService.Note) {
        try {
            startActivity(Intent(this, OpenActivity::class.java).putExtra(OpenActivity.NOTE, note.key).putExtra(OpenActivity.PACKAGE, note.packageName))
        } catch (e: RuntimeException) {
            Toast.makeText(this, R.string.not_installed, Toast.LENGTH_SHORT).show()
        }
    }

    // ---- Steps: asked when the person taps, never at the start

    private fun startSteps() {
        stepWatch?.start()
        Steps.schedule(this)
    }

    private fun stepsDenied(): Boolean = Steps.asked(this) && !shouldShowRequestPermissionRationale(Steps.PERMISSION)

    private fun askSteps() {
        if (Steps.status(this) == Steps.NO_SENSOR) return
        if (Steps.granted(this)) {
            startSteps()
            return
        }
        // After two refusals Android does not ask again: App info is the way.
        if (stepsDenied()) {
            Apps.openAppInfo(this)
            return
        }
        Steps.setAsked(this)
        try {
            askLauncher.launch(Steps.PERMISSION)
        } catch (e: RuntimeException) {
            Apps.openAppInfo(this)
        }
    }

    // ---- A widget of this app on the Home screen

    private fun addWidgetToHome(group: String, view: String, sizeIndex: Int) {
        Groups.setNext(this, group, view)
        Store.setLastSize(this, sizeIndex)
        val asked = try {
            manager.requestPinAppWidget(ComponentName(this, HubWidget.SIZES[sizeIndex]), null, null)
        } catch (e: Exception) {
            false
        }
        if (!asked) Toast.makeText(this, R.string.pin_failed, Toast.LENGTH_LONG).show()
    }

    // ---- A widget of another app on the shelf

    /** Several widgets one after the other: Android asks about each app, so the next starts when one is done or refused. */
    private val queue = ArrayDeque<AppWidgetProviderInfo>()

    private fun bindMany(list: List<AppWidgetProviderInfo>) {
        queue.clear()
        queue.addAll(list)
        nextInQueue()
    }

    private fun nextInQueue() {
        if (pending != NO_ID) return
        queue.removeFirstOrNull()?.let { bind(it) }
    }

    private fun bind(info: AppWidgetProviderInfo) {
        pending = host.allocateAppWidgetId()
        val bound = try {
            manager.bindAppWidgetIdIfAllowed(pending, info.provider)
        } catch (e: RuntimeException) {
            false
        }
        if (bound) {
            configure()
            return
        }
        // Android itself asks the person once whether this app may show widgets.
        try {
            @Suppress("DEPRECATION")
            startActivityForResult(
                Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, pending)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider), BIND,
            )
        } catch (e: RuntimeException) {
            drop()
        }
    }

    private fun configure() {
        val info = manager.getAppWidgetInfo(pending)
        if (info == null) {
            drop()
            return
        }
        if (info.configure != null && !optional(info)) {
            try {
                host.startAppWidgetConfigureActivityForResult(this, pending, 0, CONFIGURE, null)
                return
            } catch (e: RuntimeException) {
                // Its settings do not open from here: show it as it is.
            }
        }
        finishWidget()
    }

    /** Since Android 9 a widget can say that it works with no settings. */
    private fun optional(info: AppWidgetProviderInfo): Boolean =
        Build.VERSION.SDK_INT >= 28 && (info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL) != 0

    @Deprecated("The widget host answers through this call.")
    override fun onActivityResult(request: Int, result: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(request, result, data)
        if ((request != BIND && request != CONFIGURE) || pending == NO_ID) return
        if (result != RESULT_OK) drop()
        else if (request == BIND) configure()
        else finishWidget()
    }

    private fun finishWidget() {
        val info = manager.getAppWidgetInfo(pending)
        var size = Shelf.HALF
        if (info != null) {
            val density = resources.displayMetrics.density
            if (info.minHeight / density > 200) size = Shelf.LARGE else if (info.minWidth / density > 190) size = Shelf.WIDE
        }
        val id = pending
        pending = NO_ID
        // a widget that the shelf kept a place for goes into that place, with the size that the owner gave it
        val slot = info?.let { i -> state.cards.firstOrNull { it.type == Shelf.SLOT && it.value == i.provider.flattenToString() } }
        if (slot != null) state.fillSlot(slot.id, id) else state.add(Shelf.WIDGET, id.toString(), size)
        nextInQueue()
    }

    private fun drop() {
        if (pending != NO_ID) host.deleteAppWidgetId(pending)
        pending = NO_ID
        Toast.makeText(this, R.string.widget_failed, Toast.LENGTH_LONG).show()
        nextInQueue()
    }
}
