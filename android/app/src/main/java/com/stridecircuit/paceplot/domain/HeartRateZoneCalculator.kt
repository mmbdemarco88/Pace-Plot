package com.stridecircuit.paceplot.domain

import kotlin.math.roundToInt

/**
 * 5-zone Heart Rate calculator and Bluetooth LE GATT 0x2A37 parser.
 */
object HeartRateZoneCalculator {

    fun zonesForMaxHr(maxHr: Int = 190): List<HeartRateZone> {
        val safeMax = maxHr.coerceIn(130, 220)
        return listOf(
            HeartRateZone(1, "Recovery", (safeMax * 0.50).roundToInt(), (safeMax * 0.60).roundToInt(), "Warmup & active recovery"),
            HeartRateZone(2, "Aerobic Base", (safeMax * 0.60).roundToInt() + 1, (safeMax * 0.70).roundToInt(), "Fat oxidation & endurance"),
            HeartRateZone(3, "Tempo", (safeMax * 0.70).roundToInt() + 1, (safeMax * 0.80).roundToInt(), "Aerobic capacity & rhythm"),
            HeartRateZone(4, "Threshold", (safeMax * 0.80).roundToInt() + 1, (safeMax * 0.90).roundToInt(), "Lactate threshold speed"),
            HeartRateZone(5, "VO2 Max", (safeMax * 0.90).roundToInt() + 1, safeMax, "Peak anaerobic power")
        )
    }

    fun zoneForBpm(bpm: Int, maxHr: Int = 190): HeartRateZone {
        val zones = zonesForMaxHr(maxHr)
        return zones.firstOrNull { bpm <= it.maxBpm } ?: zones.last()
    }

    /**
     * Parses standard Bluetooth GATT Heart Rate Measurement characteristic (UUID 0x2A37).
     * Bit 0 of byte 0 indicates format: 0 = UINT8 (byte 1), 1 = UINT16 little-endian (bytes 1..2).
     */
    fun parseBleHeartRateMeasurement(bytes: ByteArray?): Int? {
        if (bytes == null || bytes.size < 2) return null
        val flags = bytes[0].toInt() and 0xFF
        val is16Bit = (flags and 0x01) != 0
        val bpm = if (is16Bit) {
            if (bytes.size < 3) return null
            val low = bytes[1].toInt() and 0xFF
            val high = bytes[2].toInt() and 0xFF
            (high shl 8) or low
        } else {
            bytes[1].toInt() and 0xFF
        }
        return if (bpm in 30..240) bpm else null
    }
}
