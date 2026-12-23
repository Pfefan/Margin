package app.margin.app.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.WindowManager
import androidx.core.graphics.createBitmap
import kotlin.math.min
import kotlin.math.sqrt

internal object WidgetRingRenderer {
    fun renderRing(
        context: Context,
        progress: Float,
        ringColorArgb: Int,
        valueText: String,
    ): Bitmap {
        val edgePx = resolveRingEdgePx(context)
        val bitmap = createBitmap(edgePx, edgePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val strokePx = edgePx * STROKE_RATIO
        val pad = strokePx / 2f + 2f
        val radius = edgePx / 2f - pad
        val arcBounds = RectF(pad, pad, edgePx - pad, edgePx - pad)

        // Subtle translucent disc inside each ring keeps values legible over any wallpaper.
        val fillPaint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = RING_INNER_FILL_ARGB
            }
        canvas.drawCircle(edgePx / 2f, edgePx / 2f, radius, fillPaint)

        val trackPaint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = strokePx
                color = TRACK_COLOR_ARGB
                strokeCap = Paint.Cap.ROUND
            }
        canvas.drawArc(arcBounds, 0f, FULL_CIRCLE_DEGREES, false, trackPaint)

        val clamped = progress.coerceIn(0f, 1f)
        if (clamped > 0f) {
            val arcPaint =
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = strokePx
                    color = ringColorArgb
                    strokeCap = Paint.Cap.ROUND
                }
            canvas.drawArc(arcBounds, START_ANGLE_DEGREES, clamped * FULL_CIRCLE_DEGREES, false, arcPaint)
        }

        val textPaint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = VALUE_TEXT_ARGB
                textAlign = Paint.Align.CENTER
                textSize = edgePx * TEXT_SIZE_RATIO
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            }
        val metrics = textPaint.fontMetrics
        val baseline = edgePx / 2f - (metrics.ascent + metrics.descent) / 2f
        canvas.drawText(valueText, edgePx / 2f, baseline, textPaint)
        return bitmap
    }

    internal fun calculateWidgetMemoryCapBytes(context: Context): Long {
        val windowManager = context.getSystemService(WindowManager::class.java)
        val bounds = windowManager?.currentWindowMetrics?.bounds
        val width = bounds?.width()?.takeIf { it > 0 } ?: context.resources.displayMetrics.widthPixels
        val height = bounds?.height()?.takeIf { it > 0 } ?: context.resources.displayMetrics.heightPixels
        return WIDGET_MEMORY_MULTIPLIER * width.toLong() * height.toLong()
    }

    private fun resolveRingEdgePx(context: Context): Int {
        val targetPx = (TARGET_RING_DP * context.resources.displayMetrics.density).toInt()
        val perRingCapBytes = calculateWidgetMemoryCapBytes(context) / DISTINCT_RING_BITMAPS
        val maxEdgeByCap = sqrt((perRingCapBytes / BYTES_PER_ARGB_PIXEL).toDouble()).toInt()
        return min(targetPx, maxEdgeByCap).coerceIn(MIN_RING_PX, MAX_RING_PX)
    }

    private const val TARGET_RING_DP = 76f
    private const val MIN_RING_PX = 72
    private const val MAX_RING_PX = 220
    private const val DISTINCT_RING_BITMAPS = 3L
    private const val WIDGET_MEMORY_MULTIPLIER = 6L
    private const val BYTES_PER_ARGB_PIXEL = 4L
    private const val STROKE_RATIO = 0.095f
    private const val TEXT_SIZE_RATIO = 0.26f
    private const val START_ANGLE_DEGREES = -90f
    private const val FULL_CIRCLE_DEGREES = 360f
    private const val RING_INNER_FILL_ARGB = 0x66101518
    private const val TRACK_COLOR_ARGB = 0x8026323A.toInt()
    private const val VALUE_TEXT_ARGB = 0xFFF2F4F5.toInt()
}
