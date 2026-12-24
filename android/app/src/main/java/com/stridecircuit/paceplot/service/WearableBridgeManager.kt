package com.stridecircuit.paceplot.service

import android.content.Context
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import com.stridecircuit.paceplot.domain.ConnectedWearNode
import com.stridecircuit.paceplot.domain.GpsMathEngine
import com.stridecircuit.paceplot.domain.PlannedRoute
import com.stridecircuit.paceplot.domain.RunTelemetry
import com.stridecircuit.paceplot.domain.UnitSystem
import com.stridecircuit.paceplot.domain.WatchEcosystem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class WearableBridgeState(
    val connectedNodes: List<ConnectedWearNode> = emptyList(),
    val installedApps: InstalledWatchApps = InstalledWatchApps(),
    val isRefreshing: Boolean = false,
    val isSendingRoute: Boolean = false,
    val lastSyncedRouteTitle: String? = null,
    val statusMessage: String = "Checking connected watches..."
) {
    val isGarminConnectInstalled: Boolean get() = installedApps.garminConnect
    val isSamsungHealthInstalled: Boolean get() = installedApps.samsungHealth
    val isFitbitInstalled: Boolean get() = installedApps.fitbit
}

/**
 * Bidirectional Google Play Services Wearable Data Layer bridge connecting Pace Plot phone app
 * to the native `:wear` companion app on Samsung Galaxy Watch and Google Pixel Watch.
 *
 * Every Play Services call is wrapped safely in `runCatching` so phones/emulators without
 * Wear OS APIs never crash.
 */
