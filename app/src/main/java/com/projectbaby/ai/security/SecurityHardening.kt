package com.projectbaby.ai.security

import java.io.File
import java.net.Inet4Address
import java.net.InetAddress
import java.net.URI

/**
 * Zero-Trust Runtime Security Hardening:
 * - Hard destructive command denylist (for Termux / CLI / Shizuku skills)
 * - Canonical path traversal guard (for Skill Store install/removal)
 * - Accessibility Privacy Shield (banking, UPI, authenticator & password masking)
 * - Strict RFC-1918 LAN IP validator for optional PC OpenMausBot/Ollama Bridge
 */
object SecurityHardening {

    private val DESTRUCTIVE_PATTERNS = listOf(
        Regex("""\brm\s+(-[a-zA-Z]*r[a-zA-Z]*f|-[a-zA-Z]*f[a-zA-Z]*r)\s+/(\s|$|\*)"""),
        Regex("""\bmkfs(\.[a-z0-9]+)?\b""", RegexOption.IGNORE_CASE),
        Regex("""\bdd\s+if=.*of=/dev/""", RegexOption.IGNORE_CASE),
        Regex(""":\(\)\s*\{\s*:\|:\s*&\s*\}\s*;"""),
        Regex("""(^|\s|;|&)su(\s|$)"""),
        Regex("""\bfastboot\b""", RegexOption.IGNORE_CASE),
        Regex("""\bpm\s+uninstall\b""", RegexOption.IGNORE_CASE),
        Regex("""\b(curl|wget)\b.*\|\s*(sh|bash|zsh)\b""", RegexOption.IGNORE_CASE),
        Regex("""\bchmod\s+(-R\s+)?777\s+/"""),
        Regex("""\breboot\s+(bootloader|recovery)\b""", RegexOption.IGNORE_CASE),
        Regex("""\bformat\s+/""", RegexOption.IGNORE_CASE)
    )

    val DEFAULT_PRIVACY_SHIELD_PACKAGES: Set<String> = setOf(
        // Indian UPI & Banking
        "com.google.android.apps.nbu.paisa.user",
        "com.phonepe.app",
        "net.one97.paytm",
        "in.org.npci.upiapp",
        "com.sbi.lotusintouch",
        "com.snapwork.hdfc",
        "com.csam.icici.bank.imobile",
        "com.axis.mobile",
        "com.msf.kbank.mobile",
        "com.dreamplug.androidapp",
        // Global Banking & Authenticators & Password Managers
        "com.google.android.apps.authenticator2",
        "com.azure.authenticator",
        "com.authy.authy",
        "com.x8bit.bitwarden",
        "com.onepassword.android",
        "keepass2android.keepass2android",
        "com.paypal.android.p2pmobile"
    )

    private val SENSITIVE_FIELD_KEYWORDS = listOf(
        "password", "passcode", "cvv", "cvc", "upi pin", "mpin", "atm pin",
        "card number", "credit card", "debit card", "secret key", "seed phrase",
        "recovery phrase", "otp", "one time password", "security code"
    )

    data class CommandValidationResult(
        val allowed: Boolean,
        val reason: String
    )

    fun validateShellCommand(command: String): CommandValidationResult {
        val trimmed = command.trim()
        if (trimmed.isEmpty()) {
            return CommandValidationResult(false, "Empty command rejected.")
        }
        for (pattern in DESTRUCTIVE_PATTERNS) {
            if (pattern.containsMatchIn(trimmed)) {
                return CommandValidationResult(
                    false,
                    "Blocked by Zero-Trust Hard Denylist: destructive or privilege-escalation pattern detected."
                )
            }
        }
        return CommandValidationResult(true, "Passed static Zero-Trust inspection (Tier C approval still required).")
    }

    /**
     * Ensures file operations strictly stay within the designated sandbox directory.
     */
    fun isInsideDirectory(baseDir: File, target: File): Boolean {
        return runCatching {
            val basePath = baseDir.canonicalPath.trimEnd(File.separatorChar) + File.separatorChar
            val targetPath = target.canonicalPath
            targetPath.startsWith(basePath)
        }.getOrDefault(false)
    }

    fun sanitizeSkillSlug(raw: String): String {
        val cleaned = raw.lowercase()
            .replace(Regex("[^a-z0-9_-]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
        return cleaned.take(48).ifEmpty { "skill_${System.currentTimeMillis()}" }
    }

    fun isPackagePrivacyShielded(
        packageName: String?,
        userBlacklistedPackages: Set<String> = emptySet()
    ): Boolean {
        if (packageName.isNullOrBlank()) return false
        return packageName in DEFAULT_PRIVACY_SHIELD_PACKAGES ||
            packageName in userBlacklistedPackages ||
            packageName.contains("bank", ignoreCase = true) ||
            packageName.contains("authenticator", ignoreCase = true) ||
            packageName.contains("wallet", ignoreCase = true)
    }

    fun isSensitiveInputField(
        isPasswordNode: Boolean,
        hintText: String?,
        contentDescription: String?,
        viewIdName: String?
    ): Boolean {
        if (isPasswordNode) return true
        val combined = listOfNotNull(hintText, contentDescription, viewIdName)
            .joinToString(" ")
            .lowercase()
        if (combined.isBlank()) return false
        return SENSITIVE_FIELD_KEYWORDS.any { combined.contains(it) }
    }

    /**
     * Validates that cleartext HTTP PC Bridge URLs are strictly private LAN or Tailscale IPs.
     * Public endpoints MUST use HTTPS.
     */
    fun isAllowedPcBridgeUrl(url: String): Boolean {
        val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase() ?: return false
        val host = uri.host ?: return false

        if (scheme == "https") return true
        if (scheme != "http") return false

        if (host == "localhost" || host == "127.0.0.1" || host.endsWith(".local")) return true

        return runCatching {
            val addr = InetAddress.getByName(host)
            if (addr !is Inet4Address) return false
            val bytes = addr.address
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            // RFC-1918 (10.x, 172.16-31.x, 192.168.x) + Tailscale CGNAT (100.64-127.x)
            (b0 == 10) ||
                (b0 == 172 && b1 in 16..31) ||
                (b0 == 192 && b1 == 168) ||
                (b0 == 100 && b1 in 64..127)
        }.getOrDefault(false)
    }
}