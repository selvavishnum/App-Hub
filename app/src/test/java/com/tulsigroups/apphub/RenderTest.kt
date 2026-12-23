package com.tulsigroups.apphub

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.graphics.Bitmap
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.test.core.app.ApplicationProvider
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/** Draws the screens off a phone and writes them as pictures, so that the design can be looked at. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h892dp-notnight-xxhdpi")
class RenderTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val out = File(System.getProperty("shots") ?: "build/shots").also { it.mkdirs() }

    private fun shot(name: String) {
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val metrics = rule.activity.resources.displayMetrics
        if (view.width == 0 || view.height == 0) {
            view.measure(android.view.View.MeasureSpec.makeMeasureSpec(metrics.widthPixels, android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(metrics.heightPixels, android.view.View.MeasureSpec.EXACTLY))
            view.layout(0, 0, metrics.widthPixels, metrics.heightPixels)
        }
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bitmap))
        FileOutputStream(File(out, "$name.png")).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun addApps(context: Context) {
        val pm = shadowOf(context.packageManager)
        for ((pkg, label) in listOf("com.instagram.android" to "Instagram", "com.whatsapp" to "WhatsApp", "com.google.android.youtube" to "YouTube",
            "com.spotify.music" to "Spotify", "com.phonepe.app" to "PhonePe", "com.anthropic.claude" to "Claude", "com.facebook.katana" to "Facebook")) {
            val info = PackageInfo().apply {
                packageName = pkg
                applicationInfo = ApplicationInfo().apply { packageName = pkg; name = label; nonLocalizedLabel = label }
            }
            pm.installPackage(info)
            val component = ComponentName(pkg, "$pkg.Main")
            pm.addActivityIfNotPresent(component)
            pm.addIntentFilterForActivity(component, IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) })
        }
    }

    private fun show(dark: Boolean, tab: String?, name: String) {
        val context = ApplicationProvider.getApplicationContext<Application>()
        addApps(context)
        rule.setContent {
            val scope = rememberCoroutineScope()
            val state = remember { ShelfState(context, scope) }
            val actions = remember {
                Actions(AppWidgetManager.getInstance(context), AppWidgetHost(context, 7001), {}, {}, {}, { false }, {}, { _, _, _ -> }, {}, {})
            }
            AppTheme(dark, true) { AppRoot(state, actions, mutableStateOf<Command?>(null)) {} }
        }
        rule.waitForIdle()
        org.robolectric.shadows.ShadowLooper.idleMainLooper(3000, java.util.concurrent.TimeUnit.MILLISECONDS); rule.waitForIdle()
        if (tab != null) {
            rule.onNodeWithContentDescription("Menu").performClick(); org.robolectric.shadows.ShadowLooper.idleMainLooper(800, java.util.concurrent.TimeUnit.MILLISECONDS); rule.waitForIdle()
            rule.onAllNodesWithText(tab).onLast().performClick(); org.robolectric.shadows.ShadowLooper.idleMainLooper(600, java.util.concurrent.TimeUnit.MILLISECONDS); rule.waitForIdle() }
        shot(name)
    }

    @Test fun home() = show(false, null, "1-home")
    @Test fun groups() = show(false, "Groups", "2-groups")
    @Test fun steps() = show(false, "Steps", "3-steps")
    @Test fun settings() = show(false, "Settings", "4-settings")
    @Test fun homeDark() = show(true, null, "5-home-dark")

    private fun start(): Application {
        val context = ApplicationProvider.getApplicationContext<Application>()
        addApps(context)
        rule.setContent {
            val scope = rememberCoroutineScope()
            val state = remember { ShelfState(context, scope) }
            val actions = remember { Actions(AppWidgetManager.getInstance(context), AppWidgetHost(context, 7001), {}, {}, {}, { false }, {}, { _, _, _ -> }, {}, {}) }
            AppTheme(false, true) { AppRoot(state, actions, mutableStateOf<Command?>(null)) {} }
        }
        org.robolectric.shadows.ShadowLooper.idleMainLooper(3000, java.util.concurrent.TimeUnit.MILLISECONDS); rule.waitForIdle()
        try { rule.waitUntil(15000) { rule.onAllNodesWithText("Storage").fetchSemanticsNodes().isNotEmpty() } } catch (e: androidx.compose.ui.test.ComposeTimeoutException) { /* the test says what is missing */ }
        return context
    }

    /** The menu button opens a sheet, and a row of it opens the next one. */
    @Test fun sheetsOpen() {
        start()
        rule.onNodeWithContentDescription("Menu").performClick()
        org.robolectric.shadows.ShadowLooper.idleMainLooper(800, java.util.concurrent.TimeUnit.MILLISECONDS); rule.waitForIdle()
        rule.onNodeWithText("Sections").assertExists()
    }

    /** A sheet that opens another sheet must not be closed by the first one's late dismiss (this was the bug on the phone). */
    @Test fun sheetChain() {
        start()
        rule.onNodeWithContentDescription("Menu").performClick()
        org.robolectric.shadows.ShadowLooper.idleMainLooper(800, java.util.concurrent.TimeUnit.MILLISECONDS); rule.waitForIdle()
        rule.onAllNodesWithText("Add a card").onLast().performClick()
        org.robolectric.shadows.ShadowLooper.idleMainLooper(3000, java.util.concurrent.TimeUnit.MILLISECONDS); rule.waitForIdle()
        rule.onNodeWithText("Widgets from other apps").performClick()
        org.robolectric.shadows.ShadowLooper.idleMainLooper(2500, java.util.concurrent.TimeUnit.MILLISECONDS); rule.waitForIdle()
        rule.onNodeWithText("Weather, Calendar, Music and more").assertExists() // the second sheet stayed open
    }

    /** A hold with no move opens the options of the card. */
    @Test fun holdOpensOptions() {
        start()
        rule.onNodeWithText("Storage").performTouchInput { longClick() }
        org.robolectric.shadows.ShadowLooper.idleMainLooper(1200, java.util.concurrent.TimeUnit.MILLISECONDS); rule.waitForIdle()
        rule.onNodeWithText("Remove").assertExists()
    }

    /** The new cards, with badges on three apps: the badge must stay whole inside its cell. */
    @Test fun newCards() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        addApps(context)
        rule.setContent {
            AppTheme(false, true) {
                val c = LocalColors.current
                androidx.compose.foundation.layout.Column(
                    androidx.compose.ui.Modifier.fillMaxSize().background(c.bg).padding(16.dp),
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp),
                ) {
                    fun card(h: Int, content: @androidx.compose.runtime.Composable () -> Unit): @androidx.compose.runtime.Composable () -> Unit = {
                        androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxWidth().height(h.dp).softCard(c)) { content() }
                    }
                    val apps = listOf("com.instagram.android", "com.whatsapp", "com.google.android.youtube", "com.spotify.music").map { ComponentName(it, "$it.Main") }
                    card(150) {
                        GroupCard(CardUi(1, Shelf.GROUP, Groups.MY, Shelf.WIDE, 0, false, 0, false), apps,
                            mapOf("com.instagram.android" to 5, "com.whatsapp" to 7, "com.spotify.music" to 123), true, 56.dp, {}, {})
                    }()
                    androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
                        androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.weight(1f).height(180.dp).softCard(c)) {
                            ClockCard(CardUi(2, Shelf.CLOCK, "", Shelf.HALF, 0, false, 0, false)) {}
                        }
                        androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.weight(1f).height(180.dp).softCard(c)) {
                            androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.padding(10.dp)) { StepsRing(6120, 8000) {} }
                        }
                    }
                    card(140) { ShortsCard { _, _ -> } }()
                }
            }
        }
        org.robolectric.shadows.ShadowLooper.idleMainLooper(3000, java.util.concurrent.TimeUnit.MILLISECONDS); rule.waitForIdle()
        shot("6-new-cards")
    }

    /** The weather card from a saved answer (the test cannot reach the internet). */
    @Test fun weatherCard() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val name = "weather_" + Integer.toHexString("8.25,77.30".hashCode()) + ".json"
        File(context.cacheDir, name).writeText("""{"t":31.2,"h":33.4,"l":24.1,"c":2,"d":true,"x":${System.currentTimeMillis()}}""")
        rule.setContent {
            AppTheme(false, true) {
                val c = LocalColors.current
                androidx.compose.foundation.layout.Row(
                    androidx.compose.ui.Modifier.fillMaxSize().background(c.bg).padding(16.dp),
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp),
                ) {
                    for (kind in listOf("Thuckalay|8.25|77.30", "")) {
                        androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.weight(1f).height(180.dp).softCard(c)) {
                            WeatherCard(CardUi(3, Shelf.WEATHER, kind, Shelf.HALF, 0, false, 0, false), 0) {}
                        }
                    }
                }
            }
        }
        org.robolectric.shadows.ShadowLooper.idleMainLooper(3000, java.util.concurrent.TimeUnit.MILLISECONDS); rule.waitForIdle()
        rule.onNodeWithText("Partly cloudy").assertExists()
        shot("8-weather")
    }

    /** Hold Storage, drag it up over the Frequent card, let go: the cards change places and no options sheet opens. */
    @Test fun dragMovesACard() {
        val context = start()
        val before = Shelf.load(context).map { it.type + ":" + it.value }
        val storage = rule.onNodeWithText("Storage").fetchSemanticsNode().boundsInRoot.center
        val frequent = rule.onNodeWithText("Frequent").fetchSemanticsNode().boundsInRoot.center
        rule.onNodeWithText("Storage").performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(800)
        rule.onNodeWithText("Storage").performTouchInput { moveBy(frequent - storage) }
        rule.mainClock.advanceTimeBy(600)
        rule.onNodeWithText("Storage").performTouchInput { up() }
        org.robolectric.shadows.ShadowLooper.idleMainLooper(1500, java.util.concurrent.TimeUnit.MILLISECONDS); rule.waitForIdle()
        val after = Shelf.load(context).map { it.type + ":" + it.value }
        org.junit.Assert.assertNotEquals("the shelf order must change", before, after)
        org.junit.Assert.assertTrue("storage moved up", after.indexOf("storage:") < before.indexOf("storage:"))
        rule.onNodeWithText("Remove").assertDoesNotExist() // no options sheet
    }

    /** The first shelf is the owner's layout: Frequent first, weather and a note at the end. */
    @Test fun firstShelfIsTheOwnersLayout() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        addApps(context)
        val types = Shelf.first(context).map { it.type + ":" + it.value }
        org.junit.Assert.assertEquals("group:frequent", types.first())
        org.junit.Assert.assertEquals(listOf("clock:", "storage:"), types.subList(1, 3))
        org.junit.Assert.assertEquals("notes:social", types[3])
        org.junit.Assert.assertEquals(listOf("note:", "weather:"), types.takeLast(2))
        org.junit.Assert.assertFalse("My apps is not on the first shelf", types.contains("group:my"))
    }

    /** The whole first shelf in one tall picture. The widgets of other apps stand as the places that wait for them. */
    @Test
    @Config(sdk = [34], qualifiers = "w412dp-h3000dp-notnight-xxhdpi")
    fun wholeFirstShelf() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        addApps(context) // before the first shelf is made: it keeps the groups that this phone has
        val manager = AppWidgetManager.getInstance(context)
        val fake = listOf(
            Triple("com.google.android.apps.wellbeing", "Screen time", "wellbeing"),
            Triple("com.google.android.calendar", "Schedule", "agenda"),
            Triple("com.amazon.mp3", "Amazon Music", "music"),
            Triple("in.amazon.mShop.android.shopping", "Deals", "deals"),
            Triple("com.google.android.calendar", "Month", "month"),
            Triple("com.google.android.apps.bard", "Gemini", "gemini"),
            Triple("com.google.android.contacts", "Contacts", "contacts"),
            Triple("in.amazon.mShop.android.shopping", "Shortcut", "shortcut"),
            Triple("com.google.android.gm", "Gmail", "gmail"),
            Triple("com.google.android.apps.photos", "Memories", "photos"),
            Triple("com.google.android.googlequicksearchbox", "Search", "search"),
        )
        for ((pkg, label, cls) in fake) {
            val info = android.appwidget.AppWidgetProviderInfo()
            info.provider = ComponentName(pkg, "$pkg.$cls")
            val activity = android.content.pm.ActivityInfo().apply {
                packageName = pkg; name = "$pkg.$cls"; nonLocalizedLabel = label
                applicationInfo = ApplicationInfo().apply { packageName = pkg }
            }
            android.appwidget.AppWidgetProviderInfo::class.java.getField("providerInfo").set(info, activity)
            shadowOf(manager).addInstalledProvider(info)
        }
        val types = Shelf.first(context).map { it.type }
        org.junit.Assert.assertEquals("11 places for 11 widgets", 11, types.count { it == "slot" })
        start()
        shot("9-whole-shelf")
    }
}
