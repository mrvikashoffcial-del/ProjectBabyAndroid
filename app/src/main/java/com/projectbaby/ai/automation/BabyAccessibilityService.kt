package com.projectbaby.ai.automation

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

class BabyAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        _isConnected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString()
        if (!pkg.isNullOrBlank()) {
            _activePackage.value = pkg
            val lower = pkg.lowercase()
            if (lower.contains("bank") || lower.contains("upi") || lower.contains("pay") || lower.contains("wallet")) {
                _humanHandoffAlerts.tryEmit("Sensitive app detected ($pkg) — Human handoff active.")
            }
        }
    }

    override fun onInterrupt() {
        _isConnected.value = false
    }

    override fun onDestroy() {
        _isConnected.value = false
        super.onDestroy()
    }

    companion object {
        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val _activePackage = MutableStateFlow("com.projectbaby.ai")
        val activePackage: StateFlow<String> = _activePackage.asStateFlow()

        private val _humanHandoffAlerts = MutableSharedFlow<String>(extraBufferCapacity = 16)
        val humanHandoffAlerts: SharedFlow<String> = _humanHandoffAlerts.asSharedFlow()

        fun emitHandoffAlert(message: String) {
            _humanHandoffAlerts.tryEmit(message)
        }
    }
}
