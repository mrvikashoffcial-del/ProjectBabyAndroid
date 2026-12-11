package com.projectbaby.ai.core

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import android.provider.Settings
import android.view.InputDevice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import rikka.shizuku.Shizuku
import java.io.File
import kotlin.math.max
import kotlin.math.min

@Serializable
enum class DeviceFormFactor {
    COMPACT_PHONE,
    FOLDABLE,
    TABLET,
    CHROMEOS_DESKTOP
}

@Serializable
enum class OemSkin {
    VIVO_FUNTOUCH_ORIGIN,
    OPPO_COLOROS,
    XIAOMI_MIUI_HYPEROS,
    SAMSUNG_ONEUI,
    ONEPLUS_OXYGENOS,
    GOOGLE_PIXEL_AOSP,
    CHROMEOS_ARC,
    GENERIC_ANDROID
}

@Serializable
enum class PowerModeTier {
    ECO_STEALTH,
    NEURAL_BALANCE,
    OVERDRIVE_CORE
}

@Serializable
data class RecommendedLocalModel(
    val id: String,
    val displayName: String,
    val approxSizeMb: Int,
    val minRamGb: Double,
    val downloadUrl: String,
    val reason: String
)

@Serializable
data class DeviceProfile(
    val scannedAtEpochMs: Long,
    val manufacturer: String,
    val model: String,
    val oemSkin: OemSkin,
    val androidVersion: String,
    val apiLevel: Int,
    val primaryAbi: String,
    val supportedAbis: List<String>,
    val cpuCores: Int,
    val totalRamMb: Long,
    val availableRamMb: Long,
    val lowMemoryThresholdMb: Long,
    val freeStorageMb: Long,
    val hasVulkan: Boolean,
    val hasNnapi: Boolean,
    val openGlEsVersion: String,
    val formFactor: DeviceFormFactor,
    val smallestScreenWidthDp: Int,
    val hasPhysicalKeyboard: Boolean,
    val hasMousePointer: Boolean,
    val batteryPercent: Int,
    val isCharging: Boolean,
    val batteryTempCelsius: Float,
    val thermalStatusCode: Int,
    val thermalStatusLabel: String,
    val cameraCount: Int,
    val hasFrontCamera: Boolean,
    val hasBackCamera: Boolean,
    val hasHardwareAec: Boolean,
    val hasHardwareNoiseSuppressor: Boolean,
    val isDeveloperModeEnabled: Boolean,
    val isShizukuInstalled: Boolean,
    val isShizukuRunning: Boolean,
    val isTermuxInstalled: Boolean,
    val recommendedModel: RecommendedLocalModel,
    val optimalInferenceThreads: Int,
    val recommendedPowerMode: PowerModeTier,
    val useDualPaneLayout: Boolean
)

/**
 * Universal Hardware & OS Auto-Scanner and Optimizer for Android Phones, Tablets,
 * Foldables, and ChromeOS Android Laptops (API 29 - API 35+).
 */
class DeviceAutoOptimizer(context: Context) {

