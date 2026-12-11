package com.projectbaby.ai.automation

import android.content.Context
import com.projectbaby.ai.brain.DecisionEngine
import com.projectbaby.ai.security.ZeroTrustVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class YouTubeChannelSnapshot(
    val channelId: String,
    val title: String,
    val subscriberCount: Long,
    val viewCount: Long,
    val videoCount: Long
)

class SocialMediaEngine(
    private val context: Context,
    private val vault: ZeroTrustVault,
    private val decisionEngine: DecisionEngine
) {
    suspend fun fetchYouTubeChannelStats(): Result<YouTubeChannelSnapshot> = withContext(Dispatchers.IO) {
        val token = vault.getSecret(KEY_YOUTUBE_OAUTH_TOKEN).trim()
        if (token.isEmpty()) {
            return@withContext Result.failure(
                IllegalStateException("Configure YouTube OAuth token in Vault ($KEY_YOUTUBE_OAUTH_TOKEN).")
            )
        }
        runCatching {
            val json = httpRequestJson(
                urlStr = "https://www.googleapis.com/youtube/v3/channels?part=snippet,statistics&mine=true",
                method = "GET",
                bearerToken = token,
                bodyJson = null
            )
            val item = json.optJSONArray("items")?.optJSONObject(0)
                ?: error("No YouTube channel returned for this token.")
            val snippet = item.optJSONObject("snippet")
            val stats = item.optJSONObject("statistics")
            YouTubeChannelSnapshot(
                channelId = item.optString("id", ""),
                title = snippet?.optString("title", "YouTube Channel") ?: "YouTube Channel",
                subscriberCount = stats?.optString("subscriberCount", "0")?.toLongOrNull() ?: 0L,
                viewCount = stats?.optString("viewCount", "0")?.toLongOrNull() ?: 0L,
                videoCount = stats?.optString("videoCount", "0")?.toLongOrNull() ?: 0L
            )
        }
    }

    suspend fun updateYouTubeVideoMetadata(
        videoId: String,
        newTitle: String,
        newDescription: String,
        tags: List<String>
    ): Result<String> {
        val cleanId = videoId.trim()
        if (cleanId.isEmpty()) {
            return Result.failure(IllegalArgumentException("Video ID is required."))
        }
        val approved = decisionEngine.requestTierCApproval(
            actionTitle = "Update YouTube Video $cleanId",
            details = "Title: $newTitle\nTags: ${tags.joinToString(", ")}",
            category = "social_youtube"
        )
        if (!approved) {
            return Result.failure(SecurityException("YouTube update cancelled by user."))
        }

        return withContext(Dispatchers.IO) {
            val token = vault.getSecret(KEY_YOUTUBE_OAUTH_TOKEN).trim()
            if (token.isEmpty()) {
                return@withContext Result.failure(
                    IllegalStateException("Missing YouTube OAuth token ($KEY_YOUTUBE_OAUTH_TOKEN).")
                )
            }
            runCatching {
                val snippet = JSONObject().apply {
                    put("title", newTitle)
                    put("description", newDescription)
                    put("categoryId", "22")
                    put("tags", JSONArray(tags))
                }
                val payload = JSONObject().apply {
                    put("id", cleanId)
                    put("snippet", snippet)
                }
                httpRequestJson(
                    urlStr = "https://www.googleapis.com/youtube/v3/videos?part=snippet",
                    method = "PUT",
                    bearerToken = token,
                    bodyJson = payload.toString()
                )
                "Updated YouTube video metadata for $cleanId."
            }
        }
    }

    suspend fun publishInstagramPost(
        imagePublicUrl: String?,
        caption: String
    ): Result<String> {
        val approved = decisionEngine.requestTierCApproval(
            actionTitle = "Publish Instagram Post",
            details = "Image: ${imagePublicUrl ?: "None"}\nCaption: ${caption.take(220)}",
            category = "social_instagram"
        )
        if (!approved) {
            return Result.failure(SecurityException("Instagram publish cancelled by user."))
        }

        return withContext(Dispatchers.IO) {
            val accessToken = vault.getSecret(KEY_INSTAGRAM_TOKEN).trim()
            val igUserId = vault.getSecret(KEY_INSTAGRAM_USER_ID).trim()
            if (accessToken.isEmpty() || igUserId.isEmpty()) {
                return@withContext Result.failure(
                    IllegalStateException("Configure $KEY_INSTAGRAM_TOKEN and $KEY_INSTAGRAM_USER_ID in Vault.")
                )
            }
            if (imagePublicUrl.isNullOrBlank()) {
                return@withContext Result.failure(
                    IllegalArgumentException("Instagram Graph API requires a public HTTPS image URL.")
                )
            }
            runCatching {
                val encImg = URLEncoder.encode(imagePublicUrl.trim(), "UTF-8")
                val encCap = URLEncoder.encode(caption.trim(), "UTF-8")
                val encTok = URLEncoder.encode(accessToken, "UTF-8")

                val createJson = httpRequestJson(
                    urlStr = "https://graph.facebook.com/v19.0/$igUserId/media?image_url=$encImg&caption=$encCap&access_token=$encTok",
                    method = "POST",
                    bearerToken = null,
                    bodyJson = ""
                )
                val creationId = createJson.optString("id").ifBlank {
                    error("Failed to create Instagram media container.")
                }
                val publishJson = httpRequestJson(
                    urlStr = "https://graph.facebook.com/v19.0/$igUserId/media_publish?creation_id=$creationId&access_token=$encTok",
                    method = "POST",
                    bearerToken = null,
                    bodyJson = ""
                )
                val publishedId = publishJson.optString("id", creationId)
                "Instagram post published (ID: $publishedId)."
            }
        }
    }

    private fun httpRequestJson(
        urlStr: String,
        method: String,
        bearerToken: String?,
        bodyJson: String?
    ): JSONObject {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 15_000
            readTimeout = 15_000
            setRequestProperty("Accept", "application/json")
            if (!bearerToken.isNullOrBlank()) {
                setRequestProperty("Authorization", "Bearer $bearerToken")
            }
            if (bodyJson != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }
        if (bodyJson != null && bodyJson.isNotEmpty()) {
            conn.outputStream.use { it.write(bodyJson.toByteArray(Charsets.UTF_8)) }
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
        const val KEY_YOUTUBE_OAUTH_TOKEN = "youtube_oauth_token"
        const val KEY_INSTAGRAM_TOKEN = "instagram_access_token"
        const val KEY_INSTAGRAM_USER_ID = "instagram_user_id"
    }
}