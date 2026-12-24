package com.stridecircuit.paceplot.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.stridecircuit.paceplot.domain.LatLngPoint
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

private const val STYLE_OPENFREEMAP_LIBERTY = "https://tiles.openfreemap.org/styles/liberty"
private const val STYLE_OPENFREEMAP_DARK = "https://tiles.openfreemap.org/styles/dark"

private const val PREVIEW_ROUTES_SOURCE_ID = "paceplot-preview-routes-source"
private const val PREVIEW_ROUTES_LAYER_ID = "paceplot-preview-routes-layer"
private const val ROUTE_SOURCE_ID = "paceplot-route-source"
private const val ROUTE_GLOW_LAYER_ID = "paceplot-route-glow"
private const val ROUTE_CASING_LAYER_ID = "paceplot-route-casing"
private const val ROUTE_CORE_LAYER_ID = "paceplot-route-core"
private const val BREADCRUMB_SOURCE_ID = "paceplot-breadcrumb-source"
private const val BREADCRUMB_CASING_LAYER_ID = "paceplot-breadcrumb-casing"
private const val BREADCRUMB_CORE_LAYER_ID = "paceplot-breadcrumb-core"
private const val WAYPOINTS_SOURCE_ID = "paceplot-waypoints-source"
private const val WAYPOINTS_HALO_LAYER_ID = "paceplot-waypoints-halo"
private const val WAYPOINTS_CIRCLE_LAYER_ID = "paceplot-waypoints-circle"
private const val WAYPOINTS_LABEL_LAYER_ID = "paceplot-waypoints-label"
private const val RUNNER_SOURCE_ID = "paceplot-runner-source"
private const val RUNNER_HALO_LAYER_ID = "paceplot-runner-halo"
private const val RUNNER_LAYER_ID = "paceplot-runner-circle"

/**
 * Full-bleed MapLibre Native vector map with adaptive Day (Liberty) & Night (Dark) vector styles,
 * bottom-sheet-aware camera padding, alternate AI loop previews, white/obsidian-cased Terracotta
 * active route, live Emerald GPS completed breadcrumb trail, and numbered Amber waypoint pins.
 */
@Composable
fun MapLibreMapView(
    center: LatLngPoint,
    routePath: List<LatLngPoint>,
    alternatePaths: List<List<LatLngPoint>> = emptyList(),
    breadcrumbPath: List<LatLngPoint> = emptyList(),
    runnerPoint: LatLngPoint?,
    customWaypoints: List<LatLngPoint> = emptyList(),
    isDarkMap: Boolean = false,
    bottomPaddingPx: Int = 220,
    isEditRouteMode: Boolean = false,
    onMapTap: (LatLngPoint) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mapView = remember { MapView(context) }
    var mapLibreMap by remember { mutableStateOf<MapLibreMap?>(null) }
    var styleReadyVersion by remember { mutableStateOf(0) }
    var loadedStyleUri by remember { mutableStateOf("") }

    val targetStyleUri = if (isDarkMap) STYLE_OPENFREEMAP_DARK else STYLE_OPENFREEMAP_LIBERTY
    val latestEditMode by rememberUpdatedState(isEditRouteMode)
    val latestOnMapTap by rememberUpdatedState(onMapTap)

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                Lifecycle.Event.ON_DESTROY -> mapView.onDestroy()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onDestroy()
        }
    }

    // Switch Day / Night vector tile style smoothly whenever targetStyleUri changes
    LaunchedEffect(mapLibreMap, targetStyleUri) {
        val map = mapLibreMap ?: return@LaunchedEffect
        if (loadedStyleUri == targetStyleUri) return@LaunchedEffect
        loadedStyleUri = targetStyleUri
        map.setStyle(Style.Builder().fromUri(targetStyleUri)) { style ->
            initOverlayLayers(style, isDarkMap)
            styleReadyVersion++
        }
    }

    LaunchedEffect(
        mapLibreMap,
        styleReadyVersion,
        routePath,
        alternatePaths,
        breadcrumbPath,
        runnerPoint,
        center,
        customWaypoints,
        isEditRouteMode,
        bottomPaddingPx
    ) {
        val map = mapLibreMap ?: return@LaunchedEffect
        val style = map.style ?: return@LaunchedEffect
        if (styleReadyVersion == 0) return@LaunchedEffect

        updatePreviewRoutesOverlay(style, if (isEditRouteMode) emptyList() else alternatePaths)
        updateLineSource(style, ROUTE_SOURCE_ID, routePath)
        updateLineSource(style, BREADCRUMB_SOURCE_ID, breadcrumbPath)
        updateWaypointsOverlay(style, customWaypoints)
        updateRunnerPuck(style, runnerPoint ?: routePath.firstOrNull() ?: center)

        val topPad = 170
        val sidePad = 84
        val botPad = if (isEditRouteMode) 190 else bottomPaddingPx.coerceAtLeast(120)

        if (runnerPoint != null) {
            map.animateCamera(
                CameraUpdateFactory.newLatLngPadding(
                    LatLng(runnerPoint.lat, runnerPoint.lng),
                    0.0,
                    topPad.toDouble(),
                    0.0,
                    botPad.toDouble()
                )
            )
        } else if (!isEditRouteMode && routePath.size >= 2) {
            val boundsBuilder = LatLngBounds.Builder()
            routePath.forEach { boundsBuilder.include(LatLng(it.lat, it.lng)) }
            try {
                map.animateCamera(
                    CameraUpdateFactory.newLatLngBounds(
                        boundsBuilder.build(),
                        sidePad,
                        topPad,
                        sidePad,
                        botPad
                    )
                )
            } catch (_: Exception) {
                map.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(center.lat, center.lng), 14.0))
            }
        } else if (!isEditRouteMode) {
            map.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(center.lat, center.lng), 14.0))
        }
    }

    AndroidView(
        factory = {
            mapView.apply {
                getMapAsync { map ->
                    mapLibreMap = map
                    map.uiSettings.isCompassEnabled = false
                    map.uiSettings.isAttributionEnabled = false
                    map.uiSettings.isLogoEnabled = false
                    map.uiSettings.isRotateGesturesEnabled = true
                    map.uiSettings.isTiltGesturesEnabled = false
                    map.addOnMapClickListener { latLng ->
                        if (latestEditMode) {
                            latestOnMapTap(LatLngPoint(latLng.latitude, latLng.longitude))
                            true
                        } else {
                            false
                        }
                    }
                }
            }
        },
        modifier = modifier
    )
}

