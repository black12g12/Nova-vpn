package com.novavpn

enum class VpnProtocol(val label: String) {
    WIREGUARD("WireGuard"),
    OPENVPN("OpenVPN")
}

data class VpnProfile(
    val name: String,
    val serverHost: String,
    val serverPort: Int,
    val protocol: VpnProtocol,
    val transport: String = "UDP"
)

sealed class ProfileValidation {
    data class Valid(val profile: VpnProfile) : ProfileValidation()
    data class Invalid(val reason: String) : ProfileValidation()
}

object ProfileValidator {
    fun validate(
        name: String,
        host: String,
        portText: String,
        protocol: VpnProtocol,
        transport: String
    ): ProfileValidation {
        val cleanName = name.trim()
        val cleanHost = host.trim().removePrefix("https://").removePrefix("http://").trimEnd('/')

        if (cleanName.isBlank()) return ProfileValidation.Invalid("Enter a profile name.")
        if (cleanHost.isBlank()) return ProfileValidation.Invalid("Enter your VPN server hostname or IP address.")
        if (cleanHost.any { it.isWhitespace() || it == '/' || it == ':' && cleanHost.count { c -> c == ':' } == 1 }) {
            return ProfileValidation.Invalid("Enter a hostname or IP address only. Do not include a URL or path.")
        }

        val isIpv4 = cleanHost.matches(Regex("^(25[0-5]|2[0-4]\\d|1?\\d?\\d)(\\.(25[0-5]|2[0-4]\\d|1?\\d?\\d)){3}$"))
        val isIpv6 = cleanHost.contains(':') && cleanHost.matches(Regex("^[0-9a-fA-F:]+$"))
        val isHostname = cleanHost.length <= 253 &&
            cleanHost.matches(Regex("(?i)^(?=.{1,253}$)([a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\\.)*[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?$"))
        if (!isIpv4 && !isIpv6 && !isHostname) {
            return ProfileValidation.Invalid("That server address does not look valid.")
        }

        val port = portText.toIntOrNull()
            ?: return ProfileValidation.Invalid("Port must be a number from 1 to 65535.")
        if (port !in 1..65535) return ProfileValidation.Invalid("Port must be between 1 and 65535.")
        if (transport !in setOf("UDP", "TCP")) {
            return ProfileValidation.Invalid("Choose UDP or TCP.")
        }
        if (protocol == VpnProtocol.WIREGUARD && transport != "UDP") {
            return ProfileValidation.Invalid("WireGuard uses UDP transport.")
        }

        return ProfileValidation.Valid(
            VpnProfile(cleanName, cleanHost, port, protocol, transport)
        )
    }
}
