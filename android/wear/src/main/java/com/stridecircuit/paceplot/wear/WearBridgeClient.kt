package com.stridecircuit.paceplot.wear

import android.content.Context
import android.os.Build
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class WearSyncedRoute(
    val title: String,
    val locationName: String,
    val distanceFormatted: String,
    val estimatedMinutes: Int,
    val safetyGrade: String,
    val safetyScore: Int,
    val surfaceStyle: String
)

data class WearLiveTelemetry(
    val isNavigating: Boolean = false,
    val isPaused: Boolean = false,
    val isOffRoute: Boolean = false,
    val routeTitle: String = "",
    val distanceFormatted: String = "0.00",
    val distanceUnit: String = "mi",
    val paceFormatted: String = "--'--\"",
    val paceUnit: String = "/mi",
    val elapsedFormatted: String = "00:00",
    val nextInstruction: String = "Ready to run",
    val distanceToTurnMeters: Int = 0,
    val caloriesBurned: Int = 0,
    val liveHrBpm: Int = 0
)

data class WearBridgeUiState(
    val isPhoneConnected: Boolean = false,
    val connectedPhoneName: String = "Phone",
    val syncedRoute: WearSyncedRoute? = null,
    val liveTelemetry: WearLiveTelemetry? = null
)

/**
 * Wearable Data Layer client running on Galaxy Watch / Pixel Watch.
 * Receives AI Safe Loops (`/paceplot/active_route`, `/paceplot/ping_route`) and live
 * turn-by-turn telemetry (`/paceplot/telemetry`) from the phone, and sends wrist HR
 * (`/paceplot/wear_hr`) and tactile run controls (`/paceplot/wear_cmd`) back.
 */
