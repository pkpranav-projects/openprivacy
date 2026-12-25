package dev.momentum.daily.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.GlanceAppWidgetManager
import dev.momentum.daily.app.MomentumApplication
import dev.momentum.daily.core.design.KiteCompanion
import dev.momentum.daily.core.design.KitePose
import dev.momentum.daily.core.design.MomentumAppTheme
import dev.momentum.daily.core.design.MomentumPanel
import dev.momentum.daily.core.design.MomentumPrimaryButton
import dev.momentum.daily.domain.WidgetPrivacyMode
import dev.momentum.daily.domain.WidgetStyle
import kotlinx.coroutines.launch

/** Per-instance widget configuration Activity (§06). */
class MomentumWidgetConfigActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(Activity.RESULT_CANCELED)

        val appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID,
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        val app = application as MomentumApplication

        setContent {
            MomentumAppTheme {
                var selectedStyle by remember { mutableStateOf(WidgetStyle.KITE_ILLUSTRATED) }
                var selectedPrivacy by remember { mutableStateOf(WidgetPrivacyMode.STANDARD) }
                val scope = rememberCoroutineScope()

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .safeDrawingPadding()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Text("Customize widget", style = MaterialTheme.typography.headlineMedium)
                        Text(
                            "Settings apply only to this widget instance. Distracting app names are never shown on your home screen.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        MomentumPanel {
                            Row(modifier = Modifier.padding(16.dp)) {
                                KiteCompanion(
                                    pose = KitePose.CURIOUS_MORNING,
                                    size = 64.dp,
                                    showCharacter = selectedStyle != WidgetStyle.NUMERIC_MINIMAL,
                                    constellationCount = 4,
                                )
                                Column(modifier = Modifier.padding(start = 12.dp)) {
                                    Text("Preview", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        if (selectedPrivacy == WidgetPrivacyMode.PRIVATE_MINIMAL) {
                                            "Next small step"
                                        } else {
                                            "Short task title shown"
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }

                        Text("Appearance", style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = selectedStyle == WidgetStyle.KITE_ILLUSTRATED,
                                onClick = { selectedStyle = WidgetStyle.KITE_ILLUSTRATED },
                                label = { Text("Kite") },
                            )
                            FilterChip(
                                selected = selectedStyle == WidgetStyle.NUMERIC_MINIMAL,
                                onClick = { selectedStyle = WidgetStyle.NUMERIC_MINIMAL },
                                label = { Text("Numbers only") },
                            )
                        }

                        Text("Privacy", style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = selectedPrivacy == WidgetPrivacyMode.STANDARD,
                                onClick = { selectedPrivacy = WidgetPrivacyMode.STANDARD },
                                label = { Text("Short label") },
                            )
                            FilterChip(
                                selected = selectedPrivacy == WidgetPrivacyMode.PRIVATE_MINIMAL,
                                onClick = { selectedPrivacy = WidgetPrivacyMode.PRIVATE_MINIMAL },
                                label = { Text("Private") },
                            )
                        }

                        Spacer(Modifier.weight(1f))
                        MomentumPrimaryButton(
                            text = "Save widget",
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                scope.launch {
                                    app.container.repository.saveWidgetConfig(appWidgetId, selectedStyle, selectedPrivacy)
                                    runCatching {
                                        val mgr = GlanceAppWidgetManager(this@MomentumWidgetConfigActivity)
                                        val gId = mgr.getGlanceIdBy(appWidgetId)
                                        MomentumGlanceWidget().update(this@MomentumWidgetConfigActivity, gId)
                                    }
                                    runCatching {
                                        val mgr = GlanceAppWidgetManager(this@MomentumWidgetConfigActivity)
                                        val gId = mgr.getGlanceIdBy(appWidgetId)
                                        MomentumCompactGlanceWidget().update(this@MomentumWidgetConfigActivity, gId)
                                    }
                                    setResult(
                                        Activity.RESULT_OK,
                                        Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId),
                                    )
                                    finish()
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}
