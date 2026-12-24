package com.stridecircuit.paceplot.service

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import com.stridecircuit.paceplot.domain.GpsMathEngine
import com.stridecircuit.paceplot.domain.PlannedRoute
import com.stridecircuit.paceplot.domain.WatchEcosystem
import java.io.File

data class InstalledWatchApps(
    val garminConnect: Boolean = false,
    val samsungHealth: Boolean = false,
    val galaxyWearable: Boolean = false,
    val wearOs: Boolean = false,
    val fitbit: Boolean = false,
    val googleFit: Boolean = false
)

/**
 * Generates course-ready GPX 1.1 files (with turn waypoints & trackpoints) and builds targeted
 * handoff intents for Garmin Connect, Samsung Health, and universal watch companion apps.
 */
object WatchCourseExporter {

    private const val GPX_MIME_TYPE = "application/gpx+xml"

    fun detectInstalledApps(context: Context): InstalledWatchApps {
        val pm = context.packageManager
        return InstalledWatchApps(
            garminConnect = isPackageInstalled(pm, WatchEcosystem.PKG_GARMIN_CONNECT),
            samsungHealth = isPackageInstalled(pm, WatchEcosystem.PKG_SAMSUNG_HEALTH),
            galaxyWearable = isPackageInstalled(pm, WatchEcosystem.PKG_GALAXY_WEARABLE),
            wearOs = isPackageInstalled(pm, WatchEcosystem.PKG_WEAR_OS),
            fitbit = isPackageInstalled(pm, WatchEcosystem.PKG_FITBIT),
            googleFit = isPackageInstalled(pm, WatchEcosystem.PKG_GOOGLE_FIT)
        )
    }

    private fun isPackageInstalled(pm: PackageManager, packageName: String): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(packageName, 0)
            }
            true
        }.getOrDefault(false)
    }

    fun writeRouteGpxFile(context: Context, route: PlannedRoute): Pair<File, Uri> {
        val gpxXml = GpsMathEngine.exportRouteToGpx(route)
        val gpxDir = File(context.cacheDir, "gpx").apply { mkdirs() }
        val baseName = route.title.lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifBlank { "paceplot_safe_loop" }
            .take(48)
        val file = File(gpxDir, "$baseName.gpx")
        file.writeText(gpxXml)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return file to uri
    }

    fun createGarminConnectCourseIntent(context: Context, route: PlannedRoute): Intent {
        val (_, uri) = writeRouteGpxFile(context, route)
        val pm = context.packageManager
        val installed = isPackageInstalled(pm, WatchEcosystem.PKG_GARMIN_CONNECT)

        if (installed) {
            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, GPX_MIME_TYPE)
                setPackage(WatchEcosystem.PKG_GARMIN_CONNECT)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            if (viewIntent.resolveActivity(pm) != null) {
                return viewIntent
            }

            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = GPX_MIME_TYPE
                setPackage(WatchEcosystem.PKG_GARMIN_CONNECT)
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Pace Plot Course: ${route.title}")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            if (sendIntent.resolveActivity(pm) != null) {
                return sendIntent
            }
        }

        return createChooserFallback(
            uri = uri,
            route = route,
            chooserTitle = "Send Course to Garmin Connect"
        )
    }

    fun createSamsungHealthGpxIntent(context: Context, route: PlannedRoute): Intent {
        val (_, uri) = writeRouteGpxFile(context, route)
        val pm = context.packageManager
        if (isPackageInstalled(pm, WatchEcosystem.PKG_SAMSUNG_HEALTH)) {
            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, GPX_MIME_TYPE)
                setPackage(WatchEcosystem.PKG_SAMSUNG_HEALTH)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            if (viewIntent.resolveActivity(pm) != null) {
                return viewIntent
            }
        }
        return createChooserFallback(
            uri = uri,
            route = route,
            chooserTitle = "Open GPX in Samsung Health / Watch App"
        )
    }

    fun createUniversalGpxShareIntent(context: Context, route: PlannedRoute): Intent {
        val (_, uri) = writeRouteGpxFile(context, route)
        return createChooserFallback(
            uri = uri,
            route = route,
            chooserTitle = "Export GPX Route"
        )
    }

    private fun createChooserFallback(uri: Uri, route: PlannedRoute, chooserTitle: String): Intent {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = GPX_MIME_TYPE
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Pace Plot Route: ${route.title}")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(shareIntent, chooserTitle).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}