class WearBridgeClient(context: Context) :
    DataClient.OnDataChangedListener,
    MessageClient.OnMessageReceivedListener {

    private val appContext = context.applicationContext
    private val dataClient by lazy { runCatching { Wearable.getDataClient(appContext) }.getOrNull() }
    private val messageClient by lazy { runCatching { Wearable.getMessageClient(appContext) }.getOrNull() }
    private val nodeClient by lazy { runCatching { Wearable.getNodeClient(appContext) }.getOrNull() }

    private val _state = MutableStateFlow(WearBridgeUiState())
    val state: StateFlow<WearBridgeUiState> = _state.asStateFlow()

    fun start() {
        runCatching { dataClient?.addListener(this) }
        runCatching { messageClient?.addListener(this) }
    }

    fun stop() {
        runCatching { dataClient?.removeListener(this) }
        runCatching { messageClient?.removeListener(this) }
    }

    suspend fun refreshPhoneAndCachedRoute() = withContext(Dispatchers.IO) {
        val nodes = runCatching { nodeClient?.connectedNodes?.await().orEmpty() }.getOrDefault(emptyList())
        _state.update {
            it.copy(
                isPhoneConnected = nodes.isNotEmpty(),
                connectedPhoneName = nodes.firstOrNull()?.displayName?.ifBlank { "Phone" } ?: "Phone"
            )
        }

        // Load latest synced AI Safe Loop persisted in Wearable Data Layer
        runCatching {
            val items = dataClient?.dataItems?.await() ?: return@runCatching
            try {
                for (item in items) {
                    if (item.uri.path == PATH_ACTIVE_ROUTE) {
                        val map = DataMapItem.fromDataItem(item).dataMap
                        val json = map.getString("routeJson") ?: continue
                        parseSyncedRoute(json)?.let { route ->
                            _state.update { it.copy(syncedRoute = route) }
                        }
                    }
                }
            } finally {
                items.release()
            }
        }
    }

    override fun onDataChanged(dataEvents: DataEventBuffer) {
        for (event in dataEvents) {
            if (event.type == DataEvent.TYPE_CHANGED && event.dataItem.uri.path == PATH_ACTIVE_ROUTE) {
                runCatching {
                    val map = DataMapItem.fromDataItem(event.dataItem).dataMap
                    val json = map.getString("routeJson") ?: return@runCatching
                    parseSyncedRoute(json)?.let { route ->
                        _state.update { it.copy(syncedRoute = route) }
                    }
                }
            }
        }
    }

    override fun onMessageReceived(event: MessageEvent) {
        val payload = runCatching { event.data.toString(Charsets.UTF_8) }.getOrDefault("")
        when (event.path) {
            PATH_PING_ROUTE -> parseSyncedRoute(payload)?.let { route ->
                _state.update { it.copy(syncedRoute = route, isPhoneConnected = true) }
            }
            PATH_TELEMETRY -> parseLiveTelemetry(payload)?.let { telemetry ->
                _state.update { it.copy(liveTelemetry = telemetry, isPhoneConnected = true) }
            }
        }
    }

    suspend fun sendHeartRate(bpm: Int) = withContext(Dispatchers.IO) {
        val watchName = Build.MODEL?.takeIf { it.isNotBlank() } ?: "Wear OS Watch"
        val json = JSONObject()
            .put("bpm", bpm)
            .put("watchName", watchName)
            .toString()
        sendMessageToPhones(PATH_WEAR_HR, json.toByteArray(Charsets.UTF_8))
    }

    suspend fun sendCommand(command: String) = withContext(Dispatchers.IO) {
        sendMessageToPhones(PATH_WEAR_CMD, command.toByteArray(Charsets.UTF_8))
    }

    private suspend fun sendMessageToPhones(path: String, bytes: ByteArray) {
        val nodes = runCatching { nodeClient?.connectedNodes?.await().orEmpty() }.getOrDefault(emptyList())
        if (nodes.isNotEmpty()) {
            _state.update {
                it.copy(
                    isPhoneConnected = true,
                    connectedPhoneName = nodes.first().displayName.ifBlank { "Phone" }
                )
            }
        }
        for (node in nodes) {
            runCatching {
                messageClient?.sendMessage(node.id, path, bytes)?.await()
            }
        }
    }

    private fun parseSyncedRoute(raw: String): WearSyncedRoute? {
        return runCatching {
            val obj = JSONObject(raw)
            WearSyncedRoute(
                title = obj.optString("title", "AI Safe Loop"),
                locationName = obj.optString("locationName", ""),
                distanceFormatted = obj.optString("distanceFormatted", "--"),
                estimatedMinutes = obj.optInt("estimatedMinutes", 0),
                safetyGrade = obj.optString("safetyGrade", "A"),
                safetyScore = obj.optInt("safetyScore", 90),
                surfaceStyle = obj.optString("surfaceStyle", "Greenways")
            )
        }.getOrNull()
    }

    private fun parseLiveTelemetry(raw: String): WearLiveTelemetry? {
        return runCatching {
            val obj = JSONObject(raw)
            WearLiveTelemetry(
                isNavigating = obj.optBoolean("isNavigating", false),
                isPaused = obj.optBoolean("isPaused", false),
                isOffRoute = obj.optBoolean("isOffRoute", false),
                routeTitle = obj.optString("routeTitle", "Safe Loop"),
                distanceFormatted = obj.optString("distanceFormatted", "0.00"),
                distanceUnit = obj.optString("distanceUnit", "mi"),
                paceFormatted = obj.optString("paceFormatted", "--'--\""),
                paceUnit = obj.optString("paceUnit", "/mi"),
                elapsedFormatted = obj.optString("elapsedFormatted", "00:00"),
                nextInstruction = obj.optString("nextInstruction", "Follow loop"),
                distanceToTurnMeters = obj.optInt("distanceToTurnMeters", 0),
                caloriesBurned = obj.optInt("caloriesBurned", 0),
                liveHrBpm = obj.optInt("liveHrBpm", 0)
            )
        }.getOrNull()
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
    }
}