    private val appContext = context.applicationContext
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }
    private val cacheFile = File(File(appContext.filesDir, "baby_data"), "device_profile.json")

    private val _profile = MutableStateFlow<DeviceProfile?>(loadCachedProfile())
    val profile: StateFlow<DeviceProfile?> = _profile.asStateFlow()

    val catalogModels: List<RecommendedLocalModel> = listOf(
        RecommendedLocalModel(
            id = "qwen2.5-0.5b-q4",
            displayName = "Qwen2.5-0.5B-Instruct (Q4_K_M)",
            approxSizeMb = 398,
            minRamGb = 3.0,
            downloadUrl = "https://huggingface.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF/resolve/main/qwen2.5-0.5b-instruct-q4_k_m.gguf",
            reason = "Ultra-lightweight model ideal for <= 4 GB RAM or Eco Stealth mode."
        ),
        RecommendedLocalModel(
            id = "qwen2.5-1.5b-q4",
            displayName = "Qwen2.5-1.5B-Instruct (Q4_K_M)",
            approxSizeMb = 1120,
            minRamGb = 6.0,
            downloadUrl = "https://huggingface.co/Qwen/Qwen2.5-1.5B-Instruct-GGUF/resolve/main/qwen2.5-1.5b-instruct-q4_k_m.gguf",
            reason = "Best Hinglish/English balance for 6–8 GB RAM smartphones & tablets."
        ),
        RecommendedLocalModel(
            id = "llama-3.2-3b-q4",
            displayName = "Llama-3.2-3B-Instruct (Q4_K_M)",
            approxSizeMb = 2020,
            minRamGb = 12.0,
            downloadUrl = "https://huggingface.co/bartowski/Llama-3.2-3B-Instruct-GGUF/resolve/main/Llama-3.2-3B-Instruct-Q4_K_M.gguf",
            reason = "High-intelligence offline model for >= 12 GB flagship devices & ChromeOS."
        )
    )

    private fun loadCachedProfile(): DeviceProfile? {
        if (!cacheFile.exists()) return null
        return runCatching {
            json.decodeFromString<DeviceProfile>(cacheFile.readText())
        }.getOrNull()
    }

    suspend fun scanAndOptimize(): DeviceProfile = withContext(Dispatchers.IO) {
        val pm = appContext.packageManager
        val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)

        val totalRamMb = memInfo.totalMem / (1024L * 1024L)
        val availableRamMb = memInfo.availMem / (1024L * 1024L)
        val lowMemThresholdMb = memInfo.threshold / (1024L * 1024L)

        val statFs = StatFs(Environment.getDataDirectory().path)
        val freeStorageMb = (statFs.availableBlocksLong * statFs.blockSizeLong) / (1024L * 1024L)

        val isChromeOs = pm.hasSystemFeature("org.chromium.arc") ||
            pm.hasSystemFeature("org.chromium.arc.device_management")
        val isFoldable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            pm.hasSystemFeature(PackageManager.FEATURE_SENSOR_HINGE_ANGLE)
        } else {
            false
        }

        val config = appContext.resources.configuration
        val swDp = config.smallestScreenWidthDp
        val formFactor = when {
            isChromeOs -> DeviceFormFactor.CHROMEOS_DESKTOP
            isFoldable -> DeviceFormFactor.FOLDABLE
            swDp >= 600 -> DeviceFormFactor.TABLET
            else -> DeviceFormFactor.COMPACT_PHONE
        }

        val oemSkin = detectOemSkin(isChromeOs)
        val hasPhysicalKeyboard = config.keyboard == Configuration.KEYBOARD_QWERTY &&
            config.hardKeyboardHidden == Configuration.HARDKEYBOARDHIDDEN_NO
        val hasMousePointer = detectMousePointer()

        val batteryIntent = appContext.registerReceiver(
            null,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        )
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val batteryPct = if (level >= 0 && scale > 0) ((level * 100) / scale) else 100
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        val batteryTempC = (batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 300) ?: 300) / 10f

        val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as PowerManager
        val thermalCode = powerManager.currentThermalStatus
        val thermalLabel = thermalLabelFor(thermalCode)

        val (camCount, hasFront, hasBack) = inspectCameras()
        val hasVulkan = pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL)
        val openGlEs = am.deviceConfigurationInfo?.glEsVersion ?: "3.0"
        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(2)

        val devModeOn = isDeveloperModeEnabled(appContext)
        val shizukuInstalled = isPackageInstalled(pm, "moe.shizuku.privileged.api")
        val shizukuRunning = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        val termuxInstalled = isPackageInstalled(pm, "com.termux")

        val totalRamGb = totalRamMb / 1024.0
        val recommendedModel = when {
            (totalRamGb >= 11.0 || isChromeOs && totalRamGb >= 7.5) && freeStorageMb > 3500 ->
                catalogModels[2]
            totalRamGb >= 5.2 && freeStorageMb > 2000 ->
                catalogModels[1]
            else ->
                catalogModels[0]
        }

        val optimalThreads = max(2, min(cores - 2, if (totalRamGb >= 8.0) 6 else 4))
        val recommendedPowerMode = when {
            totalRamGb <= 4.2 || (!isCharging && batteryPct < 25) || thermalCode >= PowerManager.THERMAL_STATUS_MODERATE ->
                PowerModeTier.ECO_STEALTH
            totalRamGb >= 10.0 || isChromeOs ->
                PowerModeTier.NEURAL_BALANCE
            else ->
                PowerModeTier.NEURAL_BALANCE
        }

        val scanned = DeviceProfile(
            scannedAtEpochMs = System.currentTimeMillis(),
            manufacturer = Build.MANUFACTURER.orEmpty().replaceFirstChar { it.uppercase() },
            model = Build.MODEL.orEmpty(),
            oemSkin = oemSkin,
            androidVersion = Build.VERSION.RELEASE.orEmpty(),
            apiLevel = Build.VERSION.SDK_INT,
            primaryAbi = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a",
            supportedAbis = Build.SUPPORTED_ABIS.toList(),
            cpuCores = cores,
            totalRamMb = totalRamMb,
            availableRamMb = availableRamMb,
            lowMemoryThresholdMb = lowMemThresholdMb,
            freeStorageMb = freeStorageMb,
            hasVulkan = hasVulkan,
            hasNnapi = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q,
            openGlEsVersion = openGlEs,
            formFactor = formFactor,
            smallestScreenWidthDp = swDp,
            hasPhysicalKeyboard = hasPhysicalKeyboard,
            hasMousePointer = hasMousePointer,
            batteryPercent = batteryPct,
            isCharging = isCharging,
            batteryTempCelsius = batteryTempC,
            thermalStatusCode = thermalCode,
            thermalStatusLabel = thermalLabel,
            cameraCount = camCount,
            hasFrontCamera = hasFront,
            hasBackCamera = hasBack,
            hasHardwareAec = runCatching { AcousticEchoCanceler.isAvailable() }.getOrDefault(false),
            hasHardwareNoiseSuppressor = runCatching { NoiseSuppressor.isAvailable() }.getOrDefault(false),
            isDeveloperModeEnabled = devModeOn,
            isShizukuInstalled = shizukuInstalled,
            isShizukuRunning = shizukuRunning,
            isTermuxInstalled = termuxInstalled,
            recommendedModel = recommendedModel,
            optimalInferenceThreads = optimalThreads,
            recommendedPowerMode = recommendedPowerMode,
            useDualPaneLayout = formFactor == DeviceFormFactor.TABLET ||
                formFactor == DeviceFormFactor.CHROMEOS_DESKTOP ||
                swDp >= 600
        )

        cacheFile.parentFile?.mkdirs()
        runCatching { cacheFile.writeText(json.encodeToString(scanned)) }
        _profile.value = scanned
        scanned
    }

    /**
     * Lightweight live telemetry snapshot polled strictly while Home/Scan HUD is foregrounded.
     */
    fun readLiveTelemetry(): LiveTelemetry {
        val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)
        val totalRamMb = (memInfo.totalMem / (1024L * 1024L)).coerceAtLeast(1L)
        val availRamMb = memInfo.availMem / (1024L * 1024L)
        val usedPct = (((totalRamMb - availRamMb) * 100) / totalRamMb).toInt().coerceIn(0, 100)

        val batteryIntent = appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, 100) ?: 100
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val batteryPct = if (scale > 0) (level * 100) / scale else 100
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        val tempC = (batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 300) ?: 300) / 10f

        val pm = appContext.getSystemService(Context.POWER_SERVICE) as PowerManager
        val thermal = pm.currentThermalStatus

        val healthStatus = when {
            thermal >= PowerManager.THERMAL_STATUS_SEVERE || usedPct >= 92 -> "HIGH LOAD"
            thermal >= PowerManager.THERMAL_STATUS_MODERATE || usedPct >= 82 -> "MODERATE"
            else -> "OPTIMAL"
        }

        return LiveTelemetry(
            ramUsedPercent = usedPct,
            availableRamMb = availRamMb,
            totalRamMb = totalRamMb,
            batteryPercent = batteryPct,
            isCharging = isCharging,
            batteryTempCelsius = tempC,
            thermalStatusCode = thermal,
            thermalLabel = thermalLabelFor(thermal),
            systemHealthStatus = healthStatus
        )
    }

    data class LiveTelemetry(
        val ramUsedPercent: Int,
        val availableRamMb: Long,
        val totalRamMb: Long,
        val batteryPercent: Int,
        val isCharging: Boolean,
        val batteryTempCelsius: Float,
        val thermalStatusCode: Int,
        val thermalLabel: String,
        val systemHealthStatus: String
    )

    private fun detectOemSkin(isChromeOs: Boolean): OemSkin {
        if (isChromeOs) return OemSkin.CHROMEOS_ARC
        val brand = "${Build.MANUFACTURER} ${Build.BRAND}".lowercase()
        return when {
            brand.contains("vivo") || brand.contains("iqoo") -> OemSkin.VIVO_FUNTOUCH_ORIGIN
            brand.contains("oppo") || brand.contains("realme") -> OemSkin.OPPO_COLOROS
            brand.contains("xiaomi") || brand.contains("redmi") || brand.contains("poco") -> OemSkin.XIAOMI_MIUI_HYPEROS
            brand.contains("samsung") -> OemSkin.SAMSUNG_ONEUI
            brand.contains("oneplus") -> OemSkin.ONEPLUS_OXYGENOS
            brand.contains("google") -> OemSkin.GOOGLE_PIXEL_AOSP
            else -> OemSkin.GENERIC_ANDROID
        }
    }

    private fun detectMousePointer(): Boolean {
        return InputDevice.getDeviceIds().any { id ->
            val device = InputDevice.getDevice(id) ?: return@any false
            (device.sources and InputDevice.SOURCE_MOUSE) == InputDevice.SOURCE_MOUSE
        }
    }

    private fun inspectCameras(): Triple<Int, Boolean, Boolean> {
        return runCatching {
            val manager = appContext.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val ids = manager.cameraIdList
            var hasFront = false
            var hasBack = false
            for (id in ids) {
                val facing = manager.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.LENS_FACING)
                if (facing == CameraCharacteristics.LENS_FACING_FRONT) hasFront = true
                if (facing == CameraCharacteristics.LENS_FACING_BACK) hasBack = true
            }
            Triple(ids.size, hasFront, hasBack)
        }.getOrDefault(Triple(0, false, false))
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

    private fun thermalLabelFor(code: Int): String = when (code) {
        PowerManager.THERMAL_STATUS_NONE -> "Cool"
        PowerManager.THERMAL_STATUS_LIGHT -> "Warm"
        PowerManager.THERMAL_STATUS_MODERATE -> "Moderate"
        PowerManager.THERMAL_STATUS_SEVERE -> "Hot"
        PowerManager.THERMAL_STATUS_CRITICAL -> "Critical"
        PowerManager.THERMAL_STATUS_EMERGENCY, PowerManager.THERMAL_STATUS_SHUTDOWN -> "Emergency"
        else -> "Normal"
    }

    companion object {
        fun isDeveloperModeEnabled(context: Context): Boolean {
            return runCatching {
                Settings.Global.getInt(
                    context.contentResolver,
                    Settings.Global.DEVELOPMENT_SETTINGS_ENABLED,
                    0
                ) == 1
            }.getOrDefault(false)
        }
    }
}