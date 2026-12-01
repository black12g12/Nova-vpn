package com.novavpn

import android.app.Activity
import android.net.VpnService
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import com.wireguard.android.backend.Tunnel
import com.wireguard.config.Config
import java.util.concurrent.Executors

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val vpnViewModel = ViewModelProvider(this)[NovaVpnViewModel::class.java]
        vpnViewModel.initialize(applicationContext)
        setContent { MaterialTheme { NovaVpnHome(vpnViewModel) } }
    }
}

@Composable
private fun NovaVpnHome(vpnViewModel: NovaVpnViewModel) {
    val context = LocalContext.current
    val profileStore = remember(context) { VpnProfileStore(context) }
    val profiles = remember { mutableStateListOf<VpnProfile>().apply { addAll(profileStore.loadProfiles()) } }
    val executor = vpnViewModel.executor
    var importedConfig by remember { mutableStateOf<Config?>(null) }
    var configLabel by remember { mutableStateOf("No WireGuard config imported") }
    var vpnMessage by remember { mutableStateOf("Import a .conf file from your WireGuard server provider.") }
    val tunnelState = vpnViewModel.tunnelState
    var receivedBytes by remember { mutableStateOf(0L) }
    var transmittedBytes by remember { mutableStateOf(0L) }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    fun postVpnMessage(message: String) { mainHandler.post { vpnMessage = message } }
    val session = vpnViewModel.session()
    fun refreshTrafficStats() {
        executor.execute {
            try {
                val (rx, tx) = session.trafficStats()
                mainHandler.post {
                    receivedBytes = rx
                    transmittedBytes = tx
                }
            } catch (error: Exception) {
                postVpnMessage("Could not read traffic statistics: ${error.message ?: "unknown error"}")
            }
        }
    }
    fun connectTunnel() {
        val config = importedConfig ?: return
        vpnMessage = "Connecting..."
        executor.execute {
            try {
                session.connect(config)
                val (rx, tx) = session.trafficStats()
                mainHandler.post {
                    receivedBytes = rx
                    transmittedBytes = tx
                    vpnMessage = "WireGuard tunnel started."
                }
            } catch (error: Exception) {
                postVpnMessage("Connection failed: ${error.message ?: "check the config and server"}")
            }
        }
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) connectTunnel()
        else vpnMessage = "VPN permission was not granted."
    }
    val configPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            vpnMessage = "Reading WireGuard configuration..."
            executor.execute {
                try {
                    val parsed = context.contentResolver.openInputStream(uri)?.use { Config.parse(it) }
                        ?: throw IllegalStateException("Could not open that file")
                    mainHandler.post {
                        importedConfig = parsed
                        configLabel = "WireGuard configuration imported"
                        vpnMessage = "Config parsed. Private keys stay in memory and are not saved."
                    }
                } catch (error: Exception) {
                    mainHandler.post {
                        importedConfig = null
                        configLabel = "No valid WireGuard config imported"
                        vpnMessage = "Import failed: ${error.message ?: "invalid configuration"}"
                    }
                }
            }
        }
    }
    fun requestConnection() {
        if (importedConfig == null) {
            vpnMessage = "Import a valid WireGuard .conf file first."
            return
        }
        val permissionIntent = VpnService.prepare(context)
        if (permissionIntent != null) permissionLauncher.launch(permissionIntent) else connectTunnel()
    }
    var profileName by remember { mutableStateOf("My server") }
    var serverHost by remember { mutableStateOf("") }
    var serverPort by remember { mutableStateOf("51820") }
    var protocol by remember { mutableStateOf(VpnProtocol.WIREGUARD) }
    var transport by remember { mutableStateOf("UDP") }
    var validationMessage by remember { mutableStateOf("Enter details from a VPN server you own or are authorized to use.") }
    var validatedProfile by remember { mutableStateOf<VpnProfile?>(null) }
    var isValid by remember { mutableStateOf(false) }

    fun loadProfile(profile: VpnProfile) {
        profileName = profile.name
        serverHost = profile.serverHost
        serverPort = profile.serverPort.toString()
        protocol = profile.protocol
        transport = profile.transport
        validatedProfile = profile
        isValid = true
        validationMessage = "Saved profile loaded. Validate again after editing."
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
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
                        Modifier.fillMaxWidth().padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("WireGuard engine ready", style = MaterialTheme.typography.titleLarge)
                        Text("Import a valid server configuration to start a real encrypted tunnel.")
                    }
                }
            }
            item {
                Card(shape = RoundedCornerShape(24.dp)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(if (tunnelState == Tunnel.State.UP) "Connected" else "Not connected", style = MaterialTheme.typography.titleLarge)
                        Text("WireGuard status: ${tunnelState.name}")
                        Text(if (tunnelState == Tunnel.State.UP) "The WireGuard backend reports the tunnel as active." else "No active WireGuard tunnel.", style = MaterialTheme.typography.bodySmall)
                        Text("Received: ${formatTraffic(receivedBytes)}")
                        Text("Sent: ${formatTraffic(transmittedBytes)}")
                        OutlinedButton(
                            onClick = { refreshTrafficStats() },
                            enabled = tunnelState == Tunnel.State.UP,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Refresh traffic stats") }
                        Text(vpnMessage, style = MaterialTheme.typography.bodySmall)
                        Text(configLabel, style = MaterialTheme.typography.bodyMedium)
                        OutlinedButton(onClick = { configPicker.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth()) {
                            Text("Import WireGuard .conf")
                        }
                        Button(
                            onClick = { requestConnection() },
                            enabled = importedConfig != null && tunnelState != Tunnel.State.UP,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Connect") }
                        OutlinedButton(
                            onClick = {
                                vpnMessage = "Disconnecting..."
                                executor.execute {
                                    try {
                                        session.disconnect()
                                        mainHandler.post {
                                            receivedBytes = 0L
                                            transmittedBytes = 0L
                                            importedConfig = null
                                            configLabel = "Configuration cleared from app memory"
                                            vpnMessage = "Disconnected. Imported configuration reference cleared."
                                        }
                                    } catch (error: Exception) {
                                        postVpnMessage("Disconnect failed: ${error.message ?: "unknown error"}")
                                    }
                                }
                            },
                            enabled = tunnelState == Tunnel.State.UP,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Disconnect") }
                        Text("Only import a config from a server you own or trust. The file contains a private key. Nova VPN drops its config reference after disconnect, but this is not a guaranteed physical memory wipe.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            item {
                Text("Network", style = MaterialTheme.typography.titleMedium)
                Card(shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Ethio telecom", style = MaterialTheme.typography.titleSmall)
                        Text("Carrier selection is only a label. Your SIM plan and data balance still apply.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            item {
                Text("Saved server notes", style = MaterialTheme.typography.titleMedium)
                Text("These details are for reference only. They are not used to create a WireGuard tunnel.", style = MaterialTheme.typography.bodySmall)
                Card(shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = profileName,
                            onValueChange = { profileName = it; isValid = false; validatedProfile = null },
                            label = { Text("Note name") }, modifier = Modifier.fillMaxWidth(), singleLine = true
                        )
                        OutlinedTextField(
                            value = serverHost,
                            onValueChange = { serverHost = it; isValid = false; validatedProfile = null },
                            label = { Text("Server hostname or IP") }, placeholder = { Text("vpn.example.com") },
                            modifier = Modifier.fillMaxWidth(), singleLine = true
                        )
                        OutlinedTextField(
                            value = serverPort,
                            onValueChange = { serverPort = it.filter { character -> character.isDigit() }.take(5); isValid = false; validatedProfile = null },
                            label = { Text("Server port") }, modifier = Modifier.fillMaxWidth(), singleLine = true
                        )
                        Text("Protocol", style = MaterialTheme.typography.labelLarge)
                        listOf(VpnProtocol.WIREGUARD).forEach { option ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(selected = protocol == option, onClick = {
                                    protocol = option
                                    if (option == VpnProtocol.WIREGUARD) transport = "UDP"
                                    isValid = false
                                    validatedProfile = null
                                })
                                Text(option.label)
                            }
                        }
                        if (false) {
                            Text("Transport", style = MaterialTheme.typography.labelLarge)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                listOf("UDP", "TCP").forEach { option ->
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        RadioButton(selected = transport == option, onClick = {
                                            transport = option; isValid = false; validatedProfile = null
                                        })
                                        Text(option)
                                    }
                                }
                            }
                        } else {
                            Text("Transport: UDP", style = MaterialTheme.typography.bodySmall)
                        }
                        Button(onClick = {
                            when (val result = ProfileValidator.validate(profileName, serverHost, serverPort, protocol, transport)) {
                                is ProfileValidation.Valid -> {
                                    validatedProfile = result.profile
                                    validationMessage = "Profile details are valid. Server reachability has not been tested."
                                    isValid = true
                                }
                                is ProfileValidation.Invalid -> {
                                    validatedProfile = null
                                    validationMessage = result.reason
                                    isValid = false
                                }
                            }
                        }, modifier = Modifier.fillMaxWidth()) { Text("Validate note") }
                        Button(
                            onClick = {
                                validatedProfile?.let { profile ->
                                    profileStore.saveProfile(profile)
                                    val index = profiles.indexOfFirst { it.name.equals(profile.name, true) }
                                    if (index >= 0) profiles[index] = profile else profiles.add(profile)
                                    validationMessage = "Profile saved on this device."
                                }
                            },
                            enabled = isValid && validatedProfile != null,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Save note") }
                        Text(
                            validationMessage,
                            color = if (isValid) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
            item { Text("Saved notes (${profiles.size})", style = MaterialTheme.typography.titleMedium) }
            if (profiles.isEmpty()) {
                item { Text("No profiles saved yet. Validate a server profile, then tap Save profile.") }
            } else {
                items(profiles, key = { "${it.name}:${it.serverHost}:${it.serverPort}" }) { profile ->
                    Card(shape = RoundedCornerShape(16.dp)) {
                        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(profile.name, style = MaterialTheme.typography.titleSmall)
                            Text("${profile.serverHost}:${profile.serverPort}")
                            Text("${profile.protocol.label} • ${profile.transport}", style = MaterialTheme.typography.bodySmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { loadProfile(profile) }) { Text("Load") }
                                TextButton(onClick = {
                                    profileStore.deleteProfile(profile)
                                    profiles.remove(profile)
                                    if (validatedProfile == profile) {
                                        validatedProfile = null
                                        isValid = false
                                    }
                                }) { Text("Delete") }
                            }
                        }
                    }
                }
            }
            item {
                Text("Only non-secret server metadata is stored locally. The WireGuard private key from an imported config is not saved by the profile store.", style = MaterialTheme.typography.bodySmall)
                Text("Nova VPN does not generate free mobile data or bypass carrier billing. You need an authorized VPN server and an active internet connection.", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

 
private fun formatTraffic(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val units = listOf("KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var unitIndex = -1
    do {
        value /= 1024.0
        unitIndex++
    } while (value >= 1024.0 && unitIndex < units.lastIndex)
    return String.format(java.util.Locale.US, "%.1f %s", value, units[unitIndex])
}
