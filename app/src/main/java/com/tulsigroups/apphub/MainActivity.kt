package com.tulsigroups.apphub

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The settings of one Home screen widget: its group and its view. Android opens it when a widget is placed, and the
 * widget's settings key opens it again. With no widget to change it hands over to the shelf.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val dark = Look.dark(this)
        val bars = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        window.setBackgroundDrawable(ColorDrawable(if (dark) 0xFF1A1A1A.toInt() else 0xFFFAFAF8.toInt()))
        super.onCreate(savedInstanceState)
        val widget = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (widget == AppWidgetManager.INVALID_APPWIDGET_ID) {
            startActivity(Intent(this, ShelfActivity::class.java))
            finish()
            return
        }
        // If the launcher opened this while it places a widget, any way out of here keeps the widget.
        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widget))
        val shows = Groups.of(this, widget)
        setContent {
            AppTheme(dark, animationsOff(this)) {
                val c = LocalColors.current
                var group by remember { mutableStateOf(shows[0]) }
                var view by remember { mutableStateOf(shows[1]) }
                fun keep() {
                    Groups.set(this, widget, group, view)
                    HubWidget.refresh(this)
                }
                Column(Modifier.fillMaxSize().background(c.bg).statusBarsPadding().navigationBarsPadding()) {
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp)) {
                        Text(stringResource(R.string.widget_settings), color = c.ink, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(16.dp))
                        Text(stringResource(R.string.group), color = c.soft, fontSize = 13.sp)
                        for (one in Groups.ALL) {
                            SheetRow(one.title, selected = one.id == group, onClick = {
                                if (one.id != group) {
                                    group = one.id
                                    view = Groups.usualView(one.id)
                                    keep()
                                }
                            })
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(stringResource(R.string.view), color = c.soft, fontSize = 13.sp)
                        ChipRow(
                            listOf(stringResource(R.string.view_mix), stringResource(R.string.view_apps), stringResource(R.string.view_notes)),
                            Groups.VIEWS.indexOf(view).coerceAtLeast(0),
                        ) { view = Groups.VIEWS[it]; keep() }
                        SheetRow(stringResource(R.string.card_apps), onClick = {
                            startActivity(Intent(this@MainActivity, ShelfActivity::class.java).putExtra(ShelfActivity.DO, ShelfActivity.GROUPS).putExtra(ShelfActivity.GROUP, group))
                        })
                        if (!Apps.canReadNotifications(this@MainActivity))
                            SheetRow(stringResource(R.string.s_access), subtitle = stringResource(R.string.s_access_off), onClick = { Apps.openAccess(this@MainActivity) })
                    }
                    Box(
                        Modifier.fillMaxWidth().padding(20.dp).heightIn(min = 52.dp).clip(CircleShape).background(c.gold).clickable { finish() },
                        contentAlignment = Alignment.Center,
                    ) { Text(stringResource(R.string.finish), color = ComposeColor(0xFF111111), fontWeight = FontWeight.SemiBold, fontSize = 16.sp) }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        recreate()
    }
}
