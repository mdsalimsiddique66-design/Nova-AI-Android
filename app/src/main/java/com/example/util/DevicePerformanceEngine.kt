package com.example.util

import android.app.ActivityManager
import android.content.ComponentCallbacks2
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.util.LruCache
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.Locale

/**
 * User-selectable performance mode persisted in DataStore.
 */
enum class PerformanceModePreference(val storageKey: String, val label: String) {
    AUTO("auto", "Auto"),
    LOW("low", "Low"),
    BALANCED("balanced", "Balanced"),
    HIGH("high", "High");

    companion object {
        fun fromKey(raw: String?): PerformanceModePreference =
            entries.firstOrNull { it.storageKey.equals(raw?.trim(), ignoreCase = true) } ?: AUTO
    }
}

/**
 * Resolved runtime performance tier used across animations, image decoding,
 * pagination, and streaming throttling.
 */
enum class PerformanceTier(val displayName: String) {
    LOW("Low Memory Saver"),
    BALANCED("Balanced"),
    HIGH("High Performance"),
}

/**
 * Concrete, safe optimization parameters derived from [PerformanceTier].
 * Never requests unlimited RAM or overrides Android system memory limits.
 */
@Immutable
data class PerformanceConfig(
    val tier: PerformanceTier = PerformanceTier.BALANCED,
    val enableAuroraGlow: Boolean = true,
    val enableInfiniteOrbAnimations: Boolean = true,
    val enableAvatarPulse: Boolean = true,
    val enableLiveOrbWaveRings: Boolean = true,
    val splashDurationMs: Long = 600L,
    val maxImageEdgePx: Int = 1280,
    val preferRgb565: Boolean = false,
    val jpegUploadQuality: Int = 85,
    val maxInlineFileBytes: Long = 14L * 1024L * 1024L,
    val bitmapCacheMaxKb: Int = 10 * 1024,
    val chatPageSize: Int = 25,
    val messagePageSize: Int = 40,
    val maxAiHistoryTurns: Int = 20,
    val streamUiThrottleMs: Long = 48L,
    val maxVoiceTurnsInMemory: Int = 60,
    val lazyInitTtsInSettings: Boolean = false,
) {
    val maxInlineFileMb: Int get() = (maxInlineFileBytes / (1024L * 1024L)).toInt()

    fun summaryLine(): String =
        "Image ≤${maxImageEdgePx}px · Upload ≤${maxInlineFileMb}MB · Page $chatPageSize chats"

    companion object {
        fun forTier(tier: PerformanceTier): PerformanceConfig = when (tier) {
            PerformanceTier.LOW -> PerformanceConfig(
                tier = PerformanceTier.LOW,
                enableAuroraGlow = false,
                enableInfiniteOrbAnimations = false,
                enableAvatarPulse = false,
                enableLiveOrbWaveRings = false,
                splashDurationMs = 350L,
                maxImageEdgePx = 896,
                preferRgb565 = true,
                jpegUploadQuality = 78,
                maxInlineFileBytes = 8L * 1024L * 1024L,
                bitmapCacheMaxKb = 4 * 1024,
                chatPageSize = 15,
                messagePageSize = 24,
                maxAiHistoryTurns = 12,
                streamUiThrottleMs = 95L,
                maxVoiceTurnsInMemory = 30,
                lazyInitTtsInSettings = true,
            )

            PerformanceTier.BALANCED -> PerformanceConfig(
                tier = PerformanceTier.BALANCED,
                enableAuroraGlow = true,
                enableInfiniteOrbAnimations = true,
                enableAvatarPulse = true,
                enableLiveOrbWaveRings = true,
                splashDurationMs = 600L,
                maxImageEdgePx = 1280,
                preferRgb565 = false,
                jpegUploadQuality = 85,
                maxInlineFileBytes = 14L * 1024L * 1024L,
                bitmapCacheMaxKb = 10 * 1024,
                chatPageSize = 25,
                messagePageSize = 40,
                maxAiHistoryTurns = 20,
                streamUiThrottleMs = 48L,
                maxVoiceTurnsInMemory = 60,
                lazyInitTtsInSettings = false,
            )

            PerformanceTier.HIGH -> PerformanceConfig(
                tier = PerformanceTier.HIGH,
                enableAuroraGlow = true,
                enableInfiniteOrbAnimations = true,
                enableAvatarPulse = true,
                enableLiveOrbWaveRings = true,
                splashDurationMs = 750L,
                maxImageEdgePx = 1600,
                preferRgb565 = false,
                jpegUploadQuality = 92,
                maxInlineFileBytes = 18L * 1024L * 1024L,
                bitmapCacheMaxKb = 20 * 1024,
                chatPageSize = 40,
                messagePageSize = 60,
                maxAiHistoryTurns = 28,
                streamUiThrottleMs = 16L,
                maxVoiceTurnsInMemory = 100,
                lazyInitTtsInSettings = false,
            )
        }
    }
}

