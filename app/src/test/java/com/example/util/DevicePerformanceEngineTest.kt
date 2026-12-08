package com.example.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DevicePerformanceEngineTest {

    @Test
    fun classifyAutoTier_lowEnd2GbAnd3GbDevices_returnsLow() {
        assertEquals(
            PerformanceTier.LOW,
            DevicePerformanceClassifier.classifyAutoTier(
                totalRamMb = 2_048L,
                availableRamMb = 700L,
                cpuCores = 4,
                isLowRamDevice = false,
                isSystemLowMemory = false,
                sdkInt = 30,
            ),
        )
        assertEquals(
            PerformanceTier.LOW,
            DevicePerformanceClassifier.classifyAutoTier(
                totalRamMb = 3_072L,
                availableRamMb = 1_100L,
                cpuCores = 8,
                isLowRamDevice = false,
                isSystemLowMemory = false,
                sdkInt = 33,
            ),
        )
    }

    @Test
    fun classifyAutoTier_galaxyA13_4GbOctaCoreHealthy_returnsBalanced() {
        assertEquals(
            PerformanceTier.BALANCED,
            DevicePerformanceClassifier.classifyAutoTier(
                totalRamMb = 3_850L,
                availableRamMb = 1_400L,
                cpuCores = 8,
                isLowRamDevice = false,
                isSystemLowMemory = false,
                sdkInt = 34,
            ),
        )
    }

    @Test
    fun classifyAutoTier_4GbUnderMemoryPressureOrQuadCore_returnsLow() {
        assertEquals(
            PerformanceTier.LOW,
            DevicePerformanceClassifier.classifyAutoTier(
                totalRamMb = 4_096L,
                availableRamMb = 300L,
                cpuCores = 8,
                isLowRamDevice = false,
                isSystemLowMemory = false,
                sdkInt = 34,
            ),
        )
        assertEquals(
            PerformanceTier.LOW,
            DevicePerformanceClassifier.classifyAutoTier(
                totalRamMb = 4_096L,
                availableRamMb = 1_600L,
                cpuCores = 4,
                isLowRamDevice = false,
                isSystemLowMemory = false,
                sdkInt = 31,
            ),
        )
    }

    @Test
    fun classifyAutoTier_systemLowRamOrLowMemoryFlags_returnsLow() {
        assertEquals(
            PerformanceTier.LOW,
            DevicePerformanceClassifier.classifyAutoTier(
                totalRamMb = 8_192L,
                availableRamMb = 3_500L,
                cpuCores = 8,
                isLowRamDevice = true,
                isSystemLowMemory = false,
                sdkInt = 34,
            ),
        )
        assertEquals(
            PerformanceTier.LOW,
            DevicePerformanceClassifier.classifyAutoTier(
                totalRamMb = 12_288L,
                availableRamMb = 250L,
                cpuCores = 8,
                isLowRamDevice = false,
                isSystemLowMemory = true,
                sdkInt = 35,
            ),
        )
    }

    @Test
    fun classifyAutoTier_6Gb_returnsBalanced_8GbAnd12Gb_returnsHigh() {
        assertEquals(
            PerformanceTier.BALANCED,
            DevicePerformanceClassifier.classifyAutoTier(
                totalRamMb = 6_144L,
                availableRamMb = 2_600L,
                cpuCores = 8,
                isLowRamDevice = false,
                isSystemLowMemory = false,
                sdkInt = 34,
            ),
        )
        assertEquals(
            PerformanceTier.HIGH,
            DevicePerformanceClassifier.classifyAutoTier(
                totalRamMb = 8_192L,
                availableRamMb = 3_800L,
                cpuCores = 8,
                isLowRamDevice = false,
                isSystemLowMemory = false,
                sdkInt = 35,
            ),
        )
        assertEquals(
            PerformanceTier.HIGH,
            DevicePerformanceClassifier.classifyAutoTier(
                totalRamMb = 12_288L,
                availableRamMb = 6_000L,
                cpuCores = 8,
                isLowRamDevice = false,
                isSystemLowMemory = false,
                sdkInt = 36,
            ),
        )
    }

    @Test
    fun resolveTier_andPreferenceFromKey_respectManualOverrides() {
        assertEquals(PerformanceModePreference.AUTO, PerformanceModePreference.fromKey(null))
        assertEquals(PerformanceModePreference.AUTO, PerformanceModePreference.fromKey("unknown"))
        assertEquals(PerformanceModePreference.LOW, PerformanceModePreference.fromKey("low"))
        assertEquals(PerformanceModePreference.BALANCED, PerformanceModePreference.fromKey(" BALANCED "))
        assertEquals(PerformanceModePreference.HIGH, PerformanceModePreference.fromKey("High"))

        assertEquals(
            PerformanceTier.LOW,
            DevicePerformanceClassifier.resolveTier(PerformanceModePreference.AUTO, PerformanceTier.LOW),
        )
        assertEquals(
            PerformanceTier.HIGH,
            DevicePerformanceClassifier.resolveTier(PerformanceModePreference.HIGH, PerformanceTier.LOW),
        )
        assertEquals(
            PerformanceTier.LOW,
            DevicePerformanceClassifier.resolveTier(PerformanceModePreference.LOW, PerformanceTier.HIGH),
        )
        assertEquals(
            PerformanceTier.BALANCED,
            DevicePerformanceClassifier.resolveTier(PerformanceModePreference.BALANCED, PerformanceTier.HIGH),
        )
    }

    @Test
    fun performanceConfig_budgetsScaleMonotonicallyAcrossTiers() {
        val low = PerformanceConfig.forTier(PerformanceTier.LOW)
        val balanced = PerformanceConfig.forTier(PerformanceTier.BALANCED)
        val high = PerformanceConfig.forTier(PerformanceTier.HIGH)

        assertTrue(low.maxImageEdgePx < balanced.maxImageEdgePx)
        assertTrue(balanced.maxImageEdgePx < high.maxImageEdgePx)

        assertTrue(low.maxInlineFileBytes < balanced.maxInlineFileBytes)
        assertTrue(balanced.maxInlineFileBytes < high.maxInlineFileBytes)

        assertTrue(low.bitmapCacheMaxKb < balanced.bitmapCacheMaxKb)
        assertTrue(balanced.bitmapCacheMaxKb < high.bitmapCacheMaxKb)

        assertTrue(low.chatPageSize < balanced.chatPageSize)
        assertTrue(balanced.chatPageSize < high.chatPageSize)

        assertTrue(low.messagePageSize < balanced.messagePageSize)
        assertTrue(balanced.messagePageSize < high.messagePageSize)

        assertTrue(low.maxAiHistoryTurns < balanced.maxAiHistoryTurns)
        assertTrue(balanced.maxAiHistoryTurns < high.maxAiHistoryTurns)

        assertTrue(low.streamUiThrottleMs > balanced.streamUiThrottleMs)
        assertTrue(balanced.streamUiThrottleMs > high.streamUiThrottleMs)

        assertTrue(low.preferRgb565)
        assertFalse(balanced.preferRgb565)
        assertFalse(high.preferRgb565)
        assertFalse(low.enableAuroraGlow)
        assertFalse(low.enableInfiniteOrbAnimations)
        assertFalse(low.enableLiveOrbWaveRings)
        assertTrue(high.enableAuroraGlow)
    }
}
