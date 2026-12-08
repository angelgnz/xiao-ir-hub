package com.xiaoir.hub.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ElevatedButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import com.xiaoir.hub.data.model.IrSignal
import com.xiaoir.hub.data.model.Remote
import com.xiaoir.hub.data.model.RemoteButton

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RemoteControlScreen(
  remote: Remote,
  isLearning: Boolean,
  capturedSignal: IrSignal?,
  onBack: () -> Unit,
  onSendButton: (RemoteButton) -> Unit,
  onRenameButton: (buttonId: String, newLabel: String) -> Unit,
  onDeleteButton: (buttonId: String) -> Unit,
  onDeleteRemote: () -> Unit,
  onStartQuickLearn: () -> Unit,
  onStopQuickLearn: () -> Unit,
  onSaveLearnedButton: (label: String, signal: IrSignal) -> Unit
) {
  val haptic = LocalHapticFeedback.current
  var editMode by remember { mutableStateOf(false) }
  var showDeleteRemoteConfirm by remember { mutableStateOf(false) }
  var editingButton by remember { mutableStateOf<RemoteButton?>(null) }
  var showQuickLearnDialog by remember { mutableStateOf(false) }

  Scaffold(
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text(remote.name, maxLines = 1)
            Text(
              "${remote.type.uppercase()} ${if (remote.brand.isNotBlank()) "· ${remote.brand}" else ""}",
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
          IconButton(onClick = { editMode = !editMode }) {
            Icon(
              Icons.Default.Edit,
              contentDescription = "Modo edición",
              tint = if (editMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            )
          }
          IconButton(onClick = { showDeleteRemoteConfirm = true }) {
            Icon(Icons.Default.Delete, contentDescription = "Eliminar control")
          }
        }
      )
    },
    floatingActionButton = {
      FloatingActionButton(
        onClick = {
          showQuickLearnDialog = true
          onStartQuickLearn()
        }
      ) {
        Icon(Icons.Default.Add, contentDescription = "Aprender nuevo botón")
      }
    }
  ) { innerPadding ->
    if (remote.buttons.isEmpty()) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding)
          .padding(24.dp),
        contentAlignment = Alignment.Center
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Text("Este control aún no tiene botones", style = MaterialTheme.typography.titleMedium)
          Button(
            onClick = {
              showQuickLearnDialog = true
              onStartQuickLearn()
            }
          ) {
            Text("Añadir botón aprendiendo IR")
          }
        }
      }
    } else {
      LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 112.dp),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding)
      ) {
        items(remote.buttons, key = { it.id }) { btn ->
          if (editMode) {
            Card(modifier = Modifier.fillMaxWidth()) {
              Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
              ) {
                Text(btn.label, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                Text(btn.signal.summaryText(), style = MaterialTheme.typography.bodySmall, maxLines = 1)
                Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                  IconButton(onClick = { editingButton = btn }) {
                    Icon(Icons.Default.Edit, contentDescription = "Renombrar")
                  }
                  IconButton(onClick = { onDeleteButton(btn.id) }) {
                    Icon(Icons.Default.Delete, contentDescription = "Eliminar")
                  }
                }
              }
            }
          } else {
            ElevatedButton(
              onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onSendButton(btn)
              },
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
            ) {
              Text(btn.label, maxLines = 2)
            }
          }
        }
      }
    }
  }

  editingButton?.let { btn ->
    var newLabel by remember(btn.id) { mutableStateOf(btn.label) }
    AlertDialog(
      onDismissRequest = { editingButton = null },
      title = { Text("Renombrar botón") },
      text = {
        OutlinedTextField(
          value = newLabel,
          onValueChange = { newLabel = it },
          label = { Text("Etiqueta") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )
      },
      confirmButton = {
        Button(
          onClick = {
            onRenameButton(btn.id, newLabel)
            editingButton = null
          },
          enabled = newLabel.isNotBlank()
        ) { Text("Guardar") }
      },
      dismissButton = {
        TextButton(onClick = { editingButton = null }) { Text("Cancelar") }
      }
    )
  }

  if (showQuickLearnDialog) {
    var btnLabel by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = {
        onStopQuickLearn()
        showQuickLearnDialog = false
      },
      title = { Text("Aprender botón IR") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            text = when {
              capturedSignal != null -> "Señal capturada: ${capturedSignal.summaryText()}"
              isLearning -> "Apunta tu control físico al receptor IR (D7 / GPIO20) y presiona la tecla..."
              else -> "Tiempo agotado. Toca Reintentar o cancela."
            },
            style = MaterialTheme.typography.bodyMedium
          )
          OutlinedTextField(
            value = btnLabel,
            onValueChange = { btnLabel = it },
            label = { Text("Nombre del botón") },
            placeholder = { Text("Ej. Power, Vol +, HDMI 1") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
        }
      },
      confirmButton = {
        if (capturedSignal != null) {
          Button(
            onClick = {
              onSaveLearnedButton(btnLabel, capturedSignal)
              showQuickLearnDialog = false
            },
            enabled = btnLabel.isNotBlank()
          ) { Text("Guardar") }
        } else {
          Button(
            onClick = onStartQuickLearn,
            enabled = !isLearning
          ) { Text("Reintentar") }
        }
      },
      dismissButton = {
        TextButton(
          onClick = {
            onStopQuickLearn()
            showQuickLearnDialog = false
          }
        ) { Text("Cancelar") }
      }
    )
  }

  if (showDeleteRemoteConfirm) {
    AlertDialog(
      onDismissRequest = { showDeleteRemoteConfirm = false },
      title = { Text("Eliminar control") },
      text = { Text("¿Eliminar '${remote.name}' y quitar sus entidades de Home Assistant?") },
      confirmButton = {
        Button(
          onClick = {
            showDeleteRemoteConfirm = false
            onDeleteRemote()
          }
        ) { Text("Eliminar") }
      },
      dismissButton = {
        TextButton(onClick = { showDeleteRemoteConfirm = false }) { Text("Cancelar") }
      }
    )
  }
}
