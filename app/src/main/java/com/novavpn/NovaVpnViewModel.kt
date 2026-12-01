package com.novavpn

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.lifecycle.ViewModel
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.wireguard.android.backend.Tunnel
import java.util.concurrent.Executors

/** Owns the VPN backend beyond an Activity's Compose lifecycle. */
class NovaVpnViewModel : ViewModel() {
    val executor = Executors.newSingleThreadExecutor()
    var tunnelState by androidx.compose.runtime.mutableStateOf(Tunnel.State.DOWN)
        private set
    private var session: WireGuardSession? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    fun initialize(context: Context) {
        if (session != null) return
        session = WireGuardSession(context.applicationContext) { state -> mainHandler.post { tunnelState = state } }
        tunnelState = session?.currentState ?: Tunnel.State.DOWN
    }

    fun session(): WireGuardSession =
        checkNotNull(session) { "VPN session has not been initialized" }

    override fun onCleared() {
        executor.execute {
            try {
                session?.disconnect()
            } catch (_: Exception) {
                // Best-effort disconnect when the owning Activity is permanently finished.
            } finally {
                executor.shutdown()
            }
        }
        super.onCleared()
    }
}
