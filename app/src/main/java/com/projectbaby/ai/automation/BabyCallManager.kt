package com.projectbaby.ai.automation

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import android.telecom.TelecomManager
import android.telephony.SmsManager
import androidx.core.content.ContextCompat
import com.projectbaby.ai.brain.DecisionEngine
import com.projectbaby.ai.security.ZeroTrustVault
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class IncomingCallInfo(
    val phoneNumber: String,
    val contactName: String,
    val timestampMs: Long = System.currentTimeMillis()
)

enum class BusyCallHandlingMode {
    RING_NORMALLY,
    SILENCE_AND_NOTIFY,
    AUTO_SMS_BUSY,
    AI_SPEAKER_GREETING
}

class BabyCallManager(
    private val context: Context,
    private val vault: ZeroTrustVault,
    private val decisionEngine: DecisionEngine
) {
    private val prefs = context.getSharedPreferences("project_baby_call_prefs", Context.MODE_PRIVATE)

    private val _busyMode = MutableStateFlow(loadSavedBusyMode())
    val busyMode: StateFlow<BusyCallHandlingMode> = _busyMode.asStateFlow()

    fun setBusyMode(mode: BusyCallHandlingMode) {
        _busyMode.value = mode
        prefs.edit().putString(KEY_BUSY_MODE, mode.name).apply()
    }

    fun describeLatestCaller(): String {
        val call = _activeIncomingCall.value
            ?: return "No active incoming call. Busy mode: ${_busyMode.value.name.replace('_', ' ').lowercase()}."
        val label = call.contactName.ifBlank { call.phoneNumber.ifBlank { "Unknown caller" } }
        return "Latest caller: $label (${call.phoneNumber.ifBlank { "Private" }})"
    }

    fun answerRingingCall(enableSpeakerphone: Boolean): Result<String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return Result.failure(UnsupportedOperationException("Programmatic call answer requires Android 8.0+."))
        }
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.ANSWER_PHONE_CALLS) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) {
            return Result.failure(SecurityException("ANSWER_PHONE_CALLS permission not granted."))
        }
        return runCatching {
            val telecom = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
                ?: error("TelecomManager unavailable")
            @Suppress("DEPRECATION")
            telecom.acceptRingingCall()
            if (enableSpeakerphone) {
                val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                @Suppress("DEPRECATION")
                audio?.isSpeakerphoneOn = true
            }
            "Call answered${if (enableSpeakerphone) " on speakerphone" else ""}."
        }
    }

    fun silenceRinger(): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val telecom = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
                val permOk = ContextCompat.checkSelfPermission(context, Manifest.permission.MODIFY_PHONE_STATE) ==
                    PackageManager.PERMISSION_GRANTED
                if (telecom != null && permOk) {
                    telecom.silenceRinger()
                    return true
                }
            }
            val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
            audio.ringerMode = AudioManager.RINGER_MODE_SILENT
            true
        }.getOrDefault(false)
    }

    suspend fun handleBusyCall(
        customMessage: String,
        bypassGateForDirectVoiceCommand: Boolean,
        onSpeakOnSpeaker: (suspend (String) -> Unit)?
    ): Result<String> {
        val call = _activeIncomingCall.value
            ?: return Result.failure(IllegalStateException("No incoming call to handle."))
        val callerLabel = call.contactName.ifBlank { call.phoneNumber }
        val messageText = customMessage.ifBlank {
            "I'm currently busy and unable to take your call. I will get back to you shortly."
        }

        if (!bypassGateForDirectVoiceCommand) {
            val approved = decisionEngine.requestTierCApproval(
                actionTitle = "Handle Busy Call from $callerLabel",
                details = "Mode: ${_busyMode.value.name}\nMessage: $messageText",
                category = "telecom"
            )
            if (!approved) {
                return Result.failure(SecurityException("Busy call handling cancelled by user."))
            }
        }

        return when (_busyMode.value) {
            BusyCallHandlingMode.RING_NORMALLY -> Result.success("Call left ringing normally for $callerLabel.")
            BusyCallHandlingMode.SILENCE_AND_NOTIFY -> {
                silenceRinger()
                Result.success("Silenced ringer for $callerLabel.")
            }
            BusyCallHandlingMode.AUTO_SMS_BUSY -> {
                silenceRinger()
                sendBusySms(call.phoneNumber, messageText)
            }
            BusyCallHandlingMode.AI_SPEAKER_GREETING -> {
                val answered = answerRingingCall(enableSpeakerphone = true)
                if (answered.isSuccess) {
                    onSpeakOnSpeaker?.invoke(messageText)
                    Result.success("Answered $callerLabel on speaker and delivered greeting.")
                } else {
                    answered
                }
            }
        }
    }

    private fun sendBusySms(phoneNumber: String, message: String): Result<String> {
        if (phoneNumber.isBlank()) {
            return Result.failure(IllegalArgumentException("Caller number is private/unavailable for SMS."))
        }
        val smsGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) ==
            PackageManager.PERMISSION_GRANTED
        if (!smsGranted) {
            return Result.failure(SecurityException("SEND_SMS permission not granted."))
        }
        return runCatching {
            val smsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(SmsManager::class.java)
            } else {
                @Suppress("DEPRECATION")
                SmsManager.getDefault()
            } ?: error("SmsManager unavailable")
            smsManager.sendTextMessage(phoneNumber, null, message, null, null)
            "Busy SMS sent to $phoneNumber."
        }
    }

    private fun loadSavedBusyMode(): BusyCallHandlingMode {
        val raw = prefs.getString(KEY_BUSY_MODE, null) ?: return BusyCallHandlingMode.SILENCE_AND_NOTIFY
        return BusyCallHandlingMode.entries.firstOrNull { it.name == raw } ?: BusyCallHandlingMode.SILENCE_AND_NOTIFY
    }

    companion object {
        private const val KEY_BUSY_MODE = "busy_call_handling_mode"
        private val _activeIncomingCall = MutableStateFlow<IncomingCallInfo?>(null)
        val activeIncomingCall: StateFlow<IncomingCallInfo?> = _activeIncomingCall.asStateFlow()

        fun notifyIncomingCall(info: IncomingCallInfo) {
            _activeIncomingCall.value = info
        }

        fun resolveContactName(context: Context, phoneNumber: String): String {
            if (phoneNumber.isBlank()) return "Unknown Caller"
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
                PackageManager.PERMISSION_GRANTED
            if (!granted) return phoneNumber
            return runCatching {
                val uri = Uri.withAppendedPath(
                    ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                    Uri.encode(phoneNumber)
                )
                context.contentResolver.query(
                    uri,
                    arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        cursor.getString(0)?.takeIf { it.isNotBlank() } ?: phoneNumber
                    } else {
                        phoneNumber
                    }
                } ?: phoneNumber
            }.getOrDefault(phoneNumber)
        }
    }
}