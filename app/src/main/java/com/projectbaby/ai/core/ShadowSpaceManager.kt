package com.projectbaby.ai.core

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.MessageDigest

enum class SpaceProfile {
    PRIMARY,
    SHADOW
}

object ShadowSpaceManager {
    private const val PREFS = "baby_shadow_space_prefs"
    private const val KEY_PRIMARY_HASH = "primary_pin_hash"
    private const val KEY_SHADOW_HASH = "shadow_pin_hash"

    private val _activeProfile = MutableStateFlow(SpaceProfile.PRIMARY)
    val activeProfile: StateFlow<SpaceProfile> = _activeProfile.asStateFlow()

    fun isConfigured(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return !prefs.getString(KEY_PRIMARY_HASH, null).isNullOrBlank()
    }

    fun configurePins(context: Context, primaryPin: String, shadowPin: String): Boolean {
        val p1 = primaryPin.trim()
        val p2 = shadowPin.trim()
        if (p1.length < 4 || p2.length < 4 || p1 == p2) return false
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PRIMARY_HASH, sha256(p1))
            .putString(KEY_SHADOW_HASH, sha256(p2))
            .apply()
        return true
    }

    fun unlockWithPin(context: Context, enteredPin: String): SpaceProfile? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val hash = sha256(enteredPin.trim())
        return when (hash) {
            prefs.getString(KEY_PRIMARY_HASH, null) -> {
                _activeProfile.value = SpaceProfile.PRIMARY
                SpaceProfile.PRIMARY
            }
            prefs.getString(KEY_SHADOW_HASH, null) -> {
                _activeProfile.value = SpaceProfile.SHADOW
                SpaceProfile.SHADOW
            }
            else -> null
        }
    }

    fun lockToPrimary() {
        _activeProfile.value = SpaceProfile.PRIMARY
    }

    private fun sha256(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
