package com.novavpn

import android.net.VpnService
import android.content.Intent
import android.os.ParcelFileDescriptor

/**
 * Android VPN service foundation.
 * A real tunnel must be implemented with an authorized VPN protocol and endpoint.
 */
class NovaVpnService : VpnService() {
    private var tunnel: ParcelFileDescriptor? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Deliberately does not create a fake or non-functional tunnel.
        // The protocol engine will be connected here in a later development step.
        stopSelf(startId)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        tunnel?.close()
        tunnel = null
        super.onDestroy()
    }
}
