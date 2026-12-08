package com.xiaoir.hub.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SettingsRemote
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.xiaoir.hub.ui.viewmodel.HubUiState

@Composable
fun HubConnectScreen(
  state: HubUiState,
  onStartScan: () -> Unit,
  onStopScan: () -> Unit,
  onConnect: (String) -> Unit
) {
  var manualHost by remember { mutableStateOf("xiao-ir.local") }

  DisposableEffect(Unit) {
    onStartScan()
    onDispose { onStopScan() }
  }

  LazyColumn(
    modifier = Modifier
      .fillMaxSize()
      .padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    item {
      Column {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          Icon(
            Icons.Default.SettingsRemote,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(32.dp)
          )
          Column {
            Text("XIAO IR Hub", style = MaterialTheme.typography.headlineSmall)
            Text(
              "Seeed Studio XIAO ESP32C3 · RX D7 / TX D10",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }
      }
    }

    item {
      Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text("Conexión directa", style = MaterialTheme.typography.titleMedium)
          OutlinedTextField(
            value = manualHost,
            onValueChange = { manualHost = it },
            label = { Text("IP o hostname (.local)") },
            placeholder = { Text("192.168.1.100 o 192.168.4.1") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
              onClick = { onConnect(manualHost) },
              enabled = !state.connecting && manualHost.isNotBlank(),
              modifier = Modifier.weight(1f)
            ) {
              if (state.connecting) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
              } else {
                Text("Conectar")
              }
            }
            OutlinedButton(
              onClick = { onConnect("192.168.4.1") },
              enabled = !state.connecting
            ) {
              Text("Modo AP")
            }
          }
        }
      }
    }

    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text("Dispositivos en red (mDNS)", style = MaterialTheme.typography.titleMedium)
        IconButton(onClick = onStartScan) {
          Icon(Icons.Default.Refresh, contentDescription = "Reescanear")
        }
      }
    }

    if (state.discoveredHubs.isEmpty()) {
      item {
        Card(modifier = Modifier.fillMaxWidth()) {
          Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
          ) {
            if (state.scanningMdns) {
              CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            }
            Text(
              "Buscando servicio _xiao-ir._tcp en tu WiFi...",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }
      }
    } else {
      items(state.discoveredHubs, key = { it.baseUrl }) { hub ->
        Card(
          modifier = Modifier
            .fillMaxWidth()
            .clickable { onConnect(hub.baseUrl) }
        ) {
          Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
          ) {
            Icon(Icons.Default.Dns, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column(modifier = Modifier.weight(1f)) {
              Text(hub.name, style = MaterialTheme.typography.titleSmall)
              Text("${hub.host}:${hub.port}", style = MaterialTheme.typography.bodySmall)
            }
            Text("Conectar", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
          }
        }
      }
    }

    if (state.recentHubs.isNotEmpty()) {
      item {
        Spacer(Modifier.height(4.dp))
        Text("Recientes", style = MaterialTheme.typography.titleMedium)
      }
      items(state.recentHubs, key = { "recent_${it.baseUrl}" }) { hub ->
        Card(
          modifier = Modifier
            .fillMaxWidth()
            .clickable { onConnect(hub.baseUrl) }
        ) {
          Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
          ) {
            Icon(Icons.Default.History, contentDescription = null)
            Column(modifier = Modifier.weight(1f)) {
              Text(hub.name, style = MaterialTheme.typography.titleSmall)
              Text(hub.baseUrl, style = MaterialTheme.typography.bodySmall)
            }
          }
        }
      }
    }
  }
}
