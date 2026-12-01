package com.novavpn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileValidatorTest {
    @Test
    fun acceptsValidWireGuardProfile() {
        val result = ProfileValidator.validate(
            name = "My server",
            host = "vpn.example.com",
            portText = "51820",
            protocol = VpnProtocol.WIREGUARD,
            transport = "UDP"
        )
        assertTrue(result is ProfileValidation.Valid)
    }

    @Test
    fun rejectsOutOfRangePort() {
        val result = ProfileValidator.validate(
            name = "My server",
            host = "vpn.example.com",
            portText = "70000",
            protocol = VpnProtocol.WIREGUARD,
            transport = "TCP"
        )
        assertTrue(result is ProfileValidation.Invalid)
        assertEquals(
            "Port must be between 1 and 65535.",
            (result as ProfileValidation.Invalid).reason
        )
    }

    @Test
    fun rejectsWireGuardOverTcp() {
        val result = ProfileValidator.validate(
            name = "My server",
            host = "vpn.example.com",
            portText = "51820",
            protocol = VpnProtocol.WIREGUARD,
            transport = "TCP"
        )
        assertTrue(result is ProfileValidation.Invalid)
    }

    @Test
    fun rejectsUrlInsteadOfHostname() {
        val result = ProfileValidator.validate(
            name = "My server",
            host = "https://vpn.example.com/path",
            portText = "443",
            protocol = VpnProtocol.OPENVPN,
            transport = "TCP"
        )
        assertTrue(result is ProfileValidation.Invalid)
    }
}
