package app.margin.app.widget

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import app.margin.app.MainActivity
import app.margin.app.R
import app.margin.core.data.sync.SyncScheduler
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

class MarginGlanceWidget : GlanceAppWidget() {
    override val stateDefinition = PreferencesGlanceStateDefinition

    override val sizeMode =
        SizeMode.Responsive(
            setOf(
                DpSize(STRIP_WIDTH_DP.dp, STRIP_HEIGHT_DP.dp),
                DpSize(TALL_WIDTH_DP.dp, TALL_HEIGHT_DP.dp),
            ),
        )

    override suspend fun provideGlance(
        context: Context,
        id: GlanceId,
    ) {
        val snapshot = SharedPrefsWidgetSnapshotStore.readDirect(context)
        val renderState = buildRenderState(context, snapshot)

        provideContent {
            // Observe revision so updateAppWidgetState always triggers recomposition.
            val prefs = currentState<Preferences>()
            val hasRevision = (prefs[WidgetUpdater.WIDGET_REVISION_KEY] ?: 0L) >= 0L
            if (hasRevision) {
                WidgetContent(renderState)
            }
        }
    }

    private fun buildRenderState(
        context: Context,
        snapshot: WidgetSnapshot,
    ): WidgetRenderState {
        val locale = Locale.getDefault()
        val missing = context.getString(R.string.today_value_missing)
        val sleepText = snapshot.sleepPerformancePercent?.let { "$it%" } ?: missing
        val recoveryText = snapshot.recoveryPercent?.let { "$it%" } ?: missing
        val strainText = snapshot.strain21?.let { String.format(locale, "%.1f", it) } ?: missing

        // Render shared ring bitmaps once outside provideContent so RemoteViews deduplicates them across sizes.
        val sleepBitmap = renderRing(context, snapshot.sleepPerformancePercent, COLOR_SLEEP_ARGB, sleepText)
        val recoveryBitmap = renderRing(context, snapshot.recoveryPercent, recoveryColorArgb(snapshot.recoveryPercent), recoveryText)
        val strainProgress = ((snapshot.strain21 ?: 0.0) / MAX_STRAIN_21).toFloat()
        val strainBitmap = WidgetRingRenderer.renderRing(context, strainProgress, COLOR_STRAIN_ARGB, strainText)

        return WidgetRenderState(
            dateText = formatSnapshotDate(context, snapshot.epochDay, locale),
            refreshLabel = context.getString(R.string.widget_refresh),
            sleepLabel = context.getString(R.string.today_sleep).uppercase(locale),
            recoveryLabel = context.getString(R.string.today_recovery).uppercase(locale),
            strainLabel = context.getString(R.string.today_strain).uppercase(locale),
            sleepBitmap = sleepBitmap,
            recoveryBitmap = recoveryBitmap,
            strainBitmap = strainBitmap,
            optimalText = formatOptimalRange(context, snapshot),
        )
    }

    private fun renderRing(
        context: Context,
        percent: Int?,
        colorArgb: Int,
        valueText: String,
    ): Bitmap =
        WidgetRingRenderer.renderRing(
            context = context,
            progress = (percent ?: 0) / SCALE_100,
            ringColorArgb = colorArgb,
            valueText = valueText,
        )

    private fun formatOptimalRange(
        context: Context,
        snapshot: WidgetSnapshot,
    ): String? {
        val low = snapshot.optimalStrainLow ?: return null
        val high = snapshot.optimalStrainHigh ?: return null
        return context.getString(R.string.strain_optimal_range, low, high)
    }

    private fun formatSnapshotDate(
        context: Context,
        epochDay: Long,
        locale: Locale,
    ): String {
        if (epochDay <= 0L) return context.getString(R.string.app_name).uppercase(locale)
        val today = LocalDate.now().toEpochDay()
        return when (epochDay) {
            today -> context.getString(R.string.widget_day_today).uppercase(locale)
            today - 1L -> context.getString(R.string.widget_day_yesterday).uppercase(locale)
            else -> LocalDate.ofEpochDay(epochDay).format(DateTimeFormatter.ofPattern("d MMM", locale)).uppercase(locale)
        }
    }

    private fun recoveryColorArgb(recovery: Int?): Int =
        when {
            recovery == null -> COLOR_NO_DATA_ARGB
            recovery >= RECOVERY_HIGH_THRESHOLD -> COLOR_RECOVERY_HIGH_ARGB
            recovery >= RECOVERY_MEDIUM_THRESHOLD -> COLOR_RECOVERY_MED_ARGB
            else -> COLOR_RECOVERY_LOW_ARGB
        }

    companion object {
        private const val STRIP_WIDTH_DP = 240
        private const val STRIP_HEIGHT_DP = 68
        private const val TALL_WIDTH_DP = 280
        private const val TALL_HEIGHT_DP = 140
        private const val SCALE_100 = 100f
        private const val MAX_STRAIN_21 = 21.0
        private const val RECOVERY_HIGH_THRESHOLD = 67
        private const val RECOVERY_MEDIUM_THRESHOLD = 34
        private const val COLOR_SLEEP_ARGB = 0xFF7BA1BB.toInt()
        private const val COLOR_STRAIN_ARGB = 0xFF0093E7.toInt()
        private const val COLOR_RECOVERY_HIGH_ARGB = 0xFF19EC06.toInt()
        private const val COLOR_RECOVERY_MED_ARGB = 0xFFFFDE00.toInt()
        private const val COLOR_RECOVERY_LOW_ARGB = 0xFFFF0026.toInt()
        private const val COLOR_NO_DATA_ARGB = 0xFF597483.toInt()
    }
}

