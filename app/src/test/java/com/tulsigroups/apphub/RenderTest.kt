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
        org.robolectric.shadows.ShadowLooper.idleMainLooper(1500, java.util.concurrent.TimeUnit.MILLISECONDS); rule.waitForIdle()
        if (tab != null) { rule.onNodeWithContentDescription(tab).performClick(); org.robolectric.shadows.ShadowLooper.idleMainLooper(600, java.util.concurrent.TimeUnit.MILLISECONDS); rule.waitForIdle() }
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
        org.robolectric.shadows.ShadowLooper.idleMainLooper(1500, java.util.concurrent.TimeUnit.MILLISECONDS); rule.waitForIdle()
        return context
    }

    /** The menu button opens a sheet, and a row of it opens the next one. */
    @Test fun sheetsOpen() {
        start()
        rule.onNodeWithContentDescription("Menu").performClick()
        org.robolectric.shadows.ShadowLooper.idleMainLooper(800, java.util.concurrent.TimeUnit.MILLISECONDS); rule.waitForIdle()
        rule.onNodeWithText("Sections").assertExists()
    }

    /** A hold with no move opens the options of the card. */
    @Test fun holdOpensOptions() {
        start()
        rule.onNodeWithText("Storage").performTouchInput { longClick() }
        org.robolectric.shadows.ShadowLooper.idleMainLooper(1200, java.util.concurrent.TimeUnit.MILLISECONDS); rule.waitForIdle()
        rule.onNodeWithText("Remove").assertExists()
    }
}