/**
 * Real runtime snapshot of device hardware and memory reported by Android APIs.
 */
@Immutable
data class DeviceHardwareSnapshot(
    val totalRamBytes: Long,
    val availableRamBytes: Long,
    val isSystemLowMemory: Boolean,
    val isLowRamDevice: Boolean,
    val jvmUsedBytes: Long,
    val jvmMaxBytes: Long,
    val cpuCores: Int,
    val sdkInt: Int,
    val primaryAbi: String,
    val autoDetectedTier: PerformanceTier,
    val activeTier: PerformanceTier,
    val preference: PerformanceModePreference,
) {
    val totalRamGbLabel: String
        get() = formatRamGb(totalRamBytes)

    val availableRamGbLabel: String
        get() = formatRamGb(availableRamBytes)

    val ramUsedFraction: Float
        get() = if (totalRamBytes > 0L) {
            ((totalRamBytes - availableRamBytes).toFloat() / totalRamBytes.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

    val jvmUsedMb: Long get() = jvmUsedBytes / (1024L * 1024L)
    val jvmMaxMb: Long get() = (jvmMaxBytes / (1024L * 1024L)).coerceAtLeast(1L)

    companion object {
        private fun formatRamGb(bytes: Long): String {
            if (bytes <= 0L) return "Unknown"
            val gb = bytes / (1024.0 * 1024.0 * 1024.0)
            return if (gb < 1.0) {
                "${bytes / (1024L * 1024L)} MB"
            } else {
                String.format(Locale.US, "%.1f GB", gb)
            }
        }
    }
}

/**
 * Pure, deterministic device tier classifier covering 2GB, 3GB, 4GB (e.g. Samsung Galaxy A13),
 * 6GB, 8GB, 12GB, and higher RAM devices across Android 7.0+ (API 24+).
 */
object DevicePerformanceClassifier {
    private const val LOW_RAM_CEILING_MB = 3_200L
    private const val HIGH_RAM_FLOOR_MB = 6_400L
    private const val LOW_AVAIL_PRESSURE_MB = 450L
    private const val MID_RAM_PRESSURE_CEILING_MB = 4_200L

    fun classifyAutoTier(
        totalRamMb: Long,
        availableRamMb: Long,
        cpuCores: Int,
        isLowRamDevice: Boolean,
        isSystemLowMemory: Boolean,
        sdkInt: Int,
    ): PerformanceTier {
        if (isLowRamDevice || isSystemLowMemory) return PerformanceTier.LOW
        if (totalRamMb in 1..LOW_RAM_CEILING_MB) return PerformanceTier.LOW
        if (cpuCores in 1..4 && totalRamMb in 1..4_096L) return PerformanceTier.LOW
        if (totalRamMb in 1..MID_RAM_PRESSURE_CEILING_MB && availableRamMb in 1..LOW_AVAIL_PRESSURE_MB) {
            return PerformanceTier.LOW
        }
        if (sdkInt in 1..25 && totalRamMb in 1..4_096L) return PerformanceTier.LOW

        if (totalRamMb > HIGH_RAM_FLOOR_MB && cpuCores >= 6) {
            return PerformanceTier.HIGH
        }
        return PerformanceTier.BALANCED
    }

    fun resolveTier(
        preference: PerformanceModePreference,
        autoDetected: PerformanceTier,
    ): PerformanceTier = when (preference) {
        PerformanceModePreference.AUTO -> autoDetected
        PerformanceModePreference.LOW -> PerformanceTier.LOW
        PerformanceModePreference.BALANCED -> PerformanceTier.BALANCED
        PerformanceModePreference.HIGH -> PerformanceTier.HIGH
    }
}

/**
 * Process-scoped adaptive performance controller holding the current [PerformanceConfig],
 * bounded in-memory bitmap [LruCache], and OS memory-trim callbacks.
 */
object AdaptivePerformanceRuntime {
    private val _config = MutableStateFlow(PerformanceConfig.forTier(PerformanceTier.BALANCED))
    val config: StateFlow<PerformanceConfig> = _config.asStateFlow()

    private val _memoryTrimEvents = MutableStateFlow(0L)
    val memoryTrimEvents: StateFlow<Long> = _memoryTrimEvents.asStateFlow()

    @Volatile
    private var bitmapCache: LruCache<String, Bitmap>? = null

    private val cacheLock = Any()

    fun currentConfig(): PerformanceConfig = _config.value

    fun readSnapshot(
        context: Context,
        preference: PerformanceModePreference,
    ): DeviceHardwareSnapshot {
        val appContext = context.applicationContext
        val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        val hasMemInfo = if (am != null) {
            runCatching { am.getMemoryInfo(memInfo) }.isSuccess
        } else {
            false
        }
        val totalBytes = if (hasMemInfo) memInfo.totalMem else 0L
        val availBytes = if (hasMemInfo) memInfo.availMem else 0L
        val isSystemLowMem = hasMemInfo && memInfo.lowMemory
        val isLowRamDevice = am?.isLowRamDevice == true
        val cpuCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)

        val runtime = Runtime.getRuntime()
        val jvmMax = runtime.maxMemory().coerceAtLeast(1L)
        val jvmUsed = (runtime.totalMemory() - runtime.freeMemory()).coerceAtLeast(0L)

        val autoTier = DevicePerformanceClassifier.classifyAutoTier(
            totalRamMb = totalBytes / (1024L * 1024L),
            availableRamMb = availBytes / (1024L * 1024L),
            cpuCores = cpuCores,
            isLowRamDevice = isLowRamDevice,
            isSystemLowMemory = isSystemLowMem,
            sdkInt = Build.VERSION.SDK_INT,
        )
        val activeTier = DevicePerformanceClassifier.resolveTier(preference, autoTier)
        val newConfig = PerformanceConfig.forTier(activeTier)
        if (_config.value != newConfig) {
            _config.value = newConfig
            resizeBitmapCache(newConfig.bitmapCacheMaxKb)
        }

        val primaryAbi = Build.SUPPORTED_ABIS.firstOrNull().orEmpty().ifBlank { "unknown" }
        return DeviceHardwareSnapshot(
            totalRamBytes = totalBytes,
            availableRamBytes = availBytes,
            isSystemLowMemory = isSystemLowMem,
            isLowRamDevice = isLowRamDevice,
            jvmUsedBytes = jvmUsed,
            jvmMaxBytes = jvmMax,
            cpuCores = cpuCores,
            sdkInt = Build.VERSION.SDK_INT,
            primaryAbi = primaryAbi,
            autoDetectedTier = autoTier,
            activeTier = activeTier,
            preference = preference,
        )
    }

    private fun computeSafeCacheSizeKb(desiredKb: Int): Int {
        val maxHeapKb = (Runtime.getRuntime().maxMemory() / 1024L).toInt().coerceAtLeast(16 * 1024)
        // Stay strictly under 1/12th of the JVM heap limit assigned by Android.
        val heapBoundKb = (maxHeapKb / 12).coerceAtLeast(1024)
        return desiredKb.coerceIn(1024, heapBoundKb)
    }

    private fun ensureBitmapCache(): LruCache<String, Bitmap> {
        synchronized(cacheLock) {
            val existing = bitmapCache
            if (existing != null) return existing
            val sizeKb = computeSafeCacheSizeKb(_config.value.bitmapCacheMaxKb)
            val created = object : LruCache<String, Bitmap>(sizeKb) {
                override fun sizeOf(key: String, value: Bitmap): Int =
                    (value.allocationByteCount / 1024).coerceAtLeast(1)
            }
            bitmapCache = created
            return created
        }
    }

    private fun resizeBitmapCache(desiredKb: Int) {
        synchronized(cacheLock) {
            val cache = bitmapCache ?: return
            val bounded = computeSafeCacheSizeKb(desiredKb)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                cache.resize(bounded)
            }
        }
    }

    fun getCachedBitmap(key: String): Bitmap? {
        val bmp = ensureBitmapCache().get(key)
        return if (bmp != null && !bmp.isRecycled) bmp else null
    }

    fun putCachedBitmap(key: String, bitmap: Bitmap) {
        if (bitmap.isRecycled) return
        val cache = ensureBitmapCache()
        val kb = (bitmap.allocationByteCount / 1024).coerceAtLeast(1)
        if (kb <= cache.maxSize() / 2) {
            cache.put(key, bitmap)
        }
    }

    fun bitmapCacheBytes(): Long {
        synchronized(cacheLock) {
            return (bitmapCache?.size()?.toLong() ?: 0L) * 1024L
        }
    }

    fun clearBitmapCache() {
        synchronized(cacheLock) {
            bitmapCache?.evictAll()
        }
    }

    /**
     * Responds safely to Android OS [ComponentCallbacks2.onTrimMemory] / `onLowMemory` notifications.
     */
    @Suppress("DEPRECATION")
    fun onTrimMemory(context: Context, level: Int) {
        when {
            level >= ComponentCallbacks2.TRIM_MEMORY_MODERATE ||
                level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL ||
                level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> {
                clearBitmapCache()
                pruneStaleShareFiles(context, maxAgeMillis = 60L * 60L * 1000L)
                _memoryTrimEvents.value = _memoryTrimEvents.value + 1L
            }

            level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN ||
                level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE -> {
                synchronized(cacheLock) {
                    val cache = bitmapCache
                    if (cache != null) {
                        cache.trimToSize(cache.size() / 2)
                    }
                }
            }
        }
    }

    fun pruneStaleShareFiles(context: Context, maxAgeMillis: Long = 24L * 60L * 60L * 1000L): Long {
        val sharedDir = File(context.applicationContext.cacheDir, "shared")
        if (!sharedDir.exists()) return 0L
        val cutoff = System.currentTimeMillis() - maxAgeMillis
        var freed = 0L
        sharedDir.listFiles()?.forEach { file ->
            if (file.isFile && file.lastModified() < cutoff) {
                val len = file.length()
                if (file.delete()) freed += len
            }
        }
        return freed
    }

    fun calculateTempCacheBytes(context: Context): Long {
        val sharedDir = File(context.applicationContext.cacheDir, "shared")
        val diskBytes = if (sharedDir.exists()) {
            sharedDir.listFiles()?.filter { it.isFile }?.sumOf { it.length() } ?: 0L
        } else {
            0L
        }
        return diskBytes + bitmapCacheBytes()
    }

    fun clearAllUnusedCaches(context: Context): Long {
        val memFreed = bitmapCacheBytes()
        clearBitmapCache()
        val sharedDir = File(context.applicationContext.cacheDir, "shared")
        var diskFreed = 0L
        if (sharedDir.exists()) {
            sharedDir.listFiles()?.forEach { file ->
                if (file.isFile) {
                    val len = file.length()
                    if (file.delete()) diskFreed += len
                }
            }
        }
        _memoryTrimEvents.value = _memoryTrimEvents.value + 1L
        return memFreed + diskFreed
    }
}

val LocalPerformanceConfig = staticCompositionLocalOf {
    PerformanceConfig.forTier(PerformanceTier.BALANCED)
}
