package com.novavpn

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                NovaVpnHome()
            }
        }
    }
}

@Composable
private fun NovaVpnHome() {
    var profileName by remember { mutableStateOf("My server") }
    var serverHost by remember { mutableStateOf("") }
    var serverPort by remember { mutableStateOf("51820") }
    var protocol by remember { mutableStateOf(VpnProtocol.WIREGUARD) }
    var transport by remember { mutableStateOf("UDP") }
    var validationMessage by remember { mutableStateOf("Enter details from a VPN server you own or are authorized to use.") }
    var savedProfile by remember { mutableStateOf<VpnProfile?>(null) }
    var isValid by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Text("NOVA VPN", style = MaterialTheme.typography.headlineMedium)
                Text("Secure connection workspace", style = MaterialTheme.typography.bodyMedium)
            }
            item {
                Card(shape = RoundedCornerShape(24.dp)) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Not connected", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "Connection engine is not installed yet. First add and validate your server profile.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
            item {
                Text("Network", style = MaterialTheme.typography.titleMedium)
                Card(shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Ethio telecom", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Carrier selection is only a label. Your SIM plan and data balance still apply.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
            item {
                Text("VPN server profile", style = MaterialTheme.typography.titleMedium)
                Card(shape = RoundedCornerShape(18.dp)) {
                    Column(
                        Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = profileName,
                            onValueChange = { profileName = it; isValid = false },
                            label = { Text("Profile name") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = serverHost,
                            onValueChange = { serverHost = it; isValid = false },
                            label = { Text("Server hostname or IP") },
                            placeholder = { Text("vpn.example.com") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = serverPort,
                            onValueChange = { serverPort = it.filter { character -> character.isDigit() }.take(5); isValid = false },
                            label = { Text("Server port") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                        Text("Protocol", style = MaterialTheme.typography.labelLarge)
                        VpnProtocol.values().forEach { option ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(
                                    selected = protocol == option,
                                    onClick = {
                                        protocol = option
                                        if (option == VpnProtocol.WIREGUARD) transport = "UDP"
                                        isValid = false
                                    }
                                )
                                Text(option.label)
                            }
                        }
                        if (protocol == VpnProtocol.OPENVPN) {
                            Text("Transport", style = MaterialTheme.typography.labelLarge)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                listOf("UDP", "TCP").forEach { option ->
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        RadioButton(
                                            selected = transport == option,
                                            onClick = { transport = option; isValid = false }
                                        )
                                        Text(option)
                                    }
                                }
                            }
                        } else {
                            Text("Transport: UDP", style = MaterialTheme.typography.bodySmall)
                        }
                        Button(
                            onClick = {
                                when (val result = ProfileValidator.validate(
                                    profileName, serverHost, serverPort, protocol, transport
                                )) {
                                    is ProfileValidation.Valid -> {
                                        savedProfile = result.profile
                                        validationMessage = "Profile details are valid. Server reachability has not been tested."
                                        isValid = true
                                    }
                                    is ProfileValidation.Invalid -> {
                                        savedProfile = null
                                        validationMessage = result.reason
                                        isValid = false
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Validate profile")
                        }
                        Text(
                            validationMessage,
                            color = if (isValid) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
            item {
                savedProfile?.let { profile ->
                    Card(shape = RoundedCornerShape(18.dp)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Validated profile", style = MaterialTheme.typography.titleMedium)
                            Text(profile.name, style = MaterialTheme.typography.titleSmall)
                            Text("${profile.serverHost}:${profile.serverPort}")
                            Text("${profile.protocol.label} • ${profile.transport}")
                            Text(
                                "This checks the fields only. It does not confirm that the server is online or that your account can access it.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
            item {
                Text(
                    "Nova VPN does not generate free mobile data or bypass carrier billing. You need an authorized VPN server and an active internet connection.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}
