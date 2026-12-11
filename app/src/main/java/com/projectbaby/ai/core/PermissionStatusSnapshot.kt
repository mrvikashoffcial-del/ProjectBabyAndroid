package com.projectbaby.ai.core

import android.Manifest
import android.annotation.SuppressLint
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import rikka.shizuku.Shizuku

data class PermissionStatusSnapshot(
    val recordAudioGranted: Boolean = false,
    val cameraGranted: Boolean = false,
    val notificationsGranted: Boolean = true,
    val contactsGranted: Boolean = false,
    val phoneStateGranted: Boolean = false,
    val answerCallsGranted: Boolean = false,
    val callPhoneGranted: Boolean = false,
    val smsGranted: Boolean = false,
    val bluetoothConnectGranted: Boolean = true,
    val accessibilityEnabled: Boolean = false,
    val overlayGranted: Boolean = false,
    val notificationListenerEnabled: Boolean = false,
    val batteryUnrestricted: Boolean = false,
    val isDefaultAssistant: Boolean = false,
    val isDefaultHomeLauncher: Boolean = false,
    val developerModeEnabled: Boolean = false,
    val shizukuGranted: Boolean = false,
    val needsRestrictedSettingsHelper: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
) {
    val coreRuntimeScorePercent: Int
        get() {
            val checks = listOf(
                recordAudioGranted,
                cameraGranted,
                notificationsGranted,
                contactsGranted,
                phoneStateGranted,
                overlayGranted,
                batteryUnrestricted
            )
            return (checks.count { it } * 100) / checks.size
        }
}

/**
 * Centralized 1-Tap Permission & Settings Hub Manager.
 * Auto-refreshes live states on ON_RESUME and provides direct Settings deep-links,
 * Android 13/14/15 Sideloaded Restricted Settings helper, and OEM Auto-Start tips.
 */
class PermissionManager(context: Context) {

    private val appContext = context.applicationContext
    private val _status = MutableStateFlow(PermissionStatusSnapshot())
    val status: StateFlow<PermissionStatusSnapshot> = _status.asStateFlow()

    init {
        refreshStatus()
    }

