package com.novavpn

import android.content.Context
import com.wireguard.android.backend.GoBackend
import com.wireguard.android.backend.Tunnel
import com.wireguard.config.Config

data class WireGuardStats(
    val receivedBytes: Long,
    val transmittedBytes: Long,
    val latestHandshakeEpochMillis: Long,
    val peerCount: Int
)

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

    /** Reads real peer counters and the newest server handshake timestamp from WireGuard. */
    fun trafficStats(): WireGuardStats {
        val stats = backend.getStatistics(tunnel)
        val latestHandshake = stats.peers()
            .mapNotNull { peer -> stats.peer(peer)?.latestHandshakeEpochMillis() }
            .filter { it > 0L }
            .maxOrNull() ?: 0L
        return WireGuardStats(
            receivedBytes = stats.totalRx(),
            transmittedBytes = stats.totalTx(),
            latestHandshakeEpochMillis = latestHandshake,
            peerCount = stats.peers().size
        )
    }
}