private fun initOverlayLayers(style: Style, isDarkMap: Boolean) {
    val casingColor = if (isDarkMap) "#0B0C0E" else "#FFFFFF"
    val previewColor = if (isDarkMap) "#94A3B8" else "#64748B"

    // 1. Alternate AI route previews
    if (style.getSource(PREVIEW_ROUTES_SOURCE_ID) == null) {
        style.addSource(GeoJsonSource(PREVIEW_ROUTES_SOURCE_ID))
    }
    if (style.getLayer(PREVIEW_ROUTES_LAYER_ID) == null) {
        style.addLayer(
            LineLayer(PREVIEW_ROUTES_LAYER_ID, PREVIEW_ROUTES_SOURCE_ID).withProperties(
                PropertyFactory.lineColor(previewColor),
                PropertyFactory.lineOpacity(if (isDarkMap) 0.50f else 0.42f),
                PropertyFactory.lineWidth(3.5f),
                PropertyFactory.lineDasharray(arrayOf(2.0f, 1.5f)),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
            )
        )
    }

    // 2. Active selected route: luminous glow + contrast casing + vibrant Terracotta core
    if (style.getSource(ROUTE_SOURCE_ID) == null) {
        style.addSource(GeoJsonSource(ROUTE_SOURCE_ID))
    }
    if (style.getLayer(ROUTE_GLOW_LAYER_ID) == null) {
        style.addLayer(
            LineLayer(ROUTE_GLOW_LAYER_ID, ROUTE_SOURCE_ID).withProperties(
                PropertyFactory.lineColor("#FF6B35"),
                PropertyFactory.lineOpacity(if (isDarkMap) 0.34f else 0.22f),
                PropertyFactory.lineWidth(16f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
            )
        )
    }
    if (style.getLayer(ROUTE_CASING_LAYER_ID) == null) {
        style.addLayer(
            LineLayer(ROUTE_CASING_LAYER_ID, ROUTE_SOURCE_ID).withProperties(
                PropertyFactory.lineColor(casingColor),
                PropertyFactory.lineOpacity(0.92f),
                PropertyFactory.lineWidth(7.6f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
            )
        )
    }
    if (style.getLayer(ROUTE_CORE_LAYER_ID) == null) {
        style.addLayer(
            LineLayer(ROUTE_CORE_LAYER_ID, ROUTE_SOURCE_ID).withProperties(
                PropertyFactory.lineColor("#E15A2B"),
                PropertyFactory.lineWidth(5.0f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
            )
        )
    }

    // 3. Live GPS completed breadcrumb trail (emerald over planned route)
    if (style.getSource(BREADCRUMB_SOURCE_ID) == null) {
        style.addSource(GeoJsonSource(BREADCRUMB_SOURCE_ID))
    }
    if (style.getLayer(BREADCRUMB_CASING_LAYER_ID) == null) {
        style.addLayer(
            LineLayer(BREADCRUMB_CASING_LAYER_ID, BREADCRUMB_SOURCE_ID).withProperties(
                PropertyFactory.lineColor(casingColor),
                PropertyFactory.lineOpacity(0.95f),
                PropertyFactory.lineWidth(8.2f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
            )
        )
    }
    if (style.getLayer(BREADCRUMB_CORE_LAYER_ID) == null) {
        style.addLayer(
            LineLayer(BREADCRUMB_CORE_LAYER_ID, BREADCRUMB_SOURCE_ID).withProperties(
                PropertyFactory.lineColor("#10B981"),
                PropertyFactory.lineWidth(5.4f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
            )
        )
    }

    // 4. Numbered custom Reshape waypoints
    if (style.getSource(WAYPOINTS_SOURCE_ID) == null) {
        style.addSource(GeoJsonSource(WAYPOINTS_SOURCE_ID))
    }
    if (style.getLayer(WAYPOINTS_HALO_LAYER_ID) == null) {
        style.addLayer(
            CircleLayer(WAYPOINTS_HALO_LAYER_ID, WAYPOINTS_SOURCE_ID).withProperties(
                PropertyFactory.circleColor("#F59E0B"),
                PropertyFactory.circleOpacity(0.30f),
                PropertyFactory.circleRadius(18f)
            )
        )
    }
    if (style.getLayer(WAYPOINTS_CIRCLE_LAYER_ID) == null) {
        style.addLayer(
            CircleLayer(WAYPOINTS_CIRCLE_LAYER_ID, WAYPOINTS_SOURCE_ID).withProperties(
                PropertyFactory.circleColor("#F59E0B"),
                PropertyFactory.circleRadius(11.5f),
                PropertyFactory.circleStrokeColor("#FFFFFF"),
                PropertyFactory.circleStrokeWidth(2.8f)
            )
        )
    }
    if (style.getLayer(WAYPOINTS_LABEL_LAYER_ID) == null) {
        style.addLayer(
            SymbolLayer(WAYPOINTS_LABEL_LAYER_ID, WAYPOINTS_SOURCE_ID).withProperties(
                PropertyFactory.textField("{pinNumber}"),
                PropertyFactory.textColor("#FFFFFF"),
                PropertyFactory.textSize(12f),
                PropertyFactory.textAllowOverlap(true),
                PropertyFactory.textIgnorePlacement(true)
            )
        )
    }

    // 5. Start / Live Runner GPS Puck
    if (style.getSource(RUNNER_SOURCE_ID) == null) {
        style.addSource(GeoJsonSource(RUNNER_SOURCE_ID))
    }
    if (style.getLayer(RUNNER_HALO_LAYER_ID) == null) {
        style.addLayer(
            CircleLayer(RUNNER_HALO_LAYER_ID, RUNNER_SOURCE_ID).withProperties(
                PropertyFactory.circleColor("#10B981"),
                PropertyFactory.circleOpacity(0.28f),
                PropertyFactory.circleRadius(17f)
            )
        )
    }
    if (style.getLayer(RUNNER_LAYER_ID) == null) {
        style.addLayer(
            CircleLayer(RUNNER_LAYER_ID, RUNNER_SOURCE_ID).withProperties(
                PropertyFactory.circleColor("#10B981"),
                PropertyFactory.circleRadius(8.5f),
                PropertyFactory.circleStrokeColor("#FFFFFF"),
                PropertyFactory.circleStrokeWidth(3f)
            )
        )
    }
}

private fun updatePreviewRoutesOverlay(style: Style, alternatePaths: List<List<LatLngPoint>>) {
    val source = style.getSourceAs<GeoJsonSource>(PREVIEW_ROUTES_SOURCE_ID) ?: return
    val features = alternatePaths
        .filter { it.size >= 2 }
        .map { path ->
            Feature.fromGeometry(LineString.fromLngLats(path.map { Point.fromLngLat(it.lng, it.lat) }))
        }
    source.setGeoJson(FeatureCollection.fromFeatures(features))
}

private fun updateLineSource(style: Style, sourceId: String, path: List<LatLngPoint>) {
    val source = style.getSourceAs<GeoJsonSource>(sourceId) ?: return
    if (path.size < 2) {
        source.setGeoJson(Feature.fromGeometry(LineString.fromLngLats(emptyList())))
        return
    }
    val points = path.map { Point.fromLngLat(it.lng, it.lat) }
    source.setGeoJson(Feature.fromGeometry(LineString.fromLngLats(points)))
}

private fun updateWaypointsOverlay(style: Style, waypoints: List<LatLngPoint>) {
    val source = style.getSourceAs<GeoJsonSource>(WAYPOINTS_SOURCE_ID) ?: return
    val features = waypoints.mapIndexed { idx, pt ->
        Feature.fromGeometry(Point.fromLngLat(pt.lng, pt.lat)).apply {
            addStringProperty("pinNumber", (idx + 1).toString())
        }
    }
    source.setGeoJson(FeatureCollection.fromFeatures(features))
}

private fun updateRunnerPuck(style: Style, point: LatLngPoint) {
    val source = style.getSourceAs<GeoJsonSource>(RUNNER_SOURCE_ID) ?: return
    source.setGeoJson(Feature.fromGeometry(Point.fromLngLat(point.lng, point.lat)))
}
