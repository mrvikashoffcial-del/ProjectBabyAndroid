package com.projectbaby.ai.core

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale

data class AiCoreStatus(
    val isInstalled: Boolean,
    val versionName: String,
    val summary: String
)

object SystemAiCoreBridge {
    private const val AICORE_PACKAGE = "com.google.android.aicore"

    fun checkSystemAiCore(context: Context): AiCoreStatus {
        val pm = context.packageManager
        return runCatching {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(AICORE_PACKAGE, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(AICORE_PACKAGE, 0)
            }
            val ver = info.versionName ?: "installed"
            AiCoreStatus(
                isInstalled = true,
                versionName = ver,
                summary = "सर, आपके फ़ोन में Google AICore ($ver) मौजूद है—ऑन-डिवाइस AI ब्रिज तैयार है।"
            )
        }.getOrElse {
            AiCoreStatus(
                isInstalled = false,
                versionName = "Not Installed",
                summary = "सर, इस डिवाइस पर Google AICore सिस्टम सर्विस नहीं है, इसलिए बेबी अपना हल्का लोकल ऑफ़लाइन कोर और ऑनलाइन Gemini API इस्तेमाल कर रही है।"
            )
        }
    }

    fun tryEvaluateSimpleMath(rawInput: String): String? {
        val cleaned = rawInput.lowercase(Locale.ROOT)
            .replace("calculate", "")
            .replace("hisab karo", "")
            .replace("हिसाब करो", "")
            .replace("plus", "+")
            .replace("minus", "-")
            .replace("into", "*")
            .replace("multiply by", "*")
            .replace("divided by", "/")
            .replace("x", "*")
            .trim()

        val regex = Regex("""(-?\d+(?:\.\d+)?)\s*([+\-*/%])\s*(-?\d+(?:\.\d+)?)""")
        val match = regex.find(cleaned) ?: return null

        val a = match.groupValues[1].toBigDecimalOrNull() ?: return null
        val op = match.groupValues[2]
        val b = match.groupValues[3].toBigDecimalOrNull() ?: return null

        val result: BigDecimal = when (op) {
            "+" -> a.add(b)
            "-" -> a.subtract(b)
            "*" -> a.multiply(b)
            "/" -> {
                if (b.compareTo(BigDecimal.ZERO) == 0) {
                    return "सर, शून्य (0) से भाग नहीं दिया जा सकता।"
                }
                a.divide(b, 4, RoundingMode.HALF_UP).stripTrailingZeros()
            }
            "%" -> {
                if (b.compareTo(BigDecimal.ZERO) == 0) return null
                a.remainder(b)
            }
            else -> return null
        }

        val formatted = result.stripTrailingZeros().toPlainString()
        return "सर, ${a.toPlainString()} $op ${b.toPlainString()} का उत्तर $formatted है।"
    }
}
