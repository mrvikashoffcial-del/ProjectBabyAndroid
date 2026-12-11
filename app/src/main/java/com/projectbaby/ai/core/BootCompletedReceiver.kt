package com.projectbaby.ai.core

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.projectbaby.ai.voice.WakeWordForegroundService

/**
 * Safely resumes WakeWordForegroundService after device reboot only if Sir opted in
 * and RECORD_AUDIO permission is already granted.
 */
class BootCompletedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }

        val prefs = context.getSharedPreferences("baby_voice_settings", Context.MODE_PRIVATE)
        val autoStartWakeWord = prefs.getBoolean("wake_word_autostart_boot", false)
        val hasMic = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (autoStartWakeWord && hasMic) {
            runCatching {
                WakeWordForegroundService.start(context)
            }
        }
    }
}