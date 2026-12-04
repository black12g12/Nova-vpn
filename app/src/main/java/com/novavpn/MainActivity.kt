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
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.CircleShape
import androidx.lifecycle.ViewModelProvider
import com.wireguard.android.backend.Tunnel
import com.wireguard.config.Config

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val vpnViewModel = ViewModelProvider(this)[NovaVpnViewModel::class.java]
        vpnViewModel.initialize(applicationContext)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = Color(0xFF58E1C1), onPrimary = Color(0xFF062B25),
                background = Color(0xFF080D16), surface = Color(0xFF111A27),
                surfaceVariant = Color(0xFF1A2636), onSurface = Color(0xFFEAF2F7),
                onSurfaceVariant = Color(0xFF9BAAB9)
            )) { NovaVpnHome(vpnViewModel) }
        }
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
    var latestHandshakeEpochMillis by remember { mutableStateOf(0L) }
    var peerCount by remember { mutableStateOf(0) }
    var connectionPending by remember { mutableStateOf(false) }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    fun postVpnMessage(message: String) { mainHandler.post { vpnMessage = message } }
    val session = vpnViewModel.session()
    fun refreshTrafficStats() {
        executor.execute {
            try {
                val stats = session.trafficStats()
                mainHandler.post {
                    receivedBytes = stats.receivedBytes
                    transmittedBytes = stats.transmittedBytes
                    latestHandshakeEpochMillis = stats.latestHandshakeEpochMillis
                    peerCount = stats.peerCount
                }
            } catch (error: Exception) {
                postVpnMessage("Could not read traffic statistics: ${error.message ?: "unknown error"}")
            }
        }
    }
    fun connectTunnel() {
        val config = importedConfig ?: run { connectionPending = false; return }
        if (tunnelState == Tunnel.State.UP) { connectionPending = false; return }
        connectionPending = true
        vpnMessage = "Connecting..."
        executor.execute {
            try {
                session.connect(config)
                val stats = session.trafficStats()
                mainHandler.post {
                    receivedBytes = stats.receivedBytes
                    transmittedBytes = stats.transmittedBytes
                    latestHandshakeEpochMillis = stats.latestHandshakeEpochMillis
                    peerCount = stats.peerCount
                    connectionPending = false
                    vpnMessage = "WireGuard tunnel started. Waiting for server handshake."
                }
            } catch (error: Exception) {
                mainHandler.post {
                    connectionPending = false
                    vpnMessage = "Connection failed: ${error.message ?: "check the config and server"}"
                }
            }
        }
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) connectTunnel()
        else { connectionPending = false; vpnMessage = "VPN permission was not granted." }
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
    LaunchedEffect(tunnelState) {
        if (tunnelState == Tunnel.State.UP) {
            while (true) {
                refreshTrafficStats()
                delay(5_000)
            }
        } else {
            latestHandshakeEpochMillis = 0L
            peerCount = 0
        }
    }
    fun requestConnection() {
        if (connectionPending || tunnelState == Tunnel.State.UP) return
        if (importedConfig == null) {
            vpnMessage = "Import a valid WireGuard .conf file first."
            return
        }
        connectionPending = true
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

    var showNotes by remember { mutableStateOf(false) }
    Surface(Modifier.fillMaxSize(), color = Color(0xFF080D16)) {
        LazyColumn(
            Modifier.fillMaxSize().padding(horizontal = 18.dp),
            contentPadding = PaddingValues(top = 22.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(shape = RoundedCornerShape(14.dp), color = Color(0xFF153B3A)) {
                            Text("N", Modifier.padding(horizontal = 14.dp, vertical = 8.dp), color = Color(0xFF58E1C1), style = MaterialTheme.typography.headlineSmall)
                        }
                        Column {
                            Text("NOVA VPN", color = Color.White, style = MaterialTheme.typography.titleLarge)
                            Text("PRIVATE CONNECTION", color = Color(0xFF8A9BAE), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    Surface(shape = RoundedCornerShape(50), color = Color(0xFF142B2A), border = BorderStroke(1.dp, Color(0xFF28544C))) {
                        Text("WIREGUARD", Modifier.padding(horizontal = 12.dp, vertical = 7.dp), color = Color(0xFF72E5C7), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            item {
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF111D2B)), border = BorderStroke(1.dp, Color(0xFF233448))) {
                    Column(Modifier.fillMaxWidth().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Surface(shape = RoundedCornerShape(50), color = if (tunnelState == Tunnel.State.UP) Color(0xFF153C35) else Color(0xFF202C3B)) {
                            Text(if (tunnelState == Tunnel.State.UP) "●  TUNNEL ACTIVE" else "●  NOT CONNECTED", Modifier.padding(horizontal = 14.dp, vertical = 8.dp), color = if (tunnelState == Tunnel.State.UP) Color(0xFF72E5C7) else Color(0xFFB5C2D0), style = MaterialTheme.typography.labelMedium)
                        }
                        Text(if (tunnelState == Tunnel.State.UP) "WireGuard tunnel is active" else "Your privacy starts here", color = Color.White, style = MaterialTheme.typography.headlineSmall)
                        Text(if (tunnelState == Tunnel.State.UP) "Tunnel started. Check traffic to confirm connectivity." else "Import a server configuration to connect", color = Color(0xFF9BAAB9), style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(6.dp))
                        Button(
                            onClick = { if (tunnelState == Tunnel.State.UP) refreshTrafficStats() else requestConnection() },
                            enabled = tunnelState == Tunnel.State.UP || importedConfig != null,
                            enabled = !connectionPending && (tunnelState == Tunnel.State.UP || importedConfig != null),
                            modifier = Modifier.size(132.dp), shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF58E1C1), contentColor = Color(0xFF062B25), disabledContainerColor = Color(0xFF29423F), disabledContentColor = Color(0xFF8CAAA3))
                        ) { Text(if (connectionPending) "WAIT" else if (tunnelState == Tunnel.State.UP) "REFRESH" else "CONNECT", style = MaterialTheme.typography.titleMedium) }
                        Text("Tunnel state: ${tunnelState.name}", color = Color(0xFF8A9BAE), style = MaterialTheme.typography.labelSmall)
                        if (tunnelState == Tunnel.State.UP) {
                            val handshakeAge = if (latestHandshakeEpochMillis > 0L) System.currentTimeMillis() - latestHandshakeEpochMillis else Long.MAX_VALUE
                            val handshakeText = when {
                                latestHandshakeEpochMillis <= 0L && peerCount > 0 -> "Waiting for server handshake"
                                latestHandshakeEpochMillis <= 0L -> "No peer statistics available yet"
                                handshakeAge <= 180_000L -> "Recent handshake • ${formatHandshakeAge(handshakeAge)}"
                                else -> "Last handshake ${formatHandshakeAge(handshakeAge)} • may be stale"
                            }
                            Text(handshakeText, color = if (handshakeAge <= 180_000L) Color(0xFF72E5C7) else Color(0xFFFFC078), style = MaterialTheme.typography.labelMedium)
                        }
                        if (tunnelState == Tunnel.State.UP) {
                            OutlinedButton(onClick = {
                                vpnMessage = "Disconnecting..."
                                executor.execute {
                                    try {
                                        session.disconnect()
                                        mainHandler.post {
                                            receivedBytes = 0L; transmittedBytes = 0L
                                            latestHandshakeEpochMillis = 0L; peerCount = 0
                                            importedConfig = null
                                            configLabel = "Configuration cleared from app memory"
                                            vpnMessage = "Disconnected. Imported configuration reference cleared."
                                        }
                                    } catch (error: Exception) { postVpnMessage("Disconnect failed: ${error.message ?: "unknown error"}") }
                                }
                            }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFFF9B9B)), border = BorderStroke(1.dp, Color(0xFF78444B))) { Text("Disconnect") }
                        }
                    }
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Card(Modifier.weight(1f), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF111A27)), border = BorderStroke(1.dp, Color(0xFF233448))) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("↓  RECEIVED", color = Color(0xFF8A9BAE), style = MaterialTheme.typography.labelSmall)
                            Text(formatTraffic(receivedBytes), color = Color.White, style = MaterialTheme.typography.titleLarge)
                        }
                    }
                    Card(Modifier.weight(1f), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF111A27)), border = BorderStroke(1.dp, Color(0xFF233448))) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("↑  SENT", color = Color(0xFF8A9BAE), style = MaterialTheme.typography.labelSmall)
                            Text(formatTraffic(transmittedBytes), color = Color.White, style = MaterialTheme.typography.titleLarge)
                        }
                    }
                }
            }
            item {
                Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF111A27)), border = BorderStroke(1.dp, Color(0xFF233448))) {
                    Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text("VPN CONFIGURATION", color = Color.White, style = MaterialTheme.typography.titleMedium)
                                Text(configLabel, color = Color(0xFF9BAAB9), style = MaterialTheme.typography.bodySmall)
                            }
                            Text(if (importedConfig != null) "READY" else "SETUP", color = Color(0xFF58E1C1), style = MaterialTheme.typography.labelSmall)
                        }
                        Button(onClick = { configPicker.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E3445), contentColor = Color.White)) { Text("Import WireGuard .conf") }
                        Text(vpnMessage, color = Color(0xFF9BAAB9), style = MaterialTheme.typography.bodySmall)
                        Text("Import a configuration from a server you own or are authorized to use. Private keys are not saved by Nova VPN.", color = Color(0xFF718397), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            item {
                Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF111A27)), border = BorderStroke(1.dp, Color(0xFF233448))) {
                    Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("NETWORK", color = Color.White, style = MaterialTheme.typography.titleMedium)
                        Text("Ethio telecom", color = Color(0xFF58E1C1), style = MaterialTheme.typography.titleSmall)
                        Text("Carrier label only. Your SIM plan and data balance still apply.", color = Color(0xFF9BAAB9), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            item {
                OutlinedButton(onClick = { showNotes = !showNotes }, Modifier.fillMaxWidth(), border = BorderStroke(1.dp, Color(0xFF314257)), colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)) {
                    Text(if (showNotes) "Hide saved server notes" else "Manage saved server notes (${profiles.size})")
                }
            }
            if (showNotes) {
                item {
                    Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF111A27)), border = BorderStroke(1.dp, Color(0xFF233448))) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Server notes only", color = Color.White, style = MaterialTheme.typography.titleMedium)
                            Text("These details are for reference and do not create a tunnel.", color = Color(0xFF9BAAB9), style = MaterialTheme.typography.bodySmall)
                            OutlinedTextField(value = profileName, onValueChange = { profileName = it; isValid = false; validatedProfile = null }, label = { Text("Note name") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                            OutlinedTextField(value = serverHost, onValueChange = { serverHost = it; isValid = false; validatedProfile = null }, label = { Text("Server hostname or IP") }, placeholder = { Text("vpn.example.com") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                            OutlinedTextField(value = serverPort, onValueChange = { serverPort = it.filter { c -> c.isDigit() }.take(5); isValid = false; validatedProfile = null }, label = { Text("Server port") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                            Text("WireGuard uses UDP", color = Color(0xFF9BAAB9), style = MaterialTheme.typography.bodySmall)
                            Button(onClick = {
                                when (val result = ProfileValidator.validate(profileName, serverHost, serverPort, VpnProtocol.WIREGUARD, "UDP")) {
                                    is ProfileValidation.Valid -> { validatedProfile = result.profile; validationMessage = "Details look valid. Server reachability is not tested."; isValid = true }
                                    is ProfileValidation.Invalid -> { validatedProfile = null; validationMessage = result.reason; isValid = false }
                                }
                            }, Modifier.fillMaxWidth()) { Text("Validate note") }
                            Button(onClick = {
                                validatedProfile?.let { profile ->
                                    profileStore.saveProfile(profile)
                                    val index = profiles.indexOfFirst { it.name.equals(profile.name, true) }
                                    if (index >= 0) profiles[index] = profile else profiles.add(profile)
                                    validationMessage = "Note saved on this device."
                                }
                            }, enabled = isValid && validatedProfile != null, modifier = Modifier.fillMaxWidth()) { Text("Save note") }
                            Text(validationMessage, color = Color(0xFF9BAAB9), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                items(profiles, key = { "${it.name}:${it.serverHost}:${it.serverPort}" }) { profile ->
                    Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF111A27))) {
                        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(profile.name, color = Color.White, style = MaterialTheme.typography.titleSmall)
                            Text("${profile.serverHost}:${profile.serverPort}", color = Color(0xFF9BAAB9))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { loadProfile(profile) }) { Text("Load") }
                                TextButton(onClick = {
                                    profileStore.deleteProfile(profile); profiles.remove(profile)
                                    if (validatedProfile == profile) { validatedProfile = null; isValid = false }
                                }) { Text("Delete") }
                            }
                        }
                    }
                }
            }
            item {
                Text("Nova VPN does not generate free mobile data or bypass carrier billing. An authorized VPN server and active internet connection are required.", color = Color(0xFF718397), style = MaterialTheme.typography.bodySmall)
                Text("NOVA VPN 0.4  •  WIREGUARD", color = Color(0xFF526477), style = MaterialTheme.typography.labelSmall)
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

private fun formatHandshakeAge(ageMillis: Long): String {
    val seconds = (ageMillis.coerceAtLeast(0L) / 1000L)
    return when {
        seconds < 10 -> "just now"
        seconds < 60 -> "${seconds}s ago"
        seconds < 3600 -> "${seconds / 60}m ago"
        else -> "${seconds / 3600}h ago"
    }
}
