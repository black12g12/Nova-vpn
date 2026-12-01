package com.novavpn

import android.app.Activity
import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    private val vpnPermission = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            startService(Intent(this, NovaVpnService::class.java))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                NovaVpnHome(
                    onConnect = {
                        val intent = VpnService.prepare(this)
                        if (intent == null) {
                            startService(Intent(this, NovaVpnService::class.java))
                        } else {
                            vpnPermission.launch(intent)
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun NovaVpnHome(onConnect: () -> Unit) {
    var selectedNetwork by remember { mutableStateOf("Ethio telecom") }
    var status by remember { mutableStateOf("Not connected") }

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
                Text("Your connection workspace", style = MaterialTheme.typography.bodyMedium)
            }
            item {
                Card(shape = RoundedCornerShape(24.dp)) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(status, style = MaterialTheme.typography.titleLarge)
                        Text("VPN tunnel setup is not configured yet.")
                        Button(
                            onClick = {
                                status = "Permission requested"
                                onConnect()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Set up VPN")
                        }
                    }
                }
            }
            item {
                Text("Network profile", style = MaterialTheme.typography.titleMedium)
                listOf("Ethio telecom", "Other network").forEach { network ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(
                            selected = selectedNetwork == network,
                            onClick = { selectedNetwork = network }
                        )
                        Text(network)
                    }
                }
            }
            item {
                Text("Configuration tools", style = MaterialTheme.typography.titleMedium)
                Card(shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Profile validator", style = MaterialTheme.typography.titleSmall)
                        Text("Next: validate an authorized server profile before connecting.")
                        OutlinedButton(onClick = { status = "No server profile added" }) {
                            Text("Check profiles")
                        }
                    }
                }
            }
            item {
                Text(
                    "A VPN needs a reachable server and an internet connection. Nova VPN does not generate free mobile data or bypass carrier billing.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}