class WearableBridgeManager(
    context: Context,
    private val onWearHeartRate: (bpm: Int, watchName: String) -> Unit,
    private val onWearCommand: (command: String) -> Unit
) {
    private val appContext = context.applicationContext
    private val nodeClient by lazy { runCatching { Wearable.getNodeClient(appContext) }.getOrNull() }
    private val dataClient by lazy { runCatching { Wearable.getDataClient(appContext) }.getOrNull() }
    private val messageClient by lazy { runCatching { Wearable.getMessageClient(appContext) }.getOrNull() }

    @Volatile
    private var isListening = false

    @Volatile
    private var lastTelemetryPushMs = 0L

    private val _state = MutableStateFlow(
        WearableBridgeState(
            installedApps = WatchCourseExporter.detectInstalledApps(appContext)
        )
    )
    val state: StateFlow<WearableBridgeState> = _state.asStateFlow()

    private val messageListener = MessageClient.OnMessageReceivedListener { event: MessageEvent ->
        val payload = runCatching { event.data.toString(Charsets.UTF_8) }.getOrDefault("")
        when (event.path) {
            PATH_WEAR_HR -> parseWearHrPayload(payload)?.let { (bpm, watchName) ->
                onWearHeartRate(bpm, watchName)
            }
            PATH_WEAR_CMD -> {
                val cmd = payload.trim()
                if (cmd.isNotEmpty()) {
                    onWearCommand(cmd)
                }
            }
        }
    }

    fun startListening() {
        if (isListening) return
        val client = messageClient ?: return
        runCatching {
            client.addListener(messageListener)
            isListening = true
        }
    }

    fun stopListening() {
        if (!isListening) return
        runCatching {
            messageClient?.removeListener(messageListener)
        }
        isListening = false
    }

    suspend fun refreshNodesAndApps() = withContext(Dispatchers.IO) {
        _state.update { it.copy(isRefreshing = true) }
        val apps = WatchCourseExporter.detectInstalledApps(appContext)
        val nodes = fetchConnectedNodesSafe()
        val msg = when {
            nodes.isNotEmpty() -> "${nodes.joinToString(", ") { it.displayName }} linked"
            apps.garminConnect || apps.samsungHealth || apps.fitbit ->
                "Companion app ready • No Wear OS watch active"
            else -> "No Wear OS watch detected"
        }
        _state.update {
            it.copy(
                connectedNodes = nodes,
                installedApps = apps,
                isRefreshing = false,
                statusMessage = msg
            )
        }
    }

    private suspend fun fetchConnectedNodesSafe(): List<ConnectedWearNode> {
        val client = nodeClient ?: return emptyList()
        return runCatching {
            client.connectedNodes.await().map { node ->
                ConnectedWearNode(
                    id = node.id,
                    displayName = node.displayName.ifBlank { "Wear OS Watch" },
                    brand = WatchEcosystem.inferWearNodeBrand(node.displayName)
                )
            }
        }.getOrDefault(emptyList())
    }

    suspend fun sendRouteToWearOs(route: PlannedRoute, unitSystem: UnitSystem): Boolean =
        withContext(Dispatchers.IO) {
            _state.update { it.copy(isSendingRoute = true) }
            val stepsArray = JSONArray()
            route.steps.take(30).forEach { step ->
                stepsArray.put(
                    JSONObject()
                        .put("instruction", step.instruction)
                        .put("distanceMeters", step.distanceMeters)
                        .put("streetName", step.streetName)
                )
            }
            val nowMs = System.currentTimeMillis()
            val distanceFormatted = unitSystem.formatDistance(route.distanceMiles)
            val routeJson = JSONObject()
                .put("id", route.id)
                .put("title", route.title)
                .put("locationName", route.locationName)
                .put("distanceMiles", route.distanceMiles)
                .put("distanceFormatted", distanceFormatted)
                .put("estimatedMinutes", route.estimatedMinutes)
                .put("safetyGrade", route.safety.grade)
                .put("safetyScore", route.safety.score)
                .put("surfaceStyle", route.surfaceStyle.label)
                .put("unitSystem", unitSystem.name)
                .put("syncedAtMs", nowMs)
                .put("steps", stepsArray)
                .toString()

            val dataSuccess = runCatching {
                val client = dataClient ?: return@runCatching false
                val req = PutDataMapRequest.create(PATH_ACTIVE_ROUTE).apply {
                    dataMap.putString("routeJson", routeJson)
                    dataMap.putLong("updatedAtMs", nowMs)
                }.asPutDataRequest().setUrgent()
                client.putDataItem(req).await()
                true
            }.getOrDefault(false)

            val nodes = fetchConnectedNodesSafe()
            var pingedCount = 0
            val bytes = routeJson.toByteArray(Charsets.UTF_8)
            for (node in nodes) {
                val ok = runCatching {
                    messageClient?.sendMessage(node.id, PATH_PING_ROUTE, bytes)?.await()
                    true
                }.getOrDefault(false)
                if (ok) pingedCount++
            }

            val overallSuccess = dataSuccess || pingedCount > 0
            _state.update {
                it.copy(
                    connectedNodes = if (nodes.isNotEmpty()) nodes else it.connectedNodes,
                    isSendingRoute = false,
                    lastSyncedRouteTitle = if (overallSuccess) route.title else it.lastSyncedRouteTitle,
                    statusMessage = when {
                        pingedCount > 0 -> "Sent \"${route.title}\" to ${nodes.first().displayName}"
                        dataSuccess -> "Queued \"${route.title}\" for your Wear OS watch"
                        else -> "Wear OS Data Layer unavailable on this device"
                    }
                )
            }
            overallSuccess
        }

    suspend fun pushLiveTelemetryToWearOs(
        telemetry: RunTelemetry,
        routeTitle: String,
        unitSystem: UnitSystem,
        liveHrBpm: Int?,
        force: Boolean = false
    ) = withContext(Dispatchers.IO) {
        val nowMs = System.currentTimeMillis()
        if (!force && telemetry.isNavigating && (nowMs - lastTelemetryPushMs) < TELEMETRY_THROTTLE_MS) {
            return@withContext
        }
        val nodes = _state.value.connectedNodes.ifEmpty { fetchConnectedNodesSafe() }
        if (nodes.isEmpty()) return@withContext
        lastTelemetryPushMs = nowMs

        val json = JSONObject()
            .put("isNavigating", telemetry.isNavigating)
            .put("isPaused", telemetry.isPaused)
            .put("isOffRoute", telemetry.isOffRoute)
            .put("routeTitle", routeTitle)
            .put("distanceFormatted", unitSystem.formatDistanceValueOnly(telemetry.distanceMiles))
            .put("distanceUnit", unitSystem.distanceUnit)
            .put("paceFormatted", unitSystem.formatPaceFromSecondsPerMile(telemetry.currentPaceSecondsPerMile))
            .put("paceUnit", unitSystem.paceUnit)
            .put("elapsedFormatted", GpsMathEngine.formatElapsedTime(telemetry.elapsedSeconds))
            .put("nextInstruction", telemetry.nextInstruction)
            .put("distanceToTurnMeters", telemetry.distanceToNextTurnMeters.toInt())
            .put("caloriesBurned", telemetry.caloriesBurned)
            .put("liveHrBpm", liveHrBpm ?: 0)
            .toString()

        val bytes = json.toByteArray(Charsets.UTF_8)
        for (node in nodes) {
            runCatching {
                messageClient?.sendMessage(node.id, PATH_TELEMETRY, bytes)?.await()
            }
        }
    }

    private fun parseWearHrPayload(payload: String): Pair<Int, String>? {
        if (payload.isBlank()) return null
        return runCatching {
            val obj = JSONObject(payload)
            val bpm = obj.optInt("bpm", 0)
            val name = obj.optString("watchName", "Wear OS Watch").ifBlank { "Wear OS Watch" }
            if (bpm in 30..240) bpm to name else null
        }.getOrElse {
            val parts = payload.split("|")
            val bpm = parts.firstOrNull()?.trim()?.toIntOrNull() ?: return@getOrElse null
            val name = parts.getOrNull(1)?.trim().takeUnless { it.isNullOrBlank() } ?: "Wear OS Watch"
            if (bpm in 30..240) bpm to name else null
        }
    }

    companion object {
        const val PATH_ACTIVE_ROUTE = "/paceplot/active_route"
        const val PATH_PING_ROUTE = "/paceplot/ping_route"
        const val PATH_TELEMETRY = "/paceplot/telemetry"
        const val PATH_WEAR_HR = "/paceplot/wear_hr"
        const val PATH_WEAR_CMD = "/paceplot/wear_cmd"

        const val CMD_PAUSE_RESUME = "PAUSE_RESUME"
        const val CMD_START_SIM = "START_SIM"
        const val CMD_START_GPS = "START_GPS"
        const val CMD_STOP_RUN = "STOP_RUN"

        private const val TELEMETRY_THROTTLE_MS = 1_200L
    }
}
