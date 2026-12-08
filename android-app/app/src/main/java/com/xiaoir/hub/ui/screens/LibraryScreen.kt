package com.xiaoir.hub.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.xiaoir.hub.data.model.LibraryPreset

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LibraryScreen(
  presets: List<LibraryPreset>,
  onImportPreset: (LibraryPreset) -> Unit
) {
  var query by remember { mutableStateOf("") }
  var selectedType by remember { mutableStateOf("all") }

  val categories = listOf(
    "all" to "Todos",
    "tv" to "TV",
    "ac" to "Minisplit / AC",
    "led" to "LED",
    "audio" to "Audio"
  )

  val filtered = remember(presets, query, selectedType) {
    val q = query.trim().lowercase()
    presets.filter { p ->
      (selectedType == "all" || p.type == selectedType) &&
        (q.isEmpty() || "${p.name} ${p.brand} ${p.description}".lowercase().contains(q))
    }
  }

  Column(modifier = Modifier.fillMaxSize()) {
    Column(
      modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
        placeholder = { Text("Buscar marca o equipo...") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
      )
      FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        categories.forEach { (key, label) ->
          FilterChip(
            selected = selectedType == key,
            onClick = { selectedType = key },
            label = { Text(label) }
          )
        }
      }
    }

    LazyColumn(
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
      modifier = Modifier.fillMaxSize()
    ) {
      items(filtered, key = { it.id }) { preset ->
        Card(modifier = Modifier.fillMaxWidth()) {
          Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
          ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Text(preset.name, style = MaterialTheme.typography.titleMedium)
              Text(
                text = preset.description.ifBlank { preset.brand },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
              Text(
                text = if (preset.type == "ac") {
                  "Protocolo IRac: ${preset.acProtocol}"
                } else {
                  "${preset.buttonCount} botones preconfigurados"
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
              )
            }
            Button(onClick = { onImportPreset(preset) }) {
              Icon(Icons.Default.Download, contentDescription = null)
              Text(" Añadir")
            }
          }
        }
      }
    }
  }
}
