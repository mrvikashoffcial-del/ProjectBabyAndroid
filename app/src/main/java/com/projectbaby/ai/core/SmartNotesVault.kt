package com.projectbaby.ai.core

import android.content.Context
import org.json.JSONArray
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object SmartNotesVault {
    private const val PREFS = "baby_smart_notes_vault"

    private fun notesKey(): String = "notes_${ShadowSpaceManager.activeProfile.value.name}"
    private fun remindersKey(): String = "reminders_${ShadowSpaceManager.activeProfile.value.name}"

    fun addNote(context: Context, rawText: String): String {
        val text = rawText.trim()
        if (text.isBlank()) return "सर, सेव करने के लिए नोट का टेक्स्ट खाली है।"
        val stamp = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date())
        appendItem(context, notesKey(), "[$stamp] $text")
        val space = ShadowSpaceManager.activeProfile.value.name
        return "सर, आपका नोट ($space स्पेस में) सेव कर दिया गया है: \"$text\""
    }

    fun listNotes(context: Context): String {
        val items = readItems(context, notesKey())
        val space = ShadowSpaceManager.activeProfile.value.name
        if (items.isEmpty()) return "सर, $space स्पेस में अभी कोई नोट सेव नहीं है।"
        val latest = items.takeLast(5).reversed()
        val formatted = latest.mapIndexed { idx, s -> "${idx + 1}. $s" }.joinToString("\n")
        return "सर, $space स्पेस के हालिया नोट्स:\n$formatted"
    }

    fun addReminder(context: Context, rawText: String): String {
        val text = rawText.trim()
        if (text.isBlank()) return "सर, रिमाइंडर के लिए विवरण बताएं।"
        val stamp = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date())
        appendItem(context, remindersKey(), "[$stamp] $text")
        val space = ShadowSpaceManager.activeProfile.value.name
        return "सर, रिमाइंडर ($space स्पेस में) सेट कर दिया गया है: \"$text\""
    }

    fun listReminders(context: Context): String {
        val items = readItems(context, remindersKey())
        val space = ShadowSpaceManager.activeProfile.value.name
        if (items.isEmpty()) return "सर, $space स्पेस में अभी कोई रिमाइंडर सेट नहीं है।"
        val latest = items.takeLast(5).reversed()
        val formatted = latest.mapIndexed { idx, s -> "${idx + 1}. $s" }.joinToString("\n")
        return "सर, $space स्पेस के हालिया रिमाइंडर:\n$formatted"
    }

    private fun readItems(context: Context, key: String): MutableList<String> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(key, "[]") ?: "[]"
        val list = mutableListOf<String>()
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val item = arr.optString(i)
                if (item.isNotBlank()) list.add(item)
            }
        }
        return list
    }

    private fun appendItem(context: Context, key: String, value: String) {
        val items = readItems(context, key)
        items.add(value)
        val trimmed = if (items.size > 50) items.takeLast(50) else items
        val arr = JSONArray()
        trimmed.forEach { arr.put(it) }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(key, arr.toString())
            .apply()
    }
}
