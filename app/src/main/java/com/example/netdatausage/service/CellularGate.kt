package com.example.netdatausage.service

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Handler
import android.os.Looper
import android.util.Log

class CellularGate(private val context: Context) {
    private val manager = context.getSystemService(ConnectivityManager::class.java)
    private var network: Network? = null
    private var callback: ConnectivityManager.NetworkCallback? = null

    fun acquire(onReady: () -> Unit, onFailure: (String) -> Unit) {
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_CELLULAR)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()

        var done = false
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(net: Network) {
                if (done) return
                done = true
                network = net
                runCatching { manager.bindProcessToNetwork(net) }
                Log.d("CellularGate", "bound to cellular network")
                onReady()
            }

            override fun onLost(net: Network) {
                if (network == net) {
                    network = null
                    runCatching { manager.bindProcessToNetwork(null) }
                }
            }
        }
        callback = cb
        try {
            manager.requestNetwork(request, cb)
        } catch (_: SecurityException) {
            @Suppress("DEPRECATION")
            val fallback = manager.allNetworks.firstOrNull { net ->
                val caps = manager.getNetworkCapabilities(net)
                caps != null &&
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            }
            if (fallback != null) {
                done = true
                network = fallback
                runCatching { manager.bindProcessToNetwork(fallback) }
                callback = null
                onReady()
            } else {
                onFailure("Mobile data unavailable. Connect to cellular and try again.")
                release()
            }
            return
        }

        Handler(Looper.getMainLooper()).postDelayed({
            if (!done) {
                done = true
                Log.d("CellularGate", "no cellular network found")
                onFailure("No mobile data network found. Connect to cellular and try again.")
                release()
            }
        }, 5000)
    }

    fun release() {
        callback?.let { runCatching { manager.unregisterNetworkCallback(it) } }
        callback = null
        network = null
        runCatching { manager.bindProcessToNetwork(null) }
    }
}
