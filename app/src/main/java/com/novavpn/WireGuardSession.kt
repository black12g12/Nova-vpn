package com.novavpn

import android.content.Context
import com.wireguard.android.backend.GoBackend
import com.wireguard.android.backend.Tunnel
import com.wireguard.config.Config

/** Adapter for the official WireGuard userspace backend. Call methods off the main thread. */
class WireGuardSession(context: Context, private val onStateChanged: (Tunnel.State) -> Unit) {
    private val backend = GoBackend(context.applicationContext)
    @Volatile
    var currentState: Tunnel.State = Tunnel.State.DOWN
        private set

    private val tunnel = object : Tunnel {
        override fun getName(): String = "nova"
        override fun onStateChange(newState: Tunnel.State) {
            currentState = newState
            onStateChanged(newState)
        }
    }

    fun connect(config: Config) {
        backend.setState(tunnel, Tunnel.State.UP, config)
        currentState = Tunnel.State.UP
    }

    fun disconnect() {
        backend.setState(tunnel, Tunnel.State.DOWN, null)
        currentState = Tunnel.State.DOWN
    }

    /** Returns received and transmitted peer traffic in bytes. */
    fun trafficStats(): Pair<Long, Long> {
        val stats = backend.getStatistics(tunnel)
        return stats.totalRx() to stats.totalTx()
    }
}