private data class WidgetRenderState(
    val dateText: String,
    val refreshLabel: String,
    val sleepLabel: String,
    val recoveryLabel: String,
    val strainLabel: String,
    val sleepBitmap: Bitmap,
    val recoveryBitmap: Bitmap,
    val strainBitmap: Bitmap,
    val optimalText: String?,
)

@Composable
private fun WidgetContent(render: WidgetRenderState) {
    val size = LocalSize.current
    if (size.height < EXPANDED_HEIGHT_THRESHOLD_DP.dp) {
        CompactStripWidget(render)
    } else {
        ExpandedTransparentWidget(render)
    }
}

@Composable
private fun CompactStripWidget(render: WidgetRenderState) {
    Row(
        modifier =
            GlanceModifier
                .fillMaxSize()
                .clickable(actionStartActivity<MainActivity>())
                .padding(horizontal = STRIP_PAD_H_DP.dp, vertical = STRIP_PAD_V_DP.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WidgetRingColumn(render.sleepBitmap, render.sleepLabel, RING_STRIP_DP.dp, GlanceModifier.defaultWeight())
        WidgetRingColumn(render.recoveryBitmap, render.recoveryLabel, RING_STRIP_DP.dp, GlanceModifier.defaultWeight())
        WidgetRingColumn(render.strainBitmap, render.strainLabel, RING_STRIP_DP.dp, GlanceModifier.defaultWeight())
    }
}

@Composable
private fun ExpandedTransparentWidget(render: WidgetRenderState) {
    Column(
        modifier =
            GlanceModifier
                .fillMaxSize()
                .clickable(actionStartActivity<MainActivity>())
                .padding(horizontal = EXPANDED_PAD_H_DP.dp, vertical = EXPANDED_PAD_V_DP.dp),
    ) {
        WidgetHeaderRow(render.dateText, render.refreshLabel)
        Spacer(modifier = GlanceModifier.defaultWeight())
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WidgetRingColumn(render.sleepBitmap, render.sleepLabel, RING_EXPANDED_DP.dp, GlanceModifier.defaultWeight())
            WidgetRingColumn(render.recoveryBitmap, render.recoveryLabel, RING_EXPANDED_DP.dp, GlanceModifier.defaultWeight())
            WidgetRingColumn(render.strainBitmap, render.strainLabel, RING_EXPANDED_DP.dp, GlanceModifier.defaultWeight())
        }
        Spacer(modifier = GlanceModifier.defaultWeight())
        render.optimalText?.let { optimal ->
            WidgetFooterPill(optimal)
        }
    }
}

@Composable
private fun WidgetHeaderRow(
    dateText: String,
    refreshLabel: String,
) {
    Row(
        modifier = GlanceModifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier =
                GlanceModifier
                    .cornerRadius(PILL_CORNER_DP.dp)
                    .background(ColorProvider(WIDGET_PILL_BG))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
        ) {
            Text(
                text = dateText,
                style =
                    TextStyle(
                        color = ColorProvider(WIDGET_TEXT_HIGH),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                    ),
            )
        }
        Spacer(modifier = GlanceModifier.defaultWeight())
        Box(
            modifier =
                GlanceModifier
                    .cornerRadius(PILL_CORNER_DP.dp)
                    .background(ColorProvider(WIDGET_ACCENT_PILL_BG))
                    .clickable(actionRunCallback<RefreshWidgetAction>())
                    .padding(horizontal = 9.dp, vertical = 3.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = refreshLabel,
                style =
                    TextStyle(
                        color = ColorProvider(WIDGET_ACCENT),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                    ),
            )
        }
    }
}

@Composable
private fun WidgetFooterPill(optimalText: String) {
    Box(
        modifier =
            GlanceModifier
                .fillMaxWidth()
                .cornerRadius(PILL_CORNER_DP.dp)
                .background(ColorProvider(WIDGET_PILL_BG))
                .padding(horizontal = 10.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = optimalText,
            style =
                TextStyle(
                    color = ColorProvider(WIDGET_STRAIN_TEXT),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                ),
            maxLines = 1,
        )
    }
}

@Composable
private fun WidgetRingColumn(
    bitmap: Bitmap,
    label: String,
    ringSize: Dp,
    modifier: GlanceModifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            provider = ImageProvider(bitmap),
            contentDescription = label,
            modifier = GlanceModifier.size(ringSize),
        )
        Spacer(modifier = GlanceModifier.height(3.dp))
        Text(
            text = label,
            style =
                TextStyle(
                    color = ColorProvider(WIDGET_TEXT_HIGH),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                ),
            maxLines = 1,
        )
    }
}

class MarginGlanceWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MarginGlanceWidget()
}

class RefreshWidgetAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val entryPoint = EntryPointAccessors.fromApplication(context.applicationContext, WidgetEntryPoint::class.java)
        entryPoint.syncScheduler().triggerManualSync()
        runCatching { entryPoint.widgetUpdater().refreshFromRepository() }
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface WidgetEntryPoint {
    fun syncScheduler(): SyncScheduler

    fun widgetUpdater(): WidgetUpdater
}

private val WIDGET_PILL_BG = Color(0x80101518)
private val WIDGET_TEXT_HIGH = Color(0xFFE6EAEC)
private val WIDGET_ACCENT = Color(0xFF00F19F)
private val WIDGET_ACCENT_PILL_BG = Color(0x9912322A)
private val WIDGET_STRAIN_TEXT = Color(0xFF56B6F2)
private const val PILL_CORNER_DP = 10
private const val STRIP_PAD_H_DP = 6
private const val STRIP_PAD_V_DP = 4
private const val EXPANDED_PAD_H_DP = 10
private const val EXPANDED_PAD_V_DP = 8
private const val RING_STRIP_DP = 52
private const val RING_EXPANDED_DP = 68
private const val EXPANDED_HEIGHT_THRESHOLD_DP = 120