    /**
     * Exact runtime permission batch dynamically filtered for the current Android API level.
     */
    fun getRuntimePermissionsBatch(includeOptionalSms: Boolean = true): Array<String> {
        val list = mutableListOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.CAMERA,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.ANSWER_PHONE_CALLS,
            Manifest.permission.CALL_PHONE
        )
        if (includeOptionalSms) {
            list += Manifest.permission.SEND_SMS
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            list += Manifest.permission.POST_NOTIFICATIONS
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            list += Manifest.permission.BLUETOOTH_CONNECT
        }
        return list.toTypedArray()
    }

    fun refreshStatus(): PermissionStatusSnapshot {
        val snapshot = PermissionStatusSnapshot(
            recordAudioGranted = isGranted(Manifest.permission.RECORD_AUDIO),
            cameraGranted = isGranted(Manifest.permission.CAMERA),
            notificationsGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                isGranted(Manifest.permission.POST_NOTIFICATIONS)
            } else true,
            contactsGranted = isGranted(Manifest.permission.READ_CONTACTS),
            phoneStateGranted = isGranted(Manifest.permission.READ_PHONE_STATE),
            answerCallsGranted = isGranted(Manifest.permission.ANSWER_PHONE_CALLS),
            callPhoneGranted = isGranted(Manifest.permission.CALL_PHONE),
            smsGranted = isGranted(Manifest.permission.SEND_SMS),
            bluetoothConnectGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                isGranted(Manifest.permission.BLUETOOTH_CONNECT)
            } else true,
            accessibilityEnabled = isAccessibilityServiceEnabled(),
            overlayGranted = Settings.canDrawOverlays(appContext),
            notificationListenerEnabled = isNotificationListenerEnabled(),
            batteryUnrestricted = isIgnoringBatteryOptimizations(),
            isDefaultAssistant = isDefaultAssistantApp(),
            isDefaultHomeLauncher = isDefaultHomeLauncher(),
            developerModeEnabled = DeviceAutoOptimizer.isDeveloperModeEnabled(appContext),
            shizukuGranted = isShizukuPermissionGranted(),
            needsRestrictedSettingsHelper = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                (!isAccessibilityServiceEnabled() || !isNotificationListenerEnabled())
        )
        _status.value = snapshot
        return snapshot
    }

    private fun isGranted(permission: String): Boolean {
        return ContextCompat.checkSelfPermission(appContext, permission) == PackageManager.PERMISSION_GRANTED
    }

    private fun isAccessibilityServiceEnabled(): Boolean {
        val expected = ComponentName(
            appContext.packageName,
            "com.projectbaby.ai.automation.BabyAccessibilityService"
        ).flattenToString()
        val enabledServices = Settings.Secure.getString(
            appContext.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return enabledServices.split(':').any {
            it.equals(expected, ignoreCase = true) ||
                it.contains("${appContext.packageName}/", ignoreCase = true)
        }
    }

    private fun isNotificationListenerEnabled(): Boolean {
        val enabledListeners = Settings.Secure.getString(
            appContext.contentResolver,
            "enabled_notification_listeners"
        ) ?: return false
        return enabledListeners.contains(appContext.packageName, ignoreCase = true)
    }

    private fun isIgnoringBatteryOptimizations(): Boolean {
        val pm = appContext.getSystemService(Context.POWER_SERVICE) as PowerManager
        return pm.isIgnoringBatteryOptimizations(appContext.packageName)
    }

    private fun isDefaultAssistantApp(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = appContext.getSystemService(RoleManager::class.java)
            if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_ASSISTANT)) {
                return roleManager.isRoleHeld(RoleManager.ROLE_ASSISTANT)
            }
        }
        val current = Settings.Secure.getString(appContext.contentResolver, "assistant") ?: ""
        return current.contains(appContext.packageName, ignoreCase = true)
    }

    fun isDefaultHomeLauncher(): Boolean {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolved = appContext.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        return resolved?.activityInfo?.packageName == appContext.packageName
    }

    private fun isShizukuPermissionGranted(): Boolean {
        return runCatching {
            Shizuku.pingBinder() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
    }

    // --- Direct 1-Tap Android Settings Deep-Link Intents ---

    fun createAccessibilitySettingsIntent(): Intent =
        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun createAppDetailsRestrictedSettingsIntent(): Intent =
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", appContext.packageName, null)
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun createOverlaySettingsIntent(): Intent =
        Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${appContext.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun createNotificationListenerIntent(): Intent =
        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    @SuppressLint("BatteryLife")
    fun createIgnoreBatteryOptimizationIntent(): Intent =
        Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.parse("package:${appContext.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun createDefaultAssistantIntent(): Intent {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = appContext.getSystemService(RoleManager::class.java)
            if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_ASSISTANT)) {
                return roleManager.createRequestRoleIntent(RoleManager.ROLE_ASSISTANT)
            }
        }
        return Intent(Settings.ACTION_VOICE_INPUT_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun createHomeLauncherSettingsIntent(): Intent =
        Intent(Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun createDeveloperOptionsIntent(): Intent {
        return if (DeviceAutoOptimizer.isDeveloperModeEnabled(appContext)) {
            Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } else {
            Intent(Settings.ACTION_DEVICE_INFO_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun requestShizukuPermission(requestCode: Int = 7003): Boolean {
        return runCatching {
            if (Shizuku.pingBinder() && !Shizuku.isPreV11()) {
                Shizuku.requestPermission(requestCode)
                true
            } else {
                false
            }
        }.getOrDefault(false)
    }

    fun getOemAutoStartTip(oemSkin: OemSkin): String = when (oemSkin) {
        OemSkin.VIVO_FUNTOUCH_ORIGIN ->
            "Vivo FuntouchOS/OriginOS: Settings -> Battery -> Background power consumption -> Allow 'Baby AI' + enable Autostart in iManager."
        OemSkin.OPPO_COLOROS ->
            "Oppo/Realme ColorOS: Settings -> Apps -> Auto-launch -> Allow 'Baby AI' & lock app in Recents."
        OemSkin.XIAOMI_MIUI_HYPEROS ->
            "Xiaomi MIUI/HyperOS: App Info -> Autostart ON + Battery Saver -> No Restrictions."
        OemSkin.SAMSUNG_ONEUI ->
            "Samsung OneUI: Settings -> Battery -> Background usage limits -> Add 'Baby AI' to Never Sleeping Apps."
        OemSkin.ONEPLUS_OXYGENOS ->
            "OnePlus OxygenOS: App Info -> Battery Usage -> Allow Background Activity & Auto-Launch."
        OemSkin.GOOGLE_PIXEL_AOSP ->
            "Pixel / Stock Android: App Info -> App Battery Usage -> Unrestricted."
        OemSkin.CHROMEOS_ARC ->
            "ChromeOS Android Container: Keeps Baby active seamlessly while ChromeOS session is awake."
        OemSkin.GENERIC_ANDROID ->
            "Android Battery Settings: Set 'Baby AI' to Unrestricted for reliable background wake-word."
    }
}