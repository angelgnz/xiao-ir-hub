package com.xiaoir.hub.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.xiaoir.hub.data.model.IrSignal
import com.xiaoir.hub.data.model.RemoteSummary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LearnScreen(
  isLearning: Boolean,
  remainingMs: Long,
  captured: IrSignal?,
  remotes: List<RemoteSummary>,
  onStartLearn: () -> Unit,
  onStopLearn: () -> Unit,
  onTestSignal: (IrSignal) -> Unit,
  onSaveToRemote: (remoteId: String, label: String, signal: IrSignal) -> Unit
) {
  var showSaveDialog by remember { mutableStateOf(false) }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp)
  ) {
    Card(modifier = Modifier.fillMaxWidth()) {
      Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          Icon(Icons.Default.Sensors, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
          Column {
            Text("Receptor IR (D7 / GPIO20)", style = MaterialTheme.typography.titleMedium)
            Text(
              if (isLearning) {
                "Escuchando señales IR... (${((remainingMs + 999) / 1000).coerceAtLeast(1)}s)"
              } else {
                "Apunta un control físico al receptor IR del XIAO ESP32C3"
              },
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }

        if (isLearning) {
          LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          if (!isLearning) {
            Button(onClick = onStartLearn, modifier = Modifier.weight(1f)) {
              Text("Escuchar IR (15s)")
            }
          } else {
            OutlinedButton(onClick = onStopLearn, modifier = Modifier.weight(1f)) {
              Icon(Icons.Default.Stop, contentDescription = null)
              Text(" Detener")
            }
          }
        }
      }
    }

    if (captured != null) {
      Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Código capturado", style = MaterialTheme.typography.titleMedium)
          DetailLine("Modo", captured.mode)
          DetailLine("Protocolo", captured.protocol.ifBlank { "UNKNOWN" })
          DetailLine("Valor Hex", captured.value)
          DetailLine("Bits", captured.bits.toString())
          DetailLine("Pulsos RAW", "${captured.raw.size} muestras @ ${captured.khz} kHz")
          if (captured.acSummary.isNotBlank()) {
            DetailLine("AC", captured.acSummary)
          }

          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            OutlinedButton(
              onClick = { onTestSignal(captured) },
              modifier = Modifier.weight(1f)
            ) {
              Icon(Icons.Default.PlayArrow, contentDescription = null)
              Text(" Probar")
            }
            Button(
              onClick = { showSaveDialog = true },
              modifier = Modifier.weight(1f)
            ) {
              Text("Guardar en control")
            }
          }
        }
      }
    }
  }

  if (showSaveDialog && captured != null) {
    val nonAc = remotes.filter { it.type != "ac" }
    var selectedRemote by remember(nonAc) { mutableStateOf(nonAc.firstOrNull()) }
    var expanded by remember { mutableStateOf(false) }
    var buttonLabel by remember { mutableStateOf("") }

    AlertDialog(
      onDismissRequest = { showSaveDialog = false },
      title = { Text("Guardar botón IR") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          if (nonAc.isEmpty()) {
            Text("Primero crea un control de tipo TV, Audio, LED o Personalizado en la pestaña Controles.")
          } else {
            ExposedDropdownMenuBox(
              expanded = expanded,
              onExpandedChange = { expanded = !expanded }
            ) {
              OutlinedTextField(
                value = selectedRemote?.name.orEmpty(),
                onValueChange = {},
                readOnly = true,
                label = { Text("Control destino") },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                modifier = Modifier
                  .menuAnchor()
                  .fillMaxWidth()
              )
              ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                nonAc.forEach { rem ->
                  DropdownMenuItem(
                    text = { Text(rem.name) },
                    onClick = {
                      selectedRemote = rem
                      expanded = false
                    }
                  )
                }
              }
            }
            OutlinedTextField(
              value = buttonLabel,
              onValueChange = { buttonLabel = it },
              label = { Text("Nombre del botón") },
              placeholder = { Text("Ej. Power, Vol +, Entrada") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth()
            )
          }
        }
      },
      confirmButton = {
        if (nonAc.isNotEmpty()) {
          Button(
            onClick = {
              selectedRemote?.let { rem ->
                onSaveToRemote(rem.id, buttonLabel, captured)
              }
              showSaveDialog = false
            },
            enabled = selectedRemote != null && buttonLabel.isNotBlank()
          ) { Text("Guardar") }
        }
      },
      dismissButton = {
        TextButton(onClick = { showSaveDialog = false }) { Text("Cancelar") }
      }
    )
  }
}

@Composable
private fun DetailLine(label: String, value: String) {
  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
    Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(value, style = MaterialTheme.typography.bodyMedium)
  }
}
