package com.xiaoir.hub.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.xiaoir.hub.data.model.AcState
import com.xiaoir.hub.data.model.Remote
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AcRemoteScreen(
  remote: Remote,
  onBack: () -> Unit,
  onSendAc: (AcState) -> Unit,
  onDeleteRemote: () -> Unit
) {
  val haptic = LocalHapticFeedback.current
  val ac = remote.acState
  var showDeleteConfirm by remember { mutableStateOf(false) }

  val modes = listOf(
    "cool" to "Frío",
    "heat" to "Calor",
    "auto" to "Auto",
    "dry" to "Dry",
    "fan_only" to "Ventilador"
  )
  val fans = listOf(
    "auto" to "Auto",
    "low" to "Bajo",
    "medium" to "Medio",
    "high" to "Alto"
  )

  fun emit(next: AcState) {
    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    onSendAc(next)
  }

  Scaffold(
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text(remote.name, maxLines = 1)
            Text(
              "AC · ${remote.acProtocol}",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        },
        navigationIcon = {
          IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
          }
        },
        actions = {
          IconButton(onClick = { showDeleteConfirm = true }) {
            Icon(Icons.Default.Delete, contentDescription = "Eliminar")
          }
        }
      )
    }
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .verticalScroll(rememberScrollState())
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
      Card(modifier = Modifier.fillMaxWidth()) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(20.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          Text(
            text = "${ac.temp.roundToInt()} °C",
            style = MaterialTheme.typography.displayLarge
          )
          Text(
            text = if (ac.power) "Encendido · ${ac.mode} · Fan ${ac.fan}" else "Apagado",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )

          Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            FilledTonalButton(
              onClick = {
                val nextTemp = (ac.temp - 1f).coerceAtLeast(16f)
                emit(ac.copy(power = true, mode = if (ac.mode == "off") "cool" else ac.mode, temp = nextTemp))
              }
            ) {
              Icon(Icons.Default.Remove, contentDescription = "Bajar temperatura")
            }

            Button(
              onClick = {
                val nextPower = !ac.power
                val nextMode = if (nextPower && ac.mode == "off") "cool" else if (!nextPower) "off" else ac.mode
                emit(ac.copy(power = nextPower, mode = nextMode))
              }
            ) {
              Icon(Icons.Default.PowerSettingsNew, contentDescription = null)
              Text(if (ac.power) " Apagar" else " Encender")
            }

            FilledTonalButton(
              onClick = {
                val nextTemp = (ac.temp + 1f).coerceAtMost(30f)
                emit(ac.copy(power = true, mode = if (ac.mode == "off") "cool" else ac.mode, temp = nextTemp))
              }
            ) {
              Icon(Icons.Default.Add, contentDescription = "Subir temperatura")
            }
          }
        }
      }

      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Modo", style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          modes.forEach { (key, label) ->
            FilterChip(
              selected = ac.power && ac.mode == key,
              onClick = { emit(ac.copy(power = true, mode = key)) },
              label = { Text(label) }
            )
          }
        }
      }

      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Velocidad de ventilador", style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          fans.forEach { (key, label) ->
            FilterChip(
              selected = ac.fan == key,
              onClick = { emit(ac.copy(power = true, mode = if (ac.mode == "off") "cool" else ac.mode, fan = key)) },
              label = { Text(label) }
            )
          }
        }
      }

      Card(modifier = Modifier.fillMaxWidth()) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Column {
            Text("Oscilación (Swing vertical)", style = MaterialTheme.typography.titleSmall)
            Text("Activa o detiene el movimiento de aletas", style = MaterialTheme.typography.bodySmall)
          }
          Switch(
            checked = ac.swingV,
            onCheckedChange = { checked ->
              emit(ac.copy(power = true, mode = if (ac.mode == "off") "cool" else ac.mode, swingV = checked))
            }
          )
        }
      }
    }
  }

  if (showDeleteConfirm) {
    AlertDialog(
      onDismissRequest = { showDeleteConfirm = false },
      title = { Text("Eliminar aire acondicionado") },
      text = { Text("¿Eliminar '${remote.name}'?") },
      confirmButton = {
        Button(onClick = {
          showDeleteConfirm = false
          onDeleteRemote()
        }) { Text("Eliminar") }
      },
      dismissButton = {
        TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancelar") }
      }
    )
  }
}
