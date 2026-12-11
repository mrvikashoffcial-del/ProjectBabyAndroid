package com.projectbaby.ai.automation

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.util.Base64
import androidx.core.content.FileProvider
import com.projectbaby.ai.BabyApplication
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.abs

data class MiniSheetState(
    val title: String = "JARVIS Mini-Sheet",
    val headers: List<String> = listOf("Column A", "Column B", "Value"),
    val rows: List<List<String>> = listOf(listOf("Sample Item", "Active", "0.00"))
) {
    fun computeNumericColumnTotals(): Map<Int, Double> {
        val totals = LinkedHashMap<Int, Double>()
        for (row in rows) {
            row.forEachIndexed { colIdx, raw ->
                val cleaned = raw.replace(",", "").replace("$", "").trim()
                val numeric = cleaned.toDoubleOrNull()
                if (numeric != null) {
                    totals[colIdx] = (totals[colIdx] ?: 0.0) + numeric
                }
            }
        }
        return totals
    }
}

class VisionSheetsEngine(
    private val context: Context
) {
    private val _isVisionActive = MutableStateFlow(false)
    val isVisionActive: StateFlow<Boolean> = _isVisionActive.asStateFlow()

    private val _lastOcrText = MutableStateFlow("")
    val lastOcrText: StateFlow<String> = _lastOcrText.asStateFlow()

    private val _motionDetected = MutableStateFlow(false)
    val motionDetected: StateFlow<Boolean> = _motionDetected.asStateFlow()

    private val _sheet = MutableStateFlow(MiniSheetState())
    val sheet: StateFlow<MiniSheetState> = _sheet.asStateFlow()

    private var previousLumaFrame: IntArray? = null

    fun setVisionActive(active: Boolean) {
        _isVisionActive.value = active
        if (!active) {
            previousLumaFrame = null
            _motionDetected.value = false
        }
    }

    suspend fun runOfflineOcr(bitmap: Bitmap): String = withContext(Dispatchers.Default) {
        val extracted = runCatching {
            // Dynamically invoke ML Kit TextRecognition if present on classpath
            val inputImageCls = Class.forName("com.google.mlkit.vision.common.InputImage")
            val fromBitmap = inputImageCls.getMethod("fromBitmap", Bitmap::class.java, Int::class.javaPrimitiveType)
            val inputImage = fromBitmap.invoke(null, bitmap, 0)

            val optionsCls = Class.forName("com.google.mlkit.vision.text.latin.TextRecognizerOptions")
            val defaultOpts = optionsCls.getField("DEFAULT_OPTIONS").get(null)
            val textRecCls = Class.forName("com.google.mlkit.vision.text.TextRecognition")
            val getClient = textRecCls.getMethod("getClient", Class.forName("com.google.mlkit.vision.text.TextRecognizerOptionsInterface"))
            val client = getClient.invoke(null, defaultOpts)

            val processMethod = client.javaClass.getMethod("process", inputImageCls)
            val task = processMethod.invoke(client, inputImage)
            val tasksCls = Class.forName("com.google.android.gms.tasks.Tasks")
            val awaitMethod = tasksCls.getMethod("await", Class.forName("com.google.android.gms.tasks.Task"))
            val visionText = awaitMethod.invoke(null, task)
            val getTextMethod = visionText.javaClass.getMethod("getText")
            (getTextMethod.invoke(visionText) as? String).orEmpty()
        }.getOrDefault("")

        _lastOcrText.value = extracted
        extracted
    }

    fun encodeFrameToBase64Jpeg(bitmap: Bitmap, quality: Int = 75): String {
        val stream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(10, 100), stream)
        return Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)
    }

    fun evaluateMotionDiff64x48(bitmap: Bitmap, sensitivityThreshold: Float = 0.08f): Boolean {
        val scaled = Bitmap.createScaledBitmap(bitmap, 64, 48, false)
        val pixelCount = 64 * 48
        val pixels = IntArray(pixelCount)
        scaled.getPixels(pixels, 0, 64, 0, 0, 64, 48)
        if (scaled != bitmap) scaled.recycle()

        val luma = IntArray(pixelCount) { idx ->
            val p = pixels[idx]
            ((Color.red(p) * 30 + Color.green(p) * 59 + Color.blue(p) * 11) / 100)
        }
        val prev = previousLumaFrame
        previousLumaFrame = luma
        if (prev == null || prev.size != pixelCount) {
            _motionDetected.value = false
            return false
        }

        var diffSum = 0L
        for (i in 0 until pixelCount) {
            diffSum += abs(luma[i] - prev[i])
        }
        val normalizedDiff = diffSum.toFloat() / (pixelCount * 255f)
        val detected = normalizedDiff >= sensitivityThreshold.coerceIn(0.01f, 0.9f)
        _motionDetected.value = detected
        return detected
    }

    fun updateCell(rowIdx: Int, colIdx: Int, newValue: String) {
        if (rowIdx < 0 || colIdx < 0) return
        val current = _sheet.value
        val mutableRows = current.rows.map { it.toMutableList() }.toMutableList()
        while (mutableRows.size <= rowIdx) {
            mutableRows.add(MutableList(current.headers.size) { "" })
        }
        val row = mutableRows[rowIdx]
        val mutableHeaders = current.headers.toMutableList()
        while (mutableHeaders.size <= colIdx) {
            mutableHeaders.add("Column ${mutableHeaders.size + 1}")
        }
        for (r in mutableRows) {
            while (r.size < mutableHeaders.size) r.add("")
        }
        row[colIdx] = newValue
        _sheet.value = current.copy(headers = mutableHeaders, rows = mutableRows.map { it.toList() })
    }

    fun addRow(values: List<String>? = null) {
        val current = _sheet.value
        val colCount = current.headers.size.coerceAtLeast(1)
        val newRow = if (values != null) {
            List(colCount) { idx -> values.getOrElse(idx) { "" } }
        } else {
            List(colCount) { "" }
        }
        _sheet.value = current.copy(rows = current.rows + listOf(newRow))
    }

    fun importOcrLinesIntoSheet(ocrText: String) {
        val lines = ocrText.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) return
        val parsedRows = lines.map { line ->
            when {
                line.contains("\t") -> line.split("\t").map { it.trim() }
                line.contains(",") -> line.split(",").map { it.trim() }
                line.contains("|") -> line.split("|").map { it.trim() }
                else -> listOf(line)
            }
        }
        val maxCols = parsedRows.maxOfOrNull { it.size }?.coerceAtLeast(1) ?: 1
        val headers = if (parsedRows.size > 1) {
            List(maxCols) { idx -> parsedRows.first().getOrElse(idx) { "Col ${idx + 1}" } }
        } else {
            List(maxCols) { idx -> "Col ${idx + 1}" }
        }
        val dataRows = (if (parsedRows.size > 1) parsedRows.drop(1) else parsedRows).map { row ->
            List(maxCols) { idx -> row.getOrElse(idx) { "" } }
        }
        _sheet.value = MiniSheetState(
            title = "OCR Imported Sheet",
            headers = headers,
            rows = dataRows
        )
    }

    fun importTableData(title: String, headers: List<String>, rows: List<List<String>>) {
        val safeHeaders = headers.ifEmpty { listOf("Column 1") }
        val normalizedRows = rows.map { row ->
            List(safeHeaders.size) { idx -> row.getOrElse(idx) { "" } }
        }
        _sheet.value = MiniSheetState(
            title = title.ifBlank { "JARVIS Mini-Sheet" },
            headers = safeHeaders,
            rows = normalizedRows
        )
    }

    fun exportCsvAndCreateShareIntent(): Result<Intent> = runCatching {
        val exportsDir = runCatching { BabyApplication.instance.exportsDir }
            .getOrElse { File(context.cacheDir, "exports").apply { mkdirs() } }
        if (!exportsDir.exists()) exportsDir.mkdirs()

        val state = _sheet.value
        val safeName = state.title.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "sheet" }
        val csvFile = File(exportsDir, "${safeName}_${System.currentTimeMillis()}.csv")

        val csvText = buildString {
            appendLine(state.headers.joinToString(",") { escapeCsv(it) })
            state.rows.forEach { row ->
                appendLine(row.joinToString(",") { escapeCsv(it) })
            }
        }
        csvFile.writeText(csvText, Charsets.UTF_8)

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", csvFile)
        Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "${state.title}.csv")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun escapeCsv(raw: String): String {
        val needsQuotes = raw.contains(",") || raw.contains("\"") || raw.contains("\n")
        val escaped = raw.replace("\"", "\"\"")
        return if (needsQuotes) "\"$escaped\"" else escaped
    }
}