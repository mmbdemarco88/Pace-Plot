package com.stridecircuit.paceplot.ui.components

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.FileProvider
import com.stridecircuit.paceplot.domain.CompletedRunSummary
import com.stridecircuit.paceplot.domain.GpsMathEngine
import com.stridecircuit.paceplot.domain.LatLngPoint
import com.stridecircuit.paceplot.domain.UnitSystem
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min

/**
 * Renders a crisp 1080x1350 social-ready PNG share card featuring the runner's actual
 * GPS route trace in glowing Terracotta/Emerald on an Obsidian canvas, hero metrics,
 * and unlocked badges.
 */
object RunShareCardRenderer {

    private const val WIDTH = 1080
    private const val HEIGHT = 1350

    fun createShareIntent(
        context: Context,
        summary: CompletedRunSummary,
        unitSystem: UnitSystem
    ): Intent {
        val distText = unitSystem.formatDistance(summary.distanceMiles)
        val paceText = unitSystem.formatPaceFromSecondsPerMile(summary.avgPaceSecondsPerMile) + unitSystem.paceUnit
        val durationText = GpsMathEngine.formatElapsedTime(summary.durationSeconds)
        val badgeLine = if (summary.newlyUnlockedBadges.isNotEmpty()) {
            "\nUnlocked: " + summary.newlyUnlockedBadges.joinToString(", ") { it.title }
        } else {
            ""
        }
        val caption = "Just finished ${summary.routeTitle} on Pace Plot!\n" +
            "$distText • $durationText • $paceText • ${summary.calories} kcal$badgeLine\n" +
            "https://stridecircuit.com"

        return try {
            val bitmap = renderBitmap(summary, unitSystem)
            val shareDir = File(context.cacheDir, "shares").apply { mkdirs() }
            val outFile = File(shareDir, "paceplot_run_${System.currentTimeMillis()}.png")
            FileOutputStream(outFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
            }
            bitmap.recycle()

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile
            )
            Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, caption)
                putExtra(Intent.EXTRA_SUBJECT, "Pace Plot Run: ${summary.routeTitle}")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } catch (_: Exception) {
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, caption)
            }
        }
    }

    internal fun renderBitmap(
        summary: CompletedRunSummary,
        unitSystem: UnitSystem
    ): Bitmap {
        val bmp = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        // 1. Deep Obsidian radial background
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                WIDTH * 0.5f,
                HEIGHT * 0.38f,
                WIDTH * 0.85f,
                intArrayOf(
                    Color.parseColor("#241713"),
                    Color.parseColor("#12151B"),
                    Color.parseColor("#0B0C0E")
                ),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), bgPaint)

        // 2. Subtle topographic rings behind route map
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = Color.parseColor("#1AE15A2B")
        }
        canvas.drawCircle(WIDTH * 0.5f, 470f, 210f, ringPaint)
        canvas.drawCircle(WIDTH * 0.5f, 470f, 305f, ringPaint)

        // 3. Brand Header Pill
        val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#26E15A2B")
        }
        canvas.drawRoundRect(RectF(72f, 68f, 390f, 128f), 30f, 30f, pillPaint)

        val brandTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FF7A45")
            textSize = 30f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.08f
        }
        canvas.drawText("PACE PLOT • SAFE RUN", 100f, 108f, brandTextPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FBF9F7")
            textSize = 52f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val cleanTitle = if (summary.routeTitle.length > 28) {
            summary.routeTitle.take(26) + "…"
        } else {
            summary.routeTitle
        }
        canvas.drawText(cleanTitle, 72f, 198f, titlePaint)

        // 4. Route Map Frame & Glowing Vector Trace
        val mapBox = RectF(72f, 240f, WIDTH - 72f, 760f)
        val mapCardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#161A22")
        }
        val mapBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
            color = Color.parseColor("#2A313D")
        }
        canvas.drawRoundRect(mapBox, 44f, 44f, mapCardPaint)
        canvas.drawRoundRect(mapBox, 44f, 44f, mapBorderPaint)

        drawRouteTrace(canvas, summary.tracePath, RectF(132f, 296f, WIDTH - 132f, 704f))

        // 5. Hero Metrics Grid (Distance, Pace, Time, Calories)
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#94A3B8")
            textSize = 26f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            letterSpacing = 0.08f
        }
        val heroValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FBF9F7")
            textSize = 86f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val accentUnitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E15A2B")
            textSize = 34f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }

        // Row 1: Distance & Avg Pace
        val distVal = unitSystem.formatDistanceValueOnly(summary.distanceMiles)
        canvas.drawText("DISTANCE", 84f, 842f, labelPaint)
        canvas.drawText(distVal, 84f, 938f, heroValuePaint)
        canvas.drawText(unitSystem.distanceUnit.uppercase(), 84f + heroValuePaint.measureText(distVal) + 16f, 938f, accentUnitPaint)

        val paceVal = unitSystem.formatPaceFromSecondsPerMile(summary.avgPaceSecondsPerMile)
        canvas.drawText("AVG PACE", 576f, 842f, labelPaint)
        canvas.drawText(paceVal, 576f, 938f, heroValuePaint)
        canvas.drawText(unitSystem.paceUnit, 576f + heroValuePaint.measureText(paceVal) + 12f, 938f, accentUnitPaint)

        // Row 2: Elapsed Time & Calories / HR
        val timeVal = GpsMathEngine.formatElapsedTime(summary.durationSeconds)
        val subValuePaint = Paint(heroValuePaint).apply { textSize = 64f }
        canvas.drawText("DURATION", 84f, 1028f, labelPaint)
        canvas.drawText(timeVal, 84f, 1106f, subValuePaint)

        canvas.drawText("ENERGY & HR", 576f, 1028f, labelPaint)
        canvas.drawText("${summary.calories} kcal • ${summary.avgHeartRate} bpm", 576f, 1106f, Paint(subValuePaint).apply { textSize = 42f })

        // 6. Unlocked Badges Banner or Verified SafeGuard Footer
        val footerBox = RectF(72f, 1170f, WIDTH - 72f, 1278f)
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1D2624")
        }
        canvas.drawRoundRect(footerBox, 28f, 28f, footerPaint)

        val emeraldTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#10B981")
            textSize = 32f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val footerMsg = if (summary.newlyUnlockedBadges.isNotEmpty()) {
            "★ UNLOCKED: " + summary.newlyUnlockedBadges.joinToString(" • ") { it.title }
        } else {
            "✓ VERIFIED SAFE LOOP • STRIDECIRCUIT.COM"
        }
        canvas.drawText(footerMsg.take(44), 108f, 1236f, emeraldTextPaint)

        return bmp
    }

    private fun drawRouteTrace(canvas: Canvas, trace: List<LatLngPoint>, bounds: RectF) {
        if (trace.size < 2) {
            // Clean stylized loop emblem fallback
            val cx = bounds.centerX()
            val cy = bounds.centerY()
            val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 28f
                color = Color.parseColor("#38E15A2B")
            }
            val core = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 11f
                color = Color.parseColor("#E15A2B")
            }
            canvas.drawCircle(cx, cy, 130f, glow)
            canvas.drawCircle(cx, cy, 130f, core)
            return
        }

        val minLat = trace.minOf { it.lat }
        val maxLat = trace.maxOf { it.lat }
        val minLng = trace.minOf { it.lng }
        val maxLng = trace.maxOf { it.lng }

        val latSpan = max(1e-5, maxLat - minLat)
        val lngSpan = max(1e-5, maxLng - minLng)
        val scale = min(bounds.width() / lngSpan.toFloat(), bounds.height() / latSpan.toFloat())

        val drawnWidth = (lngSpan * scale).toFloat()
        val drawnHeight = (latSpan * scale).toFloat()
        val offsetX = bounds.left + (bounds.width() - drawnWidth) / 2f
        val offsetY = bounds.top + (bounds.height() - drawnHeight) / 2f

        fun toScreenX(lng: Double): Float = offsetX + ((lng - minLng) * scale).toFloat()
        fun toScreenY(lat: Double): Float = offsetY + drawnHeight - ((lat - minLat) * scale).toFloat()

        val path = Path()
        trace.forEachIndexed { idx, pt ->
            val x = toScreenX(pt.lng)
            val y = toScreenY(pt.lat)
            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }

        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 28f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            color = Color.parseColor("#42E15A2B")
        }
        val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 11f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            shader = LinearGradient(
                bounds.left,
                bounds.top,
                bounds.right,
                bounds.bottom,
                Color.parseColor("#FF7A45"),
                Color.parseColor("#10B981"),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawPath(path, glowPaint)
        canvas.drawPath(path, corePaint)

        // Start/Finish emerald beacon dot
        val startX = toScreenX(trace.first().lng)
        val startY = toScreenY(trace.first().lat)
        canvas.drawCircle(startX, startY, 18f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        canvas.drawCircle(startX, startY, 12f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#10B981") })
    }
}
