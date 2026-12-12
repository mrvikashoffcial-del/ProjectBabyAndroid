package com.projectbaby.ai.core

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.provider.Settings
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object NativeSystemRouter {

    fun tryExecuteOfflineCommand(context: Context, rawQuery: String): String? {
        val q = rawQuery.trim().lowercase(Locale.ROOT)
        if (q.isBlank()) return null

        if (q.contains("battery") || q.contains("बैटरी") ||
            q.contains("system update") || q.contains("सिस्टम") ||
            q.contains("system status") || q.contains("phone status") || q.contains("ram")
        ) {
            val bm = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = bm?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = bm?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
            val pct = if (level >= 0 && scale > 0) (level * 100) / scale else -1
            val status = bm?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL

            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val memInfo = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(memInfo)
            val availMb = memInfo.availMem / (1024 * 1024)
            val totalMb = memInfo.totalMem / (1024 * 1024)

            val chargeText = if (isCharging) "चार्ज हो रही है" else "बैटरी पर चल रहा है"
            return "सर, सिस्टम रिपोर्ट तैयार है: बैटरी $pct% है ($chargeText), खाली RAM ${availMb} MB / ${totalMb} MB है, और डिवाइस Android ${Build.VERSION.RELEASE} पर स्मूथ चल रहा है।"
        }

        if (q == "time" || q == "date" || q.contains("what time") || q.contains("समय") || q.contains("तारीख")) {
            val sdf = SimpleDateFormat("hh:mm a, EEEE, dd MMM yyyy", Locale.getDefault())
            return "सर, अभी ${sdf.format(Date())} हो रहे हैं।"
        }

        if (q.contains("wifi") || q.contains("wi-fi")) {
            openSettingsScreen(context, Settings.ACTION_WIFI_SETTINGS)
            return "सर, Wi-Fi सेटिंग्स खोल दी गई हैं।"
        }
        if (q.contains("bluetooth") || q.contains("ब्लूटूथ")) {
            openSettingsScreen(context, Settings.ACTION_BLUETOOTH_SETTINGS)
            return "सर, Bluetooth सेटिंग्स खोल दी गई हैं।"
        }
        if (q.contains("developer option")) {
            openSettingsScreen(context, Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
            return "सर, Developer Options खोल दिए गए हैं।"
        }
        if (q.contains("accessibility")) {
            openSettingsScreen(context, Settings.ACTION_ACCESSIBILITY_SETTINGS)
            return "सर, Accessibility सेटिंग्स खोल दी गई हैं।"
        }
        if (q == "open settings" || q == "settings" || q.contains("सेटिंग")) {
            openSettingsScreen(context, Settings.ACTION_SETTINGS)
            return "सर, फ़ोन की मुख्य सेटिंग्स खोल दी गई हैं।"
        }

        val appTarget = extractAppTarget(q)
        if (appTarget != null) {
            val launched = launchAppByKeyword(context, appTarget)
            if (launched != null) {
                return "सर, $launched खोल दिया गया है।"
            }
        }
        return null
    }

    private fun extractAppTarget(q: String): String? {
        return when {
            q.startsWith("open ") -> q.removePrefix("open ").trim()
            q.startsWith("launch ") -> q.removePrefix("launch ").trim()
            q.startsWith("start ") -> q.removePrefix("start ").trim()
            q.endsWith(" kholo") -> q.removeSuffix(" kholo").trim()
            q.endsWith(" खोलो") -> q.removeSuffix(" खोलो").trim()
            else -> null
        }
    }

    private fun launchAppByKeyword(context: Context, keyword: String): String? {
        val pm = context.packageManager
        val knownPackages = mapOf(
            "youtube" to listOf("com.google.android.youtube"),
            "यूट्यूब" to listOf("com.google.android.youtube"),
            "brave" to listOf("com.brave.browser"),
            "ब्रेव" to listOf("com.brave.browser"),
            "chrome" to listOf("com.android.chrome"),
            "क्रोम" to listOf("com.android.chrome"),
            "whatsapp business" to listOf("com.whatsapp.w4b"),
            "whatsapp" to listOf("com.whatsapp", "com.whatsapp.w4b"),
            "telegram" to listOf("org.telegram.messenger"),
            "play store" to listOf("com.android.vending"),
            "camera" to listOf("com.android.camera", "com.oppo.camera", "com.sec.android.app.camera"),
            "calculator" to listOf("com.google.android.calculator", "com.android.calculator2", "com.vivo.calculator"),
            "maps" to listOf("com.google.android.apps.maps"),
            "gmail" to listOf("com.google.android.gm")
        )

        for ((key, pkgs) in knownPackages) {
            if (keyword.contains(key)) {
                for (pkg in pkgs) {
                    val launchIntent = pm.getLaunchIntentForPackage(pkg)
                    if (launchIntent != null) {
                        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        context.startActivity(launchIntent)
                        return key.replaceFirstChar { it.uppercase() }
                    }
                }
            }
        }

        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val apps = pm.queryIntentActivities(mainIntent, 0)
        for (info in apps) {
            val label = info.loadLabel(pm)?.toString() ?: continue
            if (label.lowercase(Locale.ROOT).contains(keyword)) {
                val launchIntent = pm.getLaunchIntentForPackage(info.activityInfo.packageName)
                if (launchIntent != null) {
                    launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(launchIntent)
                    return label
                }
            }
        }
        return null
    }

    private fun openSettingsScreen(context: Context, action: String) {
        val intent = Intent(action).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }
}
