package com.projectbaby.ai.automation

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.URLEncoder

data class NowPlayingState(
    val title: String = "",
    val mood: String = "",
    val streamUrl: String = "",
    val isPlaying: Boolean = false
)

class MoodMusicEngine(
    private val context: Context
) {
    private val _nowPlaying = MutableStateFlow(NowPlayingState())
    val nowPlaying: StateFlow<NowPlayingState> = _nowPlaying.asStateFlow()

    private var mediaPlayer: MediaPlayer? = null

    fun playStream(title: String, mood: String, streamUrl: String) {
        stop()
        if (streamUrl.isBlank()) return
        runCatching {
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setDataSource(streamUrl)
                setOnPreparedListener { mp ->
                    mp.start()
                    _nowPlaying.value = NowPlayingState(
                        title = title,
                        mood = mood,
                        streamUrl = streamUrl,
                        isPlaying = true
                    )
                }
                setOnCompletionListener {
                    _nowPlaying.value = _nowPlaying.value.copy(isPlaying = false)
                }
                setOnErrorListener { _, _, _ ->
                    _nowPlaying.value = _nowPlaying.value.copy(isPlaying = false)
                    true
                }
                prepareAsync()
            }
            mediaPlayer = player
        }
    }

    fun togglePlayPause() {
        val player = mediaPlayer ?: return
        runCatching {
            if (player.isPlaying) {
                player.pause()
                _nowPlaying.value = _nowPlaying.value.copy(isPlaying = false)
            } else {
                player.start()
                _nowPlaying.value = _nowPlaying.value.copy(isPlaying = true)
            }
        }
    }

    fun stop() {
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.reset()
            mediaPlayer?.release()
        }
        mediaPlayer = null
        _nowPlaying.value = _nowPlaying.value.copy(isPlaying = false)
    }

    fun openYouTubeMoodPip(moodQuery: String) {
        val encoded = URLEncoder.encode(moodQuery.ifBlank { "lofi focus music" }, "UTF-8")
        val intent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://www.youtube.com/results?search_query=$encoded")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun release() {
        stop()
    }
}