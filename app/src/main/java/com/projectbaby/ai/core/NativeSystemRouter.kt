package com.projectbaby.ai.core

import android.accessibilityservice.AccessibilityService
import android.app.ActivityManager
import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.provider.Settings
import com.projectbaby.ai.automation.BabyAccessibilityService
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object NativeSystemRouter {

    fun tryExecuteOfflineCommand(context: Context, rawQuery: String): String? {
        val q = rawQuery.trim().lowercase(Locale.ROOT)
        if (q.isBlank()) return null

        // Smart Notes & Reminders (Shadow-Space Separated)
        if (q.startsWith("save note ") || q.startsWith("note save karo ") || q.startsWith("नोट सेव करो ")) {
            val content = rawQuery.trim()
                .replace(Regex("^(save note|note save karo|नोट सेव करो)\\s+", RegexOption.IGNORE_CASE), "")
            return SmartNotesVault.addNote(context, content)
        }
        if (q.contains("show notes") || q.contains("mere notes") || q.contains("मेरे नोट्स")) {
            return SmartNotesVault.listNotes(context)
        }
        if (q.startsWith("remind me ") || q.startsWith("reminder set karo ") || q.startsWith("रिमाइंडर सेट करो ")) {
            val content = rawQuery.trim()
                .replace(Regex("^(remind me|reminder set karo|रिमाइंडर सेट करो)\\s+", RegexOption.IGNORE_CASE), "")
            return SmartNotesVault.addReminder(context, content)
        }
        if (q.contains("show reminders") || q.contains("mere reminders") || q.contains("मेरे रिमाइंडर")) {
            return SmartNotesVault.listReminders(context)
        }

        // System AICore Status & Instant Offline Math
        if (q.contains("aicore") || q.contains("offline ai status") || q.contains("ऑफ़लाइन एआई")) {
            return SystemAiCoreBridge.checkSystemAiCore(context).summary
        }
        val mathAnswer = SystemAiCoreBridge.tryEvaluateSimpleMath(q)
        if (mathAnswer != null) {
            return mathAnswer
        }

        // Brave Custom Tabs Smart Web Search
        if (q.startsWith("search ") || q.contains("par search karo") || q.contains("पर सर्च करो")) {
            val cleanQuery = q
                .removePrefix("search ")
                .replace("brave par search karo", "")
                .replace("google par search karo", "")
                .replace("par search karo", "")
                .replace("पर सर्च करो", "")
                .replace("brave", "")
                .replace("google", "")
                .trim()
            if (cleanQuery.isNotBlank()) {
                BraveCustomTabRouter.searchWeb(context, cleanQuery)
                return "सर, Brave में '$cleanQuery' सर्च खोला जा रहा है।"
            }
        }

        // Shadow Space & Encrypted Cloud Sync Status Commands
        if (q.contains("shadow space") || q.contains("privacy status") || q.contains("क्लोन स्पेस")) {
            val configured = ShadowSpaceManager.isConfigured(context)
            val profile = ShadowSpaceManager.activeProfile.value.name
            val statusText = if (configured) "सक्रिय है (वर्तमान प्रोफ़ाइल: $profile)" else "अभी सेट नहीं किया गया है"
            return "सर, Dual-PIN Shadow Space $statusText।"
        }
        if (q.contains("cloud sync") || q.contains("क्लाउड सिंक")) {
            EncryptedCloudSyncEngine.loadState(context)
            val enabled = EncryptedCloudSyncEngine.syncEnabled.value
            return if (enabled) {
                "सर, वैकल्पिक AES-256 एन्क्रिप्टेड क्लाउड सिंक चालू है।"
            } else {
                "सर, वैकल्पिक AES-256 क्लाउड सिंक अभी बंद है—आपका सारा डेटा केवल आपके फ़ोन पर सुरक्षित है।"
            }
        }

        // Avatar Persona Voice Commands
        if (q.contains("anime avatar") || q.contains("anime persona") || q.contains("एनीमे अवतार")) {
            AvatarPersonaStore.select(context, BabyAvatarPersona.ANIME_GUARDIAN)
            return "सर, आपका अवतार स्टाइल 'Anime Guardian' पर सेट कर दिया गया है।"
        }
        if (q.contains("aether avatar") || q.contains("aether core") || q.contains("3d avatar")) {
            AvatarPersonaStore.select(context, BabyAvatarPersona.AETHER_CORE)
            return "सर, आपका अवतार स्टाइल 'Aether Core' पर सेट कर दिया गया है।"
        }
        if (q.contains("minimal avatar") || q.contains("minimal dot")) {
            AvatarPersonaStore.select(context, BabyAvatarPersona.MINIMAL_DOT)
            return "सर, शांत 'Minimal Dot' अवतार मोड सक्रिय कर दिया गया है।"
        }

        // 0. Power Mode & Transition Style Voice Commands
        if (q.contains("battery saver") || q.contains("eco mode") || q.contains("बैटरी सेवर")) {
            return "सर, अल्ट्रा बैटरी सेवर मोड सक्रिय करने के लिए ऊपर के पावर बैज या सेटिंग्स से 'BATTERY SAVER' चुनें—इस मोड में सभी नियॉन एनिमेशन शांत होकर बैटरी की खपत न्यूनतम हो जाती है।"
        }
        if (q.contains("advance mode") || q.contains("full advance") || q.contains("एडवांस मोड")) {
            return "सर, 'FULL ADVANCE' मोड में सभी नियॉन लाइट्स, 60 FPS लिक्विड एनिमेशन और एडवांस फीचर्स पूरी क्षमता पर चलते हैं।"
        }
        if (q.contains("balance mode") || q.contains("बैलेंस मोड")) {
            return "सर, 'SMART BALANCE' मोड में स्मूथ 30 FPS ट्रांज़िशन और बैटरी बचत का संतुलन बना रहता है।"
        }

        // 1. Live Screen Scroll, Back, Home & Click Commands
        if (q.contains("scroll down") || q.contains("upar sarkao") || q.contains("ऊपर सरकाओ") || q.contains("neeche dekho")) {
            val svc = BabyAccessibilityService.instance
                ?: return "सर, स्क्रीन स्क्रॉल करने के लिए Settings -> Accessibility में Project Baby को एक बार चालू कर दें।"
            svc.performScroll(down = true)
            return "सर, स्क्रीन नीचे स्क्रॉल कर दी गई है।"
        }
        if (q.contains("scroll up") || q.contains("neeche sarkao") || q.contains("नीचे सरकाओ") || q.contains("upar dekho")) {
            val svc = BabyAccessibilityService.instance
                ?: return "सर, स्क्रीन स्क्रॉल करने के लिए Settings -> Accessibility में Project Baby को एक बार चालू कर दें।"
            svc.performScroll(down = false)
            return "सर, स्क्रीन ऊपर स्क्रॉल कर दी गई है।"
        }
        if (q == "back" || q == "go back" || q.contains("peeche jao") || q.contains("वापस जाओ")) {
            val svc = BabyAccessibilityService.instance
                ?: return "सर, बैक करने के लिए Accessibility सर्विस चालू करें।"
            svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
            return "सर, पिछली स्क्रीन पर आ गए हैं।"
        }
        if (q == "go home" || q == "home screen" || q.contains("होम पर जाओ")) {
            val svc = BabyAccessibilityService.instance
                ?: return "सर, होम स्क्रीन पर जाने के लिए Accessibility सर्विस चालू करें।"
            svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
            return "सर, होम स्क्रीन पर आ गए हैं।"
        }
        val clickTarget = extractClickTarget(q)
        if (clickTarget != null) {
            val svc = BabyAccessibilityService.instance
                ?: return "सर, किसी भी बटन पर टैप करने के लिए Accessibility सर्विस चालू करें।"
            val clicked = svc.clickNodeByText(clickTarget)
            return if (clicked) {
                "सर, '$clickTarget' पर क्लिक कर दिया गया है।"
            } else {
                "सर, स्क्रीन पर '$clickTarget' नहीं दिखा—थोड़ा स्क्रॉल करके फिर बोलें।"
            }
        }

        // 2. YouTube Song / Video Direct Search & Play
        if ((q.contains("youtube") || q.contains("यूट्यूब")) &&
            (q.contains("play") || q.contains("chalao") || q.contains("चलाओ") || q.contains("gaana") || q.contains("song"))
        ) {
            val songQuery = q.replace("youtube", "")
                .replace("यूट्यूब", "")
                .replace("par", "")
                .replace("पर", "")
                .replace("play", "")
                .replace("chalao", "")
                .replace("चलाओ", "")
                .replace("gaana", "")
                .replace("song", "")
                .trim()
                .ifBlank { "trending hindi songs" }
            val ytIntent = Intent(Intent.ACTION_SEARCH).apply {
                setPackage("com.google.android.youtube")
                putExtra(SearchManager.QUERY, songQuery)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val started = runCatching { context.startActivity(ytIntent); true }.getOrDefault(false)
            if (!started) {
                val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(songQuery))).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                runCatching { context.startActivity(webIntent) }
            }
            return "सर, YouTube पर '$songQuery' चलाया जा रहा है।"
        }

        // 3. Battery & System Status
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

        // 4. Time & Date
        if (q == "time" || q == "date" || q.contains("what time") || q.contains("समय") || q.contains("तारीख")) {
            val sdf = SimpleDateFormat("hh:mm a, EEEE, dd MMM yyyy", Locale.getDefault())
            return "सर, अभी ${sdf.format(Date())} हो रहे हैं।"
        }

        // 5. System Settings Shortcuts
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

        // 6. App Launch Commands
        val appTarget = extractAppTarget(q)
        if (appTarget != null) {
            val launched = launchAppByKeyword(context, appTarget)
            if (launched != null) {
                return "सर, $launched खोल दिया गया है।"
            }
        }
        return null
    }

    private fun extractClickTarget(q: String): String? {
        return when {
            q.startsWith("click on ") -> q.removePrefix("click on ").trim()
            q.startsWith("click ") -> q.removePrefix("click ").trim()
            q.startsWith("tap on ") -> q.removePrefix("tap on ").trim()
            q.startsWith("tap ") -> q.removePrefix("tap ").trim()
            q.endsWith(" par click karo") -> q.removeSuffix(" par click karo").trim()
            q.endsWith(" पर क्लिक करो") -> q.removeSuffix(" पर क्लिक करो").trim()
            else -> null
        }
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
