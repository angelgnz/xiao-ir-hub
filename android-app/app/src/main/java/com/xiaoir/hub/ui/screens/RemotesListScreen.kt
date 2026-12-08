package com.xiaoir.hub.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.SettingsRemote
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import com.xiaoir.hub.data.model.RemoteSummary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RemotesListScreen(
  remotes: List<RemoteSummary>,
  onOpenRemote: (RemoteSummary) -> Unit,
  onCreateRemote: (name: String, type: String, brand: String, acProtocol: String) -> Unit,
  onOpenLibrary: () -> Unit
) {
  var showCreateDialog by remember { mutableStateOf(false) }

  Scaffold(
    floatingActionButton = {
      FloatingActionButton(onClick = { showCreateDialog = true }) {
        Icon(Icons.Default.Add, contentDescription = "Nuevo control")
      }
    }
  ) { innerPadding ->
    if (remotes.isEmpty()) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding)
          .padding(24.dp),
        contentAlignment = Alignment.Center
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          Icon(
            Icons.Default.SettingsRemote,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary
          )
          Text("No hay controles todavía", style = MaterialTheme.typography.titleMedium)
          Text(
            "Importa un control desde la librería integrada o crea uno nuevo para aprender tus botones IR.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onOpenLibrary) { Text("Ir a Librería") }
            OutlinedButton(onClick = { showCreateDialog = true }) { Text("Crear nuevo") }
          }
        }
      }
    } else {
      LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 156.dp),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding)
      ) {
        items(remotes, key = { it.id }) { rem ->
          Card(
            modifier = Modifier
              .fillMaxWidth()
              .clickable { onOpenRemote(rem) }
          ) {
            Column(modifier = Modifier.padding(14.dp)) {
              Icon(
                imageVector = when (rem.type) {
                  "tv" -> Icons.Default.Tv
                  "audio" -> Icons.Default.Speaker
                  "led" -> Icons.Default.Lightbulb
                  "ac" -> Icons.Default.AcUnit
                  else -> Icons.Default.SettingsRemote
                },
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
              )
              Spacer(Modifier.height(10.dp))
              Text(rem.name, style = MaterialTheme.typography.titleMedium, maxLines = 1)
              Text(
                text = if (rem.type == "ac") {
                  "AC · ${rem.acProtocol}"
                } else {
                  listOfNotNull(rem.brand.takeIf { it.isNotBlank() }, "${rem.buttonCount} botones").joinToString(" · ")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
          }
        }
      }
    }
  }

  if (showCreateDialog) {
    CreateRemoteDialog(
      onDismiss = { showCreateDialog = false },
      onCreate = { name, type, brand, acProto ->
        showCreateDialog = false
        onCreateRemote(name, type, brand, acProto)
      }
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreateRemoteDialog(
  onDismiss: () -> Unit,
  onCreate: (name: String, type: String, brand: String, acProtocol: String) -> Unit
) {
  val types = listOf(
    "tv" to "TV",
    "audio" to "Audio / Barra",
    "led" to "Tira LED",
    "ac" to "Aire Acondicionado",
    "custom" to "Personalizado"
  )
  val acProtos = listOf("MIDEA", "DAIKIN", "LG", "SAMSUNG_AC", "GREE", "COOLIX", "MITSUBISHI_AC")

  var name by remember { mutableStateOf("") }
  var brand by remember { mutableStateOf("") }
  var selectedType by remember { mutableStateOf(types.first()) }
  var typeMenuExpanded by remember { mutableStateOf(false) }
  var selectedAcProto by remember { mutableStateOf(acProtos.first()) }
  var acMenuExpanded by remember { mutableStateOf(false) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Nuevo Control") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("Nombre") },
          placeholder = { Text("Ej. TV Sala") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )
        ExposedDropdownMenuBox(
          expanded = typeMenuExpanded,
          onExpandedChange = { typeMenuExpanded = !typeMenuExpanded }
        ) {
          OutlinedTextField(
            value = selectedType.second,
            onValueChange = {},
            readOnly = true,
            label = { Text("Tipo") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = typeMenuExpanded) },
            modifier = Modifier
              .menuAnchor()
              .fillMaxWidth()
          )
          ExposedDropdownMenu(
            expanded = typeMenuExpanded,
            onDismissRequest = { typeMenuExpanded = false }
          ) {
            types.forEach { t ->
              DropdownMenuItem(
                text = { Text(t.second) },
                onClick = {
                  selectedType = t
                  typeMenuExpanded = false
                }
              )
            }
          }
        }
        OutlinedTextField(
          value = brand,
          onValueChange = { brand = it },
          label = { Text("Marca (opcional)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )
        if (selectedType.first == "ac") {
          ExposedDropdownMenuBox(
            expanded = acMenuExpanded,
            onExpandedChange = { acMenuExpanded = !acMenuExpanded }
          ) {
            OutlinedTextField(
              value = selectedAcProto,
              onValueChange = {},
              readOnly = true,
              label = { Text("Protocolo AC") },
              trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = acMenuExpanded) },
              modifier = Modifier
                .menuAnchor()
                .fillMaxWidth()
            )
            ExposedDropdownMenu(
              expanded = acMenuExpanded,
              onDismissRequest = { acMenuExpanded = false }
            ) {
              acProtos.forEach { proto ->
                DropdownMenuItem(
                  text = { Text(proto) },
                  onClick = {
                    selectedAcProto = proto
                    acMenuExpanded = false
                  }
                )
              }
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { onCreate(name, selectedType.first, brand, selectedAcProto) },
        enabled = name.isNotBlank()
      ) {
        Text("Crear")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancelar") }
    }
  )
}
