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
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

private const val STYLE_OPENFREEMAP_LIBERTY = "https://tiles.openfreemap.org/styles/liberty"
private const val ROUTE_SOURCE_ID = "paceplot-route-source"
private const val ROUTE_GLOW_LAYER_ID = "paceplot-route-glow"
private const val ROUTE_CORE_LAYER_ID = "paceplot-route-core"
private const val WAYPOINTS_SOURCE_ID = "paceplot-waypoints-source"
private const val WAYPOINTS_LAYER_ID = "paceplot-waypoints-circle"
private const val RUNNER_SOURCE_ID = "paceplot-runner-source"
private const val RUNNER_LAYER_ID = "paceplot-runner-circle"

/**
 * Interactive MapLibre Native vector map rendering OpenStreetMap tiles ($0/mo, zero API key),
 * Pace Plot's glowing Terracotta route polyline, custom editable via-waypoint pins,
 * and the live runner GPS puck.
 */
@Composable
fun MapLibreMapView(
    center: LatLngPoint,
    routePath: List<LatLngPoint>,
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

    LaunchedEffect(mapLibreMap, styleReady, routePath, runnerPoint, center, customWaypoints) {
        val map = mapLibreMap ?: return@LaunchedEffect
        val style = map.style ?: return@LaunchedEffect
        if (!styleReady) return@LaunchedEffect

        updateRouteOverlay(style, routePath)
        updateWaypointsOverlay(style, customWaypoints)
        updateRunnerPuck(style, runnerPoint ?: routePath.firstOrNull() ?: center)

        if (runnerPoint != null) {
            map.animateCamera(
                CameraUpdateFactory.newLatLngZoom(LatLng(runnerPoint.lat, runnerPoint.lng), 15.5)
            )
        } else if (routePath.size >= 2) {
            val boundsBuilder = LatLngBounds.Builder()
            routePath.forEach { boundsBuilder.include(LatLng(it.lat, it.lng)) }
            try {
                map.animateCamera(CameraUpdateFactory.newLatLngBounds(boundsBuilder.build(), 96))
            } catch (_: Exception) {
                map.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(center.lat, center.lng), 14.0))
            }
        } else {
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
    if (style.getSource(ROUTE_SOURCE_ID) == null) {
        style.addSource(GeoJsonSource(ROUTE_SOURCE_ID))
    }
    if (style.getLayer(ROUTE_GLOW_LAYER_ID) == null) {
        style.addLayer(
            LineLayer(ROUTE_GLOW_LAYER_ID, ROUTE_SOURCE_ID).withProperties(
                PropertyFactory.lineColor("#E15A2B"),
                PropertyFactory.lineOpacity(0.28f),
                PropertyFactory.lineWidth(12f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
            )
        )
    }
    if (style.getLayer(ROUTE_CORE_LAYER_ID) == null) {
        style.addLayer(
            LineLayer(ROUTE_CORE_LAYER_ID, ROUTE_SOURCE_ID).withProperties(
                PropertyFactory.lineColor("#E15A2B"),
                PropertyFactory.lineWidth(5f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
            )
        )
    }
    if (style.getSource(WAYPOINTS_SOURCE_ID) == null) {
        style.addSource(GeoJsonSource(WAYPOINTS_SOURCE_ID))
    }
    if (style.getLayer(WAYPOINTS_LAYER_ID) == null) {
        style.addLayer(
            CircleLayer(WAYPOINTS_LAYER_ID, WAYPOINTS_SOURCE_ID).withProperties(
                PropertyFactory.circleColor("#F59E0B"),
                PropertyFactory.circleRadius(8.5f),
                PropertyFactory.circleStrokeColor("#FFFFFF"),
                PropertyFactory.circleStrokeWidth(3f)
            )
        )
    }
    if (style.getSource(RUNNER_SOURCE_ID) == null) {
        style.addSource(GeoJsonSource(RUNNER_SOURCE_ID))
    }
    if (style.getLayer(RUNNER_LAYER_ID) == null) {
        style.addLayer(
            CircleLayer(RUNNER_LAYER_ID, RUNNER_SOURCE_ID).withProperties(
                PropertyFactory.circleColor("#10B981"),
                PropertyFactory.circleRadius(8f),
                PropertyFactory.circleStrokeColor("#FFFFFF"),
                PropertyFactory.circleStrokeWidth(3f)
            )
        )
    }
}

private fun updateRouteOverlay(style: Style, routePath: List<LatLngPoint>) {
    val source = style.getSourceAs<GeoJsonSource>(ROUTE_SOURCE_ID) ?: return
    if (routePath.size < 2) {
        source.setGeoJson(Feature.fromGeometry(LineString.fromLngLats(emptyList())))
        return
    }
    val points = routePath.map { Point.fromLngLat(it.lng, it.lat) }
    source.setGeoJson(Feature.fromGeometry(LineString.fromLngLats(points)))
}

private fun updateWaypointsOverlay(style: Style, waypoints: List<LatLngPoint>) {
    val source = style.getSourceAs<GeoJsonSource>(WAYPOINTS_SOURCE_ID) ?: return
    val features = waypoints.map { Feature.fromGeometry(Point.fromLngLat(it.lng, it.lat)) }
    source.setGeoJson(FeatureCollection.fromFeatures(features))
}

private fun updateRunnerPuck(style: Style, point: LatLngPoint) {
    val source = style.getSourceAs<GeoJsonSource>(RUNNER_SOURCE_ID) ?: return
    source.setGeoJson(Feature.fromGeometry(Point.fromLngLat(point.lng, point.lat)))
}
