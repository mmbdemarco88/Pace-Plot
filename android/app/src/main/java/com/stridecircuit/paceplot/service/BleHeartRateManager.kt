package com.stridecircuit.paceplot.service

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import androidx.core.content.ContextCompat
import com.stridecircuit.paceplot.domain.DiscoveredBleWatch
import com.stridecircuit.paceplot.domain.HeartRateZoneCalculator
import com.stridecircuit.paceplot.domain.WatchEcosystem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

data class BleHeartRateState(
    val isScanning: Boolean = false,
    val isConnected: Boolean = false,
    val deviceName: String? = null,
    val deviceAddress: String? = null,
    val liveBpm: Int? = null,
    val source: String? = null,
    val discoveredDevices: List<DiscoveredBleWatch> = emptyList(),
    val lastConnectedAddress: String? = null,
    val statusMessage: String = "No chest strap or watch paired"
)

/**
 * Multi-watch Bluetooth LE GATT Heart Rate Monitor client (Service 0x180D / Char 0x2A37)
 * with unfiltered low-latency discovery for Garmin, Polar, COROS, Wahoo, Galaxy Watch,
 * and Pixel Watch HR broadcast apps, persistent auto-reconnect, and Wear OS live optical
 * heart rate ingestion.
 */
class BleHeartRateManager(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val bluetoothManager = appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter? get() = bluetoothManager?.adapter
    private val mainHandler = Handler(Looper.getMainLooper())

    private var gatt: BluetoothGatt? = null
    private var autoReconnectAttemptedInScan = false
    private val discoveredByAddress = LinkedHashMap<String, DiscoveredBleWatch>()
    private val bluetoothDevicesByAddress = LinkedHashMap<String, BluetoothDevice>()

    private val scanTimeoutRunnable = Runnable {
        if (_state.value.isScanning) {
            stopScan()
            val count = _state.value.discoveredDevices.size
            _state.update {
                it.copy(
                    statusMessage = if (count > 0) {
                        "Found $count watch/sensor${if (count == 1) "" else "s"} — tap Pair"
                    } else {
                        "No HR broadcast found. Enable Broadcast HR on your watch."
                    }
                )
            }
        }
    }

    private val _state = MutableStateFlow(
        BleHeartRateState(
            lastConnectedAddress = prefs.getString(KEY_LAST_ADDRESS, null)
        )
    )
    val state: StateFlow<BleHeartRateState> = _state.asStateFlow()

    private val scanCallback = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device ?: return
            val address = device.address ?: return
            val scanRecord = result.scanRecord
            val serviceUuids = scanRecord?.serviceUuids.orEmpty()
            val advertisesHr = serviceUuids.contains(ParcelUuid(HR_SERVICE_UUID))

            val resolvedName = scanRecord?.deviceName?.takeIf { it.isNotBlank() }
                ?: runCatching { device.name }.getOrNull()?.takeIf { it.isNotBlank() }

            val matchesName = WatchEcosystem.isRecognizedHrOrWatchDevice(resolvedName)
            if (!advertisesHr && !matchesName) return

            val displayName = resolvedName ?: "BLE HR Sensor"
            val watchEntry = DiscoveredBleWatch(
                address = address,
                name = displayName,
                brand = WatchEcosystem.classifyBleDeviceBrand(displayName),
                rssi = result.rssi,
                advertisesHrService = advertisesHr
            )

            discoveredByAddress[address] = watchEntry
            bluetoothDevicesByAddress[address] = device

            val sortedList = discoveredByAddress.values.sortedByDescending { it.rssi }
            _state.update {
                it.copy(
                    discoveredDevices = sortedList,
                    statusMessage = if (!it.isConnected) {
                        "Found ${sortedList.size} device${if (sortedList.size == 1) "" else "s"} — tap Pair"
                    } else {
                        it.statusMessage
                    }
                )
            }

            // Auto-connect if the runner's last paired watch/strap is seen during scan
            val lastAddr = prefs.getString(KEY_LAST_ADDRESS, null)
            if (!autoReconnectAttemptedInScan &&
                !_state.value.isConnected &&
                lastAddr != null &&
                lastAddr.equals(address, ignoreCase = true)
            ) {
                autoReconnectAttemptedInScan = true
                connectToDevice(address)
            }
        }

        override fun onScanFailed(errorCode: Int) {
            mainHandler.removeCallbacks(scanTimeoutRunnable)
            _state.update { it.copy(isScanning = false, statusMessage = "BLE scan failed (code $errorCode)") }
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            val deviceAddress = gatt.device?.address
            val deviceName = runCatching { gatt.device?.name }.getOrNull()
                ?: discoveredByAddress[deviceAddress]?.name
                ?: "BLE HR Sensor"

            if (newState == BluetoothProfile.STATE_CONNECTED) {
                if (!deviceAddress.isNullOrBlank()) {
                    prefs.edit().putString(KEY_LAST_ADDRESS, deviceAddress).apply()
                }
                _state.update {
                    it.copy(
                        isConnected = true,
                        deviceName = deviceName,
                        deviceAddress = deviceAddress,
                        source = "BLE",
                        lastConnectedAddress = deviceAddress ?: it.lastConnectedAddress,
                        statusMessage = "Connected to $deviceName"
                    )
                }
                gatt.discoverServices()
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                _state.update { current ->
                    // Preserve active Wear OS HR stream if a stale BLE attempt disconnects
                    if (current.source == "Wear OS") {
                        current
                    } else {
                        current.copy(
                            isConnected = false,
                            liveBpm = null,
                            source = null,
                            deviceAddress = null,
                            statusMessage = "Disconnected from $deviceName"
                        )
                    }
                }
            }
        }

        @SuppressLint("MissingPermission")
        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            val hrService = gatt.getService(HR_SERVICE_UUID) ?: run {
                _state.update {
                    it.copy(statusMessage = "Connected — waiting for HR Broadcast (0x180D)")
                }
                return
            }
            val hrChar = hrService.getCharacteristic(HR_MEASUREMENT_UUID) ?: return
            gatt.setCharacteristicNotification(hrChar, true)
            val ccc = hrChar.getDescriptor(CCC_DESCRIPTOR_UUID)
            if (ccc != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    gatt.writeDescriptor(ccc, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
                } else {
                    @Suppress("DEPRECATION")
                    ccc.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                    @Suppress("DEPRECATION")
                    gatt.writeDescriptor(ccc)
                }
            }
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            if (characteristic.uuid == HR_MEASUREMENT_UUID) {
                val bpm = HeartRateZoneCalculator.parseBleHeartRateMeasurement(value)
                if (bpm != null) {
                    _state.update { it.copy(liveBpm = bpm, source = "BLE", isConnected = true) }
                }
            }
        }

        @Deprecated("Deprecated in API 33")
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic
        ) {
            if (characteristic.uuid == HR_MEASUREMENT_UUID) {
                @Suppress("DEPRECATION")
                val bpm = HeartRateZoneCalculator.parseBleHeartRateMeasurement(characteristic.value)
                if (bpm != null) {
                    _state.update { it.copy(liveBpm = bpm, source = "BLE", isConnected = true) }
                }
            }
        }
    }

    private fun hasBluetoothPermissions(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val canScan = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.BLUETOOTH_SCAN
        ) == PackageManager.PERMISSION_GRANTED
        val canConnect = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.BLUETOOTH_CONNECT
        ) == PackageManager.PERMISSION_GRANTED
        return canScan && canConnect
    }

    @SuppressLint("MissingPermission")
    fun startScan() {
        val btAdapter = adapter
        if (btAdapter == null || !btAdapter.isEnabled) {
            _state.update { it.copy(statusMessage = "Turn on Bluetooth to pair a watch or HR sensor") }
            return
        }
        if (!hasBluetoothPermissions()) {
            _state.update { it.copy(statusMessage = "Bluetooth permission required to scan") }
            return
        }

        mainHandler.removeCallbacks(scanTimeoutRunnable)
        discoveredByAddress.clear()
        autoReconnectAttemptedInScan = false

        // Unfiltered low-latency scan so Garmin/Polar/COROS/Wear OS HR broadcasts that omit
        // 0x180D from the primary advertisement packet are still reliably discovered.
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        _state.update {
            it.copy(
                isScanning = true,
                discoveredDevices = emptyList(),
                statusMessage = "Scanning for Garmin, Polar, COROS & Watch HR..."
            )
        }
        try {
            btAdapter.bluetoothLeScanner?.startScan(null, settings, scanCallback)
            mainHandler.postDelayed(scanTimeoutRunnable, SCAN_TIMEOUT_MS)
        } catch (_: Exception) {
            _state.update { it.copy(isScanning = false, statusMessage = "Unable to start BLE scan") }
        }
    }

    @SuppressLint("MissingPermission")
    fun connectToDevice(address: String) {
        val btAdapter = adapter
        if (btAdapter == null || !btAdapter.isEnabled) {
            _state.update { it.copy(statusMessage = "Turn on Bluetooth to connect") }
            return
        }
        if (!hasBluetoothPermissions()) {
            _state.update { it.copy(statusMessage = "Bluetooth permission required to connect") }
            return
        }
        stopScan()

        val target = bluetoothDevicesByAddress[address] ?: runCatching {
            btAdapter.getRemoteDevice(address)
        }.getOrNull() ?: run {
            _state.update { it.copy(statusMessage = "Device not found — please scan again") }
            return
        }

        val name = discoveredByAddress[address]?.name
            ?: runCatching { target.name }.getOrNull()?.takeIf { it.isNotBlank() }
            ?: "BLE HR Sensor"

        closeGattSafely()
        _state.update {
            it.copy(
                deviceName = name,
                deviceAddress = address,
                statusMessage = "Connecting to $name..."
            )
        }
        try {
            gatt = target.connectGatt(appContext, false, gattCallback)
        } catch (_: Exception) {
            _state.update { it.copy(statusMessage = "Failed to connect to $name") }
        }
    }

    fun reconnectLastDevice(): Boolean {
        val lastAddr = prefs.getString(KEY_LAST_ADDRESS, null) ?: return false
        connectToDevice(lastAddr)
        return true
    }

    /**
     * Ingests live optical wrist heart rate streamed from the native Wear OS companion app
     * (Galaxy Watch / Pixel Watch) over Google Play Services Wearable Data Layer.
     */
    fun ingestWearOsHeartRate(bpm: Int, watchName: String) {
        if (bpm !in 30..240) return
        val label = watchName.ifBlank { "Wear OS Watch" }
        _state.update {
            it.copy(
                isConnected = true,
                deviceName = label,
                liveBpm = bpm,
                source = "Wear OS",
                statusMessage = "Live wrist HR via $label"
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        mainHandler.removeCallbacks(scanTimeoutRunnable)
        try {
            adapter?.bluetoothLeScanner?.stopScan(scanCallback)
        } catch (_: Exception) {
        }
        _state.update { it.copy(isScanning = false) }
    }

    @SuppressLint("MissingPermission")
    private fun closeGattSafely() {
        try {
            gatt?.disconnect()
            gatt?.close()
        } catch (_: Exception) {
        }
        gatt = null
    }

    fun disconnect() {
        stopScan()
        closeGattSafely()
        _state.update {
            BleHeartRateState(
                lastConnectedAddress = prefs.getString(KEY_LAST_ADDRESS, null),
                statusMessage = "Sensor disconnected"
            )
        }
    }

    companion object {
        private const val PREFS_NAME = "paceplot_ble_prefs"
        private const val KEY_LAST_ADDRESS = "last_connected_address"
        private const val SCAN_TIMEOUT_MS = 15_000L

        val HR_SERVICE_UUID: UUID = UUID.fromString("0000180D-0000-1000-8000-00805f9b34fb")
        val HR_MEASUREMENT_UUID: UUID = UUID.fromString("00002A37-0000-1000-8000-00805f9b34fb")
        val CCC_DESCRIPTOR_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    }
}
