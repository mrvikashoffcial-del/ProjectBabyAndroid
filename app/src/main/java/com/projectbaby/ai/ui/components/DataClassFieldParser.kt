package com.projectbaby.ai.ui.components

/**
 * Safe metadata reader for Kotlin data classes & enums across Batches 1–4.
 */
object DataClassFieldParser {
    fun extractString(model: Any?, vararg candidateKeys: String): String? {
        if (model == null) return null
        val text = model.toString()
        for (key in candidateKeys) {
            val regex = Regex(
                """(?:^|[(,]\s*)${Regex.escape(key)}=(.+?)(?=,\s*[a-zA-Z_][a-zA-Z0-9_]*=|\)\s*$)"""
            )
            val match = regex.find(text)?.groupValues?.getOrNull(1)?.trim()
            if (!match.isNullOrBlank() && !match.equals("null", ignoreCase = true)) {
                return match.removeSurrounding("\"")
            }
        }
        return null
    }

    fun extractInt(model: Any?, vararg candidateKeys: String): Int? =
        extractString(model, *candidateKeys)?.toIntOrNull()

    fun extractLong(model: Any?, vararg candidateKeys: String): Long? =
        extractString(model, *candidateKeys)?.toLongOrNull()

    fun extractFloat(model: Any?, vararg candidateKeys: String): Float? =
        extractString(model, *candidateKeys)?.toFloatOrNull()

    fun extractBoolean(model: Any?, vararg candidateKeys: String): Boolean? =
        extractString(model, *candidateKeys)?.lowercase()?.toBooleanStrictOrNull()

    fun formatEnumLabel(rawName: String): String =
        rawName.replace('_', ' ')
            .lowercase()
            .split(' ')
            .filter { it.isNotBlank() }
            .joinToString(" ") { word ->
                word.replaceFirstChar { it.uppercase() }
            }
}