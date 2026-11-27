package com.recall.app.core.ui.components

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

@Composable
fun rememberIsOffline(): State<Boolean> {
    val context = LocalContext.current
    val isOffline = remember { mutableStateOf(false) }

    DisposableEffect(context) {
        var connectivityManager: ConnectivityManager? = null
        var callback: ConnectivityManager.NetworkCallback? = null

        runCatching {
            val cm = context.applicationContext
                .getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return@runCatching
            connectivityManager = cm
            isOffline.value = !cm.isCurrentlyOnline()

            val networkCallback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    isOffline.value = false
                }

                override fun onLost(network: Network) {
                    isOffline.value = !cm.isCurrentlyOnline()
                }

                override fun onUnavailable() {
                    isOffline.value = true
                }

                override fun onCapabilitiesChanged(
                    network: Network,
                    networkCapabilities: NetworkCapabilities
                ) {
                    val online = networkCapabilities.hasCapability(
                        NetworkCapabilities.NET_CAPABILITY_INTERNET
                    ) && networkCapabilities.hasCapability(
                        NetworkCapabilities.NET_CAPABILITY_VALIDATED
                    )
                    isOffline.value = !online
                }
            }
            callback = networkCallback
            cm.registerDefaultNetworkCallback(networkCallback)
        }.onFailure {
            isOffline.value = false
        }

        onDispose {
            runCatching {
                val cb = callback
                if (cb != null) {
                    connectivityManager?.unregisterNetworkCallback(cb)
                }
            }
        }
    }

    return isOffline
}

private fun ConnectivityManager.isCurrentlyOnline(): Boolean {
    val network = activeNetwork ?: return false
    val capabilities = getNetworkCapabilities(network) ?: return false
    return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
        capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
}
