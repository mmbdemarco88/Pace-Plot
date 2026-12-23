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
 * Interactive MapLibre Native vector map rendering OpenStreetMap tiles ($0/mo, zero API key),
 * alternate AI loop previews, crisp white-cased Terracotta active route, live Emerald GPS
 * completed breadcrumb trail, numbered Amber editable waypoint pins, and Start/Live Runner puck.
 */
@Composable
fun MapLibreMapView(
    center: LatLngPoint,
    routePath: List<LatLngPoint>,
    alternatePaths: List<List<LatLngPoint>> = emptyList(),
    breadcrumbPath: List<LatLngPoint> = emptyList(),
    runnerPoint: LatLngPoint?,
    customWaypoints: List<LatLngPoint> = emptyList(),
    isEditRouteMode: Boolean = false,
    onMapTap: (LatLngPoint) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mapView = remember { MapView(context) }
    var mapLibreMap by remember { mutableStateOf<MapLibreMap?>(null) }
    var styleReady by remember { mutableStateOf(false) }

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

    LaunchedEffect(
        mapLibreMap,
        styleReady,
        routePath,
        alternatePaths,
        breadcrumbPath,
        runnerPoint,
        center,
        customWaypoints,
        isEditRouteMode
    ) {
        val map = mapLibreMap ?: return@LaunchedEffect
        val style = map.style ?: return@LaunchedEffect
        if (!styleReady) return@LaunchedEffect

        updatePreviewRoutesOverlay(style, if (isEditRouteMode) emptyList() else alternatePaths)
        updateLineSource(style, ROUTE_SOURCE_ID, routePath)
        updateLineSource(style, BREADCRUMB_SOURCE_ID, breadcrumbPath)
        updateWaypointsOverlay(style, customWaypoints)
        updateRunnerPuck(style, runnerPoint ?: routePath.firstOrNull() ?: center)

        if (runnerPoint != null) {
            map.animateCamera(
                CameraUpdateFactory.newLatLngZoom(LatLng(runnerPoint.lat, runnerPoint.lng), 15.8)
            )
        } else if (!isEditRouteMode && routePath.size >= 2) {
            val boundsBuilder = LatLngBounds.Builder()
            routePath.forEach { boundsBuilder.include(LatLng(it.lat, it.lng)) }
            try {
                map.animateCamera(CameraUpdateFactory.newLatLngBounds(boundsBuilder.build(), 110))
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
                    map.uiSettings.isCompassEnabled = true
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
                    map.setStyle(Style.Builder().fromUri(STYLE_OPENFREEMAP_LIBERTY)) { style ->
                        initOverlayLayers(style)
                        styleReady = true
                    }
                }
            }
        },
        modifier = modifier
    )
}

private fun initOverlayLayers(style: Style) {
    // 1. Alternate AI route previews (subtle dashed slate)
    if (style.getSource(PREVIEW_ROUTES_SOURCE_ID) == null) {
        style.addSource(GeoJsonSource(PREVIEW_ROUTES_SOURCE_ID))
    }
    if (style.getLayer(PREVIEW_ROUTES_LAYER_ID) == null) {
        style.addLayer(
            LineLayer(PREVIEW_ROUTES_LAYER_ID, PREVIEW_ROUTES_SOURCE_ID).withProperties(
                PropertyFactory.lineColor("#64748B"),
                PropertyFactory.lineOpacity(0.42f),
                PropertyFactory.lineWidth(3.5f),
                PropertyFactory.lineDasharray(arrayOf(2.0f, 1.5f)),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
            )
        )
    }

    // 2. Active selected route: soft halo + crisp white casing + vibrant Terracotta core
    if (style.getSource(ROUTE_SOURCE_ID) == null) {
        style.addSource(GeoJsonSource(ROUTE_SOURCE_ID))
    }
    if (style.getLayer(ROUTE_GLOW_LAYER_ID) == null) {
        style.addLayer(
            LineLayer(ROUTE_GLOW_LAYER_ID, ROUTE_SOURCE_ID).withProperties(
                PropertyFactory.lineColor("#E15A2B"),
                PropertyFactory.lineOpacity(0.22f),
                PropertyFactory.lineWidth(15f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
            )
        )
    }
    if (style.getLayer(ROUTE_CASING_LAYER_ID) == null) {
        style.addLayer(
            LineLayer(ROUTE_CASING_LAYER_ID, ROUTE_SOURCE_ID).withProperties(
                PropertyFactory.lineColor("#FFFFFF"),
                PropertyFactory.lineOpacity(0.92f),
                PropertyFactory.lineWidth(7.5f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
            )
        )
    }
    if (style.getLayer(ROUTE_CORE_LAYER_ID) == null) {
        style.addLayer(
            LineLayer(ROUTE_CORE_LAYER_ID, ROUTE_SOURCE_ID).withProperties(
                PropertyFactory.lineColor("#E15A2B"),
                PropertyFactory.lineWidth(4.8f),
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
                PropertyFactory.lineColor("#FFFFFF"),
                PropertyFactory.lineOpacity(0.95f),
                PropertyFactory.lineWidth(8.0f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
            )
        )
    }
    if (style.getLayer(BREADCRUMB_CORE_LAYER_ID) == null) {
        style.addLayer(
            LineLayer(BREADCRUMB_CORE_LAYER_ID, BREADCRUMB_SOURCE_ID).withProperties(
                PropertyFactory.lineColor("#10B981"),
                PropertyFactory.lineWidth(5.2f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
            )
        )
    }

    // 4. Numbered custom Reshape waypoints (glow halo + solid amber circle + white number)
    if (style.getSource(WAYPOINTS_SOURCE_ID) == null) {
        style.addSource(GeoJsonSource(WAYPOINTS_SOURCE_ID))
    }
    if (style.getLayer(WAYPOINTS_HALO_LAYER_ID) == null) {
        style.addLayer(
            CircleLayer(WAYPOINTS_HALO_LAYER_ID, WAYPOINTS_SOURCE_ID).withProperties(
                PropertyFactory.circleColor("#F59E0B"),
                PropertyFactory.circleOpacity(0.26f),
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

    // 5. Start / Live Runner GPS Puck (soft emerald pulse halo + solid emerald pin)
    if (style.getSource(RUNNER_SOURCE_ID) == null) {
        style.addSource(GeoJsonSource(RUNNER_SOURCE_ID))
    }
    if (style.getLayer(RUNNER_HALO_LAYER_ID) == null) {
        style.addLayer(
            CircleLayer(RUNNER_HALO_LAYER_ID, RUNNER_SOURCE_ID).withProperties(
                PropertyFactory.circleColor("#10B981"),
                PropertyFactory.circleOpacity(0.24f),
                PropertyFactory.circleRadius(16f)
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
