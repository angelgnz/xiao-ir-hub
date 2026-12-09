package com.xiaoir.hub.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.xiaoir.hub.data.model.DeviceConfig
import com.xiaoir.hub.data.model.HubStatus

@Composable
fun SettingsScreen(
  status: HubStatus?,
  config: DeviceConfig,
  onSaveConfig: (DeviceConfig) -> Unit,
  onRediscoverHa: () -> Unit,
  onReboot: () -> Unit,
  onDisconnectHub: () -> Unit
) {
  var wifiSsid by remember(config) { mutableStateOf(config.wifiSsid) }
  var wifiPass by remember(config) { mutableStateOf("") }
  var hostname by remember(config) { mutableStateOf(config.hostname) }
  var irInverted by remember(config) { mutableStateOf(config.irTxInverted) }
  var mqttEnabled by remember(config) { mutableStateOf(config.mqttEnabled) }
  var haDiscovery by remember(config) { mutableStateOf(config.haDiscovery) }
  var mqttHost by remember(config) { mutableStateOf(config.mqttHost) }
  var mqttPort by remember(config) { mutableStateOf(config.mqttPort.toString()) }
  var mqttUser by remember(config) { mutableStateOf(config.mqttUser) }
  var mqttPass by remember(config) { mutableStateOf("") }
  var mqttPrefix by remember(config) { mutableStateOf(config.mqttPrefix) }
  var portalAuthEnabled by remember(config) { mutableStateOf(config.portalAuthEnabled) }
  var portalPassword by remember(config) { mutableStateOf("") }
  var apPassword by remember(config) { mutableStateOf("") }
  var clearApPass by remember(config) { mutableStateOf(false) }
  var keepApEnabled by remember(config) { mutableStateOf(config.keepApEnabled) }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    if (status != null) {
      Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text("Estado del XIAO ESP32C3", style = MaterialTheme.typography.titleMedium)
          Text("IP: ${status.ip} (${status.hostname}.local)", style = MaterialTheme.typography.bodySmall)
          Text("Pines: RX ${status.irRxLabel} · TX ${status.irTxLabel}", style = MaterialTheme.typography.bodySmall)
          Text(
            "MQTT / Home Assistant: ${if (status.mqttConnected) "Conectado" else if (status.mqttEnabled) "Desconectado" else "Deshabilitado"}",
            style = MaterialTheme.typography.bodySmall
          )
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
            OutlinedButton(onClick = onDisconnectHub, modifier = Modifier.weight(1f)) {
              Text("Cambiar de Hub")
            }
            OutlinedButton(onClick = onRediscoverHa, modifier = Modifier.weight(1f)) {
              Text("Republicar HA")
            }
          }
        }
      }
    }

    Card(modifier = Modifier.fillMaxWidth()) {
      Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Red WiFi y Hardware IR", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
          value = wifiSsid,
          onValueChange = { wifiSsid = it },
          label = { Text("SSID WiFi") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
          value = wifiPass,
          onValueChange = { wifiPass = it },
          label = { Text(if (config.wifiPassSet) "Contraseña WiFi (guardada)" else "Contraseña WiFi") },
          visualTransformation = PasswordVisualTransformation(),
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
          value = hostname,
          onValueChange = { hostname = it },
          label = { Text("Hostname mDNS (.local)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("Modo dual (mantener AP XIAO-IR-Setup activo)", style = MaterialTheme.typography.bodyMedium)
            Text("Mantiene 192.168.4.1 disponible junto al WiFi local", style = MaterialTheme.typography.bodySmall)
          }
          Switch(checked = keepApEnabled, onCheckedChange = { keepApEnabled = it })
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("Emisor IR invertido (activo en BAJO)", style = MaterialTheme.typography.bodyMedium)
            Text("Activar solo para módulos PNP o invertidos", style = MaterialTheme.typography.bodySmall)
          }
          Switch(checked = irInverted, onCheckedChange = { irInverted = it })
        }

        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

        Text("Home Assistant (MQTT Auto-Discovery)", style = MaterialTheme.typography.titleMedium)
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text("Habilitar MQTT", style = MaterialTheme.typography.bodyMedium)
          Switch(checked = mqttEnabled, onCheckedChange = { mqttEnabled = it })
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text("Auto-Discovery en Home Assistant", style = MaterialTheme.typography.bodyMedium)
          Switch(checked = haDiscovery, onCheckedChange = { haDiscovery = it })
        }
        OutlinedTextField(
          value = mqttHost,
          onValueChange = { mqttHost = it },
          label = { Text("Host Broker MQTT") },
          placeholder = { Text("192.168.1.50") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
          value = mqttPort,
          onValueChange = { mqttPort = it },
          label = { Text("Puerto MQTT") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
          value = mqttUser,
          onValueChange = { mqttUser = it },
          label = { Text("Usuario MQTT") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
          value = mqttPass,
          onValueChange = { mqttPass = it },
          label = { Text(if (config.mqttPassSet) "Contraseña MQTT (guardada)" else "Contraseña MQTT") },
          visualTransformation = PasswordVisualTransformation(),
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
          value = mqttPrefix,
          onValueChange = { mqttPrefix = it },
          label = { Text("Prefijo de topics") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )

        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

        Text("Seguridad del Portal y AP", style = MaterialTheme.typography.titleMedium)
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("Proteger portal web, API y OTA", style = MaterialTheme.typography.bodyMedium)
            Text("Pide contraseña al entrar (desactivada al inicio)", style = MaterialTheme.typography.bodySmall)
          }
          Switch(checked = portalAuthEnabled, onCheckedChange = { portalAuthEnabled = it })
        }
        OutlinedTextField(
          value = portalPassword,
          onValueChange = { portalPassword = it },
          label = {
            Text(
              if (config.portalPasswordSet) {
                "Contraseña del portal (guardada)"
              } else {
                "Contraseña del portal"
              }
            )
          },
          visualTransformation = PasswordVisualTransformation(),
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
          value = apPassword,
          onValueChange = {
            apPassword = it
            if (it.isNotBlank()) clearApPass = false
          },
          label = {
            Text(
              if (config.apPasswordSet) {
                "Contraseña AP XIAO-IR-Setup (guardada)"
              } else {
                "Contraseña AP XIAO-IR-Setup (mín. 8 chars)"
              }
            )
          },
          visualTransformation = PasswordVisualTransformation(),
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )
        if (config.apPasswordSet) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Text("Quitar contraseña del AP (dejar abierto)", style = MaterialTheme.typography.bodyMedium)
            Switch(
              checked = clearApPass,
              onCheckedChange = {
                clearApPass = it
                if (it) apPassword = ""
              }
            )
          }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
          Button(
            onClick = {
              onSaveConfig(
                DeviceConfig(
                  wifiSsid = wifiSsid.trim(),
                  wifiPass = wifiPass,
                  hostname = hostname.trim().ifBlank { "xiao-ir" },
                  mqttEnabled = mqttEnabled,
                  mqttHost = mqttHost.trim(),
                  mqttPort = mqttPort.toIntOrNull() ?: 1883,
                  mqttUser = mqttUser.trim(),
                  mqttPass = mqttPass,
                  mqttPrefix = mqttPrefix.trim().ifBlank { "xiao_ir" },
                  haDiscovery = haDiscovery,
                  irTxInverted = irInverted,
                  portalAuthEnabled = portalAuthEnabled,
                  portalPassword = portalPassword,
                  apPassword = apPassword,
                  clearApPass = clearApPass,
                  keepApEnabled = keepApEnabled
                )
              )
            },
            modifier = Modifier.weight(1f)
          ) {
            Text("Guardar")
          }
          OutlinedButton(onClick = onReboot) {
            Text("Reiniciar ESP32")
          }
        }
      }
    }
  }
}
