package com.projectbaby.ai.core

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class BabyAvatarPersona(val title: String, val subtitle: String) {
    AETHER_CORE("Aether Core", "Liquid 3D Energy Sphere · Reactive Voice Rings"),
    ANIME_GUARDIAN("Anime Guardian", "Expressive Companion Persona · Warm Lip-Sync"),
    CYBER_ORB("Cyber Orb", "Minimalist Glass Hologram · Precision HUD"),
    MINIMAL_DOT("Minimal Dot", "Ultra-Light Calm Pulse · Zero Distraction")
}

object AvatarPersonaStore {
    private const val PREFS = "baby_avatar_persona_prefs"
    private const val KEY_PERSONA = "selected_persona"

    private val _activePersona = MutableStateFlow(BabyAvatarPersona.AETHER_CORE)
    val activePersona: StateFlow<BabyAvatarPersona> = _activePersona.asStateFlow()

    fun load(context: Context) {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_PERSONA, null) ?: return
        runCatching {
            _activePersona.value = BabyAvatarPersona.valueOf(raw)
        }
    }

    fun select(context: Context, persona: BabyAvatarPersona) {
        _activePersona.value = persona
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PERSONA, persona.name)
            .apply()
    }
}
