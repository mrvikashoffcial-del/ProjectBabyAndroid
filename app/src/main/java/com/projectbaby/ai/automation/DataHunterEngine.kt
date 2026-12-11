package com.projectbaby.ai.automation

import com.projectbaby.ai.core.ConnectivitySwitch
import com.projectbaby.ai.core.SelfHealWatchdog
import com.projectbaby.ai.core.WatchdogSeverity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.CopyOnWriteArrayList

data class DataHunterResult(
    val query: String,
    val mode: String,
    val summary: String,
    val items: List<String> = emptyList(),
    val fromOfflineQueue: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis()
)

data class QueuedHunterTask(
    val id: Long,
    val mode: String,
    val query: String,
    val queuedAtMs: Long = System.currentTimeMillis()
)

data class GitHubRepoListing(
    val fullName: String,
    val name: String,
    val owner: String,
    val description: String,
    val htmlUrl: String,
    val cloneUrl: String,
    val defaultBranch: String = "main",
    val stars: Int = 0,
    val language: String = "Unknown",
    val sizeKb: Int = 0
)

class DataHunterEngine(
    private val connectivitySwitch: ConnectivitySwitch,
    private val watchdog: SelfHealWatchdog
) {
    private val offlineQueue = CopyOnWriteArrayList<QueuedHunterTask>()

    fun getQueuedTasks(): List<QueuedHunterTask> = offlineQueue.toList()

    suspend fun searchWebPublic(query: String): DataHunterResult = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (!connectivitySwitch.isOnlineNow) {
            enqueueOffline("web_search", clean)
            return@withContext DataHunterResult(
                query = clean,
                mode = "web_search",
                summary = "Device is offline. Queued web search \"$clean\" for next online sync.",
                fromOfflineQueue = true
            )
        }
        runCatching {
            val encoded = URLEncoder.encode(clean, "UTF-8")
            val raw = fetchText("https://api.duckduckgo.com/?q=$encoded&format=json&no_html=1&skip_disambig=1")
            val json = JSONObject(raw.ifBlank { "{}" })
            val abstractText = json.optString("AbstractText", "").trim()
            val heading = json.optString("Heading", clean).trim()
            val related = json.optJSONArray("RelatedTopics")
            val snippets = ArrayList<String>()
            if (abstractText.isNotEmpty()) snippets.add(abstractText)
            if (related != null) {
                for (i in 0 until minOf(related.length(), 6)) {
                    val obj = related.optJSONObject(i) ?: continue
                    val t = obj.optString("Text", "").trim()
                    if (t.isNotEmpty()) snippets.add(t)
                }
            }
            val summary = if (snippets.isNotEmpty()) {
                "$heading:\n" + snippets.joinToString("\n• ", prefix = "• ")
            } else {
                "Public instant search completed for \"$clean\" with no direct abstract; try a more specific topic or domain."
            }
            DataHunterResult(query = clean, mode = "web_search", summary = summary, items = snippets)
        }.getOrElse { err ->
            recordError("searchWebPublic", err.localizedMessage ?: "Search failed")
            DataHunterResult(
                query = clean,
                mode = "web_search",
                summary = "Search error: ${err.localizedMessage ?: "Network timeout"}"
            )
        }
    }

    suspend fun extractPublicLeadsFromUrl(targetUrl: String): DataHunterResult = withContext(Dispatchers.IO) {
        val normalized = normalizeHttpUrl(targetUrl)
        if (!connectivitySwitch.isOnlineNow) {
            enqueueOffline("lead_extract", normalized)
            return@withContext DataHunterResult(
                query = normalized,
                mode = "lead_extract",
                summary = "Offline — queued URL lead extraction for $normalized.",
                fromOfflineQueue = true
            )
        }
        runCatching {
            val html = fetchText(normalized).take(120_000)
            val emails = Regex("""[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\.[a-zA-Z]{2,}""")
                .findAll(html).map { it.value.lowercase() }.distinct().take(15).toList()
            val socials = Regex("""https?://(?:www\.)?(?:linkedin\.com|twitter\.com|x\.com|github\.com|instagram\.com|youtube\.com)/[a-zA-Z0-9_./-]+""")
                .findAll(html).map { it.value }.distinct().take(10).toList()
            val phones = Regex("""\+?[0-9][0-9\-\s()]{8,16}[0-9]""")
                .findAll(html).map { it.value.trim() }.distinct().take(8).toList()

            val allItems = buildList {
                emails.forEach { add("Email: $it") }
                socials.forEach { add("Social: $it") }
                phones.forEach { add("Phone: $it") }
            }
            val summary = if (allItems.isEmpty()) {
                "Scanned $normalized — no public contact leads found in static HTML."
            } else {
                "Extracted ${allItems.size} public lead(s) from $normalized:\n" +
                    allItems.joinToString("\n• ", prefix = "• ")
            }
            DataHunterResult(query = normalized, mode = "lead_extract", summary = summary, items = allItems)
        }.getOrElse { err ->
            recordError("extractPublicLeads", err.localizedMessage ?: "Extraction failed")
            DataHunterResult(
                query = normalized,
                mode = "lead_extract",
                summary = "Lead extraction failed: ${err.localizedMessage ?: "Unreachable URL"}"
            )
        }
    }

    suspend fun inspectDomainOsint(domain: String): DataHunterResult = withContext(Dispatchers.IO) {
        val host = domain.trim()
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore("/")
            .lowercase()

        if (!connectivitySwitch.isOnlineNow) {
            enqueueOffline("domain_osint", host)
            return@withContext DataHunterResult(
                query = host,
                mode = "domain_osint",
                summary = "Offline — queued OSINT inspection for $host.",
                fromOfflineQueue = true
            )
        }
        runCatching {
            val ips = InetAddress.getAllByName(host).mapNotNull { it.hostAddress }.distinct()
            val headers = ArrayList<String>()
            var statusCode = -1
            runCatching {
                val conn = (URL("https://$host").openConnection() as HttpURLConnection).apply {
                    requestMethod = "HEAD"
                    connectTimeout = 10_000
                    readTimeout = 10_000
                    instanceFollowRedirects = true
                }
                statusCode = conn.responseCode
                listOf("Server", "Strict-Transport-Security", "Content-Security-Policy", "X-Frame-Options")
                    .forEach { h ->
                        val v = conn.getHeaderField(h)
                        if (!v.isNullOrBlank()) headers.add("$h: $v")
                    }
                conn.disconnect()
            }
            val items = buildList {
                add("Host: $host")
                add("DNS A/AAAA: ${ips.joinToString(", ").ifBlank { "None" }}")
                add("HTTPS Status: ${if (statusCode > 0) statusCode else "Unreachable"}")
                addAll(headers)
            }
            DataHunterResult(
                query = host,
                mode = "domain_osint",
                summary = items.joinToString("\n• ", prefix = "OSINT Report:\n• "),
                items = items
            )
        }.getOrElse { err ->
            recordError("inspectDomainOsint", err.localizedMessage ?: "OSINT failed")
            DataHunterResult(
                query = host,
                mode = "domain_osint",
                summary = "OSINT failed for $host: ${err.localizedMessage ?: "DNS lookup failed"}"
            )
        }
    }

    private fun enqueueOffline(mode: String, query: String) {
        if (offlineQueue.none { it.mode == mode && it.query == query }) {
            offlineQueue.add(QueuedHunterTask(id = System.currentTimeMillis(), mode = mode, query = query))
        }
    }

    private fun normalizeHttpUrl(raw: String): String {
        val trimmed = raw.trim()
        return if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
            trimmed
        } else {
            "https://$trimmed"
        }
    }

    private fun fetchText(urlStr: String): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 12_000
            readTimeout = 12_000
            setRequestProperty("User-Agent", "ProjectBabyAndroid/1.0")
        }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        conn.disconnect()
        if (code !in 200..299) error("HTTP $code")
        return text
    }

    private fun recordError(source: String, msg: String) {
        val sev = WatchdogSeverity.entries.firstOrNull { it.name.contains("WARN", true) }
            ?: WatchdogSeverity.entries.first()
        watchdog.recordEvent("DataHunter:$source", msg, sev)
    }
}