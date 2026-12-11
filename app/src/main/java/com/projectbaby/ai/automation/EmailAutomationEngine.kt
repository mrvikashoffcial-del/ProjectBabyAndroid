package com.projectbaby.ai.automation

import android.content.Context
import android.util.Base64
import com.projectbaby.ai.brain.DecisionEngine
import com.projectbaby.ai.security.ZeroTrustVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class EmailSummaryItem(
    val id: String,
    val from: String,
    val subject: String,
    val snippet: String,
    val date: String
)

class EmailAutomationEngine(
    private val context: Context,
    private val vault: ZeroTrustVault,
    private val decisionEngine: DecisionEngine
) {
    suspend fun fetchRecentInboxSummary(maxResults: Int = 10): Result<List<EmailSummaryItem>> =
        withContext(Dispatchers.IO) {
            val token = vault.getSecret(KEY_GMAIL_ACCESS_TOKEN).trim()
            if (token.isEmpty()) {
                return@withContext Result.failure(
                    IllegalStateException("Configure Gmail OAuth access token in ZeroTrustVault ($KEY_GMAIL_ACCESS_TOKEN).")
                )
            }
            runCatching {
                val capped = maxResults.coerceIn(1, 25)
                val listJson = httpGetJson(
                    urlStr = "https://gmail.googleapis.com/gmail/v1/users/me/messages?maxResults=$capped&q=in:inbox",
                    bearerToken = token
                )
                val messages = listJson.optJSONArray("messages") ?: return@runCatching emptyList()
                val items = ArrayList<EmailSummaryItem>(messages.length())
                for (i in 0 until messages.length()) {
                    val id = messages.optJSONObject(i)?.optString("id").orEmpty()
                    if (id.isBlank()) continue
                    val detail = httpGetJson(
                        urlStr = "https://gmail.googleapis.com/gmail/v1/users/me/messages/$id?format=metadata&metadataHeaders=From&metadataHeaders=Subject&metadataHeaders=Date",
                        bearerToken = token
                    )
                    val headers = detail.optJSONObject("payload")?.optJSONArray("headers")
                    var from = "Unknown Sender"
                    var subject = "(No Subject)"
                    var date = ""
                    if (headers != null) {
                        for (h in 0 until headers.length()) {
                            val obj = headers.optJSONObject(h) ?: continue
                            when (obj.optString("name").lowercase()) {
                                "from" -> from = obj.optString("value", from)
                                "subject" -> subject = obj.optString("value", subject)
                                "date" -> date = obj.optString("value", date)
                            }
                        }
                    }
                    items.add(
                        EmailSummaryItem(
                            id = id,
                            from = from,
                            subject = subject,
                            snippet = detail.optString("snippet", ""),
                            date = date
                        )
                    )
                }
                items
            }
        }

    suspend fun sendEmailWithGate(
        toEmail: String,
        subject: String,
        body: String
    ): Result<String> {
        val cleanTo = toEmail.trim()
        if (!cleanTo.contains("@") || !cleanTo.contains(".")) {
            return Result.failure(IllegalArgumentException("Invalid recipient email address."))
        }
        val approved = decisionEngine.requestTierCApproval(
            actionTitle = "Send Email to $cleanTo",
            details = "Subject: $subject\n\n${body.take(260)}",
            category = "email"
        )
        if (!approved) {
            return Result.failure(SecurityException("Email send denied by user security gate."))
        }

        return withContext(Dispatchers.IO) {
            val token = vault.getSecret(KEY_GMAIL_ACCESS_TOKEN).trim()
            if (token.isEmpty()) {
                return@withContext Result.failure(
                    IllegalStateException("Missing Gmail OAuth token in Vault ($KEY_GMAIL_ACCESS_TOKEN).")
                )
            }
            runCatching {
                val rfc2822 = buildString {
                    append("To: ").append(cleanTo).append("\r\n")
                    append("Subject: ").append(subject).append("\r\n")
                    append("Content-Type: text/plain; charset=\"UTF-8\"\r\n\r\n")
                    append(body)
                }
                val encodedRaw = Base64.encodeToString(
                    rfc2822.toByteArray(Charsets.UTF_8),
                    Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
                )
                val payload = JSONObject().put("raw", encodedRaw).toString()
                val conn = (URL("https://gmail.googleapis.com/gmail/v1/users/me/messages/send")
                    .openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 15_000
                    readTimeout = 15_000
                    doOutput = true
                    setRequestProperty("Authorization", "Bearer $token")
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                }
                conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                val responseText = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader()?.use { it.readText() }.orEmpty()
                conn.disconnect()
                if (code !in 200..299) {
                    error("Gmail API error ($code): ${responseText.take(160)}")
                }
                "Email sent successfully to $cleanTo."
            }
        }
    }

    private fun httpGetJson(urlStr: String, bearerToken: String): JSONObject {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 15_000
            setRequestProperty("Authorization", "Bearer $bearerToken")
            setRequestProperty("Accept", "application/json")
        }
        val code = conn.responseCode
        val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
            ?.bufferedReader()?.use { it.readText() }.orEmpty()
        conn.disconnect()
        if (code !in 200..299) {
            error("HTTP $code: ${text.take(180)}")
        }
        return JSONObject(text.ifBlank { "{}" })
    }

    companion object {
        const val KEY_GMAIL_ACCESS_TOKEN = "gmail_access_token"
    }
}