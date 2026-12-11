package com.projectbaby.ai.core

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

enum class NetworkLinkState(val badge: String) {
    ONLINE_VERIFIED("Online"),
    ONLINE_DEGRADED("Hybrid"),
    OFFLINE("Offline")
}

/**
 * Zero-Delay Online/Offline Connectivity Switch:
 * - Uses ConnectivityManager.NetworkCallback for instant 0ms drop detection.
 * - Uses a strict 1.5-second cloud health probe so Baby never stalls for 15s on dead Wi-Fi.
 */
class ConnectivitySwitch(context: Context) {

    private val appContext = context.applicationContext
    private val connectivityManager =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val probeClient = OkHttpClient.Builder()
        .connectTimeout(1500, TimeUnit.MILLISECONDS)
        .readTimeout(1500, TimeUnit.MILLISECONDS)
        .callTimeout(1800, TimeUnit.MILLISECONDS)
        .retryOnConnectionFailure(false)
        .build()

    private val _state = MutableStateFlow(evaluateFastLocalState())
    val state: StateFlow<NetworkLinkState> = _state.asStateFlow()

    val isOnlineNow: Boolean
        get() = _state.value != NetworkLinkState.OFFLINE

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            scope.launch { verifyCloudHealth() }
        }

        override fun onLost(network: Network) {
            val fallback = evaluateFastLocalState()
            _state.value = fallback
            if (fallback != NetworkLinkState.OFFLINE) {
                scope.launch { verifyCloudHealth() }
            }
        }

        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
            val validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            val internet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            if (!internet) {
                _state.value = NetworkLinkState.OFFLINE
            } else if (validated) {
                _state.value = NetworkLinkState.ONLINE_VERIFIED
            } else {
                _state.value = NetworkLinkState.ONLINE_DEGRADED
                scope.launch { verifyCloudHealth() }
            }
        }
    }

    init {
        registerCallback()
        scope.launch { verifyCloudHealth() }
    }

    private fun registerCallback() {
        runCatching {
            val req = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            connectivityManager.registerNetworkCallback(req, callback)
        }
    }

    private fun evaluateFastLocalState(): NetworkLinkState {
        val active = connectivityManager.activeNetwork ?: return NetworkLinkState.OFFLINE
        val caps = connectivityManager.getNetworkCapabilities(active) ?: return NetworkLinkState.OFFLINE
        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
            return NetworkLinkState.OFFLINE
        }
        return if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) {
            NetworkLinkState.ONLINE_VERIFIED
        } else {
            NetworkLinkState.ONLINE_DEGRADED
        }
    }

    /**
     * Performs a fast 1.5s probe to verify real internet reachability before cloud LLM/TTS calls.
     */
    suspend fun verifyCloudHealth(): NetworkLinkState = withContext(Dispatchers.IO) {
        if (evaluateFastLocalState() == NetworkLinkState.OFFLINE) {
            _state.value = NetworkLinkState.OFFLINE
            return@withContext NetworkLinkState.OFFLINE
        }

        val reachable = runCatching {
            val request = Request.Builder()
                .url("https://connectivitycheck.gstatic.com/generate_204")
                .head()
                .build()
            probeClient.newCall(request).execute().use { resp ->
                resp.code in 200..399
            }
        }.getOrDefault(false)

        val result = if (reachable) NetworkLinkState.ONLINE_VERIFIED else NetworkLinkState.OFFLINE
        _state.value = result
        result
    }

    fun markCloudUnreachableTemporarily() {
        if (_state.value == NetworkLinkState.ONLINE_VERIFIED) {
            _state.value = NetworkLinkState.ONLINE_DEGRADED
        }
    }

    fun unregister() {
        runCatching { connectivityManager.unregisterNetworkCallback(callback) }
    }
}