package com.projectbaby.ai.automation

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Intent
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.projectbaby.ai.security.SecurityHardening
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

data class CapturedNotification(
    val key: String,
    val packageName: String,
    val senderTitle: String,
    val messageBody: String,
    val timestampMs: Long,
    val canDirectReply: Boolean
)

/**
 * Layer 2 — Smart Notification Listener (WhatsApp / SMS / Messaging Alerts):
 * - Captures non-sensitive incoming alerts while strictly enforcing the Zero-Trust Privacy Shield
 *   (unconditionally skips banking/authenticator/wallet apps and OTP/CVV/PIN verification messages).
 * - Supports hands-free inline RemoteInput Direct Reply directly from Baby voice/text commands.
 */
class BabyNotificationListener : NotificationListenerService() {

    companion object {
        @Volatile
        var instance: BabyNotificationListener? = null
            private set

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val _recentNotifications = MutableStateFlow<List<CapturedNotification>>(emptyList())
        val recentNotifications: StateFlow<List<CapturedNotification>> = _recentNotifications.asStateFlow()

        private val replyActions = ConcurrentHashMap<String, Pair<PendingIntent, RemoteInput>>()
        private val userBlacklistedPackages = ConcurrentHashMap.newKeySet<String>()

        fun updateUserBlacklist(packages: Set<String>) {
            userBlacklistedPackages.clear()
            userBlacklistedPackages.addAll(packages)
        }

        fun clearCapturedHistory() {
            _recentNotifications.value = emptyList()
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
        _isConnected.value = true
    }

    override fun onListenerDisconnected() {
        _isConnected.value = false
        if (instance === this) instance = null
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val pkg = sbn.packageName ?: return
        if (pkg == packageName || SecurityHardening.isPackagePrivacyShielded(pkg, userBlacklistedPackages)) {
            return
        }

        val notification = sbn.notification ?: return
        if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return

        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()
        val standardText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        val body = bigText.ifBlank { standardText }

        if (title.isBlank() || body.isBlank()) return

        // Zero-Trust Privacy Shield: never capture OTPs, PINs, CVVs, or verification codes
        val lowerCombined = "$title $body".lowercase()
        if (containsSensitiveCredentialText(lowerCombined)) {
            return
        }

        val directReplyPair = extractReplyAction(notification)
        if (directReplyPair != null) {
            replyActions[sbn.key] = directReplyPair
        } else {
            replyActions.remove(sbn.key)
        }

        val item = CapturedNotification(
            key = sbn.key,
            packageName = pkg,
            senderTitle = title.take(120),
            messageBody = body.take(280),
            timestampMs = sbn.postTime,
            canDirectReply = directReplyPair != null
        )

        val updated = (listOf(item) + _recentNotifications.value.filterNot { it.key == sbn.key }).take(25)
        _recentNotifications.value = updated
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn == null) return
        replyActions.remove(sbn.key)
    }

    override fun onDestroy() {
        _isConnected.value = false
        replyActions.clear()
        if (instance === this) instance = null
        super.onDestroy()
    }

    /**
     * Sends an inline direct reply via Android RemoteInput without opening the target messaging app.
     */
    fun sendDirectReply(notificationKey: String, replyText: String): Boolean {
        val cleanReply = replyText.trim()
        if (cleanReply.isEmpty()) return false
        val (pendingIntent, remoteInput) = replyActions[notificationKey] ?: return false
        return runCatching {
            val fillIn = Intent()
            val bundle = Bundle().apply {
                putCharSequence(remoteInput.resultKey, cleanReply)
            }
            RemoteInput.addResultsToIntent(arrayOf(remoteInput), fillIn, bundle)
            pendingIntent.send(this, 0, fillIn)
            true
        }.getOrDefault(false)
    }

    /**
     * Convenience helper to reply to the most recent reply-capable message from a given sender name.
     */
    fun replyToSenderByName(senderQuery: String, replyText: String): Boolean {
        val match = _recentNotifications.value.firstOrNull {
            it.canDirectReply && it.senderTitle.contains(senderQuery.trim(), ignoreCase = true)
        } ?: return false
        return sendDirectReply(match.key, replyText)
    }

    private fun extractReplyAction(notification: Notification): Pair<PendingIntent, RemoteInput>? {
        val actions = notification.actions ?: return null
        for (action in actions) {
            val inputs = action.remoteInputs ?: continue
            val textInput = inputs.firstOrNull { it.allowFreeFormInput }
            if (textInput != null && action.actionIntent != null) {
                return action.actionIntent to textInput
            }
        }
        return null
    }

    private fun containsSensitiveCredentialText(lowerText: String): Boolean {
        val blockedTerms = listOf(
            "otp", "one time password", "one-time password", "verification code",
            "security code", "cvv", "cvc", "upi pin", "mpin", "atm pin",
            "do not share", "login code", "2fa code", "passcode"
        )
        return blockedTerms.any { lowerText.contains(it) }
    }
}