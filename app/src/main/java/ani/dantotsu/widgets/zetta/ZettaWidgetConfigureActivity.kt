package ani.dantotsu.widgets.zetta

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ani.dantotsu.R
import ani.dantotsu.ui.design.ZettaTokens
import ani.dantotsu.ui.theme.DantotsuTheme

/**
 * Dark/AMOLED Jetpack Compose configuration screen for Zetta's 2x3 liquid glass widget.
 * Allows selecting Content Source and Auto-Scroll Interval per widget instance.
 */
class ZettaWidgetConfigureActivity : AppCompatActivity() {

    private var appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(Activity.RESULT_CANCELED)

        appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID,
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        val manager = AppWidgetManager.getInstance(this)
        val extraVariant = intent?.getStringExtra(ZettaWidgetProvider.EXTRA_VARIANT)?.let {
            ZettaWidgetVariant.fromId(it)
        }
        val variant = extraVariant ?: ZettaWidgetProvider.resolveVariant(this, manager, appWidgetId)
        val initialConfig = ZettaWidgetPrefs.loadConfig(this, appWidgetId)

        setContent {
            DantotsuTheme {
                ZettaWidgetConfigureScreen(
                    variant = variant,
                    initialConfig = initialConfig,
                    onCancel = { finish() },
                    onSave = { config ->
                        ZettaWidgetPrefs.saveConfig(this, appWidgetId, config)
                        ZettaWidgetProvider.updateAppWidget(this, manager, appWidgetId, variant)
                        val resultValue = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                        setResult(Activity.RESULT_OK, resultValue)
                        finish()
                    },
                )
            }
        }
    }
}

@Composable
private fun ZettaWidgetConfigureScreen(
    variant: ZettaWidgetVariant,
    initialConfig: ZettaWidgetConfig,
    onCancel: () -> Unit,
    onSave: (ZettaWidgetConfig) -> Unit,
) {
    var selectedSource by remember { mutableStateOf(initialConfig.source) }
    var selectedInterval by remember { mutableStateOf(initialConfig.interval) }
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0A0D))
            .padding(top = statusTop + 16.dp, bottom = navBottom + 20.dp)
            .padding(horizontal = 20.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    text = "Zetta Widget",
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                )
                Text(
                    text = "${variant.label} • Liquid Glass • Manga & Novels",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0x99FFFFFF),
                )
            }
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF1A1920))
                    .clickable(onClick = onCancel),
                contentAlignment = Alignment.Center,
            ) {
                Text("×", color = Color.White, fontSize = 20.sp)
            }
        }

        // Liquid Glass Preview Card
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp)
                .clip(RoundedCornerShape(24.dp))
                .border(
                    width = 1.25.dp,
                    brush = Brush.linearGradient(
                        listOf(
                            Color(0x66FFFFFF),
                            Color(0x33B49BFF),
                            Color(0x1AFFFFFF),
                        ),
                    ),
                    shape = RoundedCornerShape(24.dp),
                )
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xCC18171E),
                            Color(0xB3141317),
                            Color(0xD90E0E12),
                        ),
                    ),
                )
                .padding(14.dp),
        ) {
            Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = selectedSource.shortLabel,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = Color(0xE6FFFFFF),
                    )
                    Text(
                        text = if (selectedInterval == ZettaWidgetInterval.OFF) "Manual" else "Auto • ${selectedInterval.label}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFB49BFF),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 50.dp, height = 75.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF23212B)),
                        contentAlignment = Alignment.BottomStart,
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(5.dp)
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF6BF170)),
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "MANGA",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.5.sp,
                                letterSpacing = 1.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = Color(0xFFB49BFF),
                        )
                        Text(
                            text = "Your Reading Feed",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                        )
                        Text(
                            text = when (selectedSource) {
                                ZettaWidgetSource.CONTINUE_READING -> "Ch. 12 / 45"
                                ZettaWidgetSource.NEW_UPDATES -> "NEW • Ch. 88"
                                ZettaWidgetSource.SAVED_LIBRARY -> "42 Chapters"
                                ZettaWidgetSource.TRENDING -> "Ongoing"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xB8FFFFFF),
                        )
                    }
                }
            }
        }

        // Content Source Selector
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Content Source",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White,
            )
            ZettaWidgetSource.entries.forEach { source ->
                val active = source == selectedSource
                Surface(
                    color = if (active) Color(0xFF211C33) else Color(0xFF131217),
                    shape = ZettaTokens.Shapes.Card,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(ZettaTokens.Shapes.Card)
                        .border(
                            width = 1.dp,
                            color = if (active) Color(0xFFB49BFF) else Color(0x1FFFFFFF),
                            shape = ZettaTokens.Shapes.Card,
                        )
                        .clickable { selectedSource = source },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = source.label,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                ),
                                color = Color.White,
                            )
                            Text(
                                text = when (source) {
                                    ZettaWidgetSource.CONTINUE_READING -> "Resume manga & novels you're currently reading"
                                    ZettaWidgetSource.NEW_UPDATES -> "Latest updated titles from your reading feed"
                                    ZettaWidgetSource.SAVED_LIBRARY -> "Favorites and planned manga & novels"
                                    ZettaWidgetSource.TRENDING -> "Currently trending manga & novels"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0x99FFFFFF),
                            )
                        }
                        if (active) {
                            Icon(
                                painter = painterResource(R.drawable.ic_check),
                                contentDescription = "Selected",
                                tint = Color(0xFFB49BFF),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }

        // Auto-Scroll Interval Selector
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Auto-Scroll Interval",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ZettaWidgetInterval.entries.forEach { interval ->
                    val active = interval == selectedInterval
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (active) Color(0xFF211C33) else Color(0xFF131217))
                            .border(
                                width = 1.dp,
                                color = if (active) Color(0xFFB49BFF) else Color(0x1FFFFFFF),
                                shape = RoundedCornerShape(14.dp),
                            )
                            .clickable { selectedInterval = interval },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = interval.label,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            ),
                            color = if (active) Color(0xFFB49BFF) else Color(0xCCFFFFFF),
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Save button
        Button(
            onClick = { onSave(ZettaWidgetConfig(source = selectedSource, interval = selectedInterval)) },
            shape = ZettaTokens.Shapes.Pill,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
        ) {
            Text(
                text = "Save Widget",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            )
        }
    }
}
