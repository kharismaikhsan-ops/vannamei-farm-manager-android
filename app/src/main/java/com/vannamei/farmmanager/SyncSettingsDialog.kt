package com.vannamei.farmmanager

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun SyncSettingsDialog(
    context: Context,
    db: FarmDb,
    onDismiss: () -> Unit,
    onStatus: (String) -> Unit
) {
    val current = remember { SyncClient.config(context) }
    var endpoint by remember { mutableStateOf(current.endpoint) }
    var token by remember { mutableStateOf(current.token) }
    var status by remember { mutableStateOf("Belum ada pengiriman.") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sinkronisasi Google Sheets") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Masukkan URL Web App Google Apps Script dan token rahasia yang sama dengan Script Properties.")
                OutlinedTextField(
                    value = endpoint, onValueChange = { endpoint = it },
                    label = { Text("URL Web App (/exec)") }, modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = token, onValueChange = { token = it },
                    label = { Text("Token API") }, modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Text(status)
            }
        },
        confirmButton = {
            TextButton(
                enabled = endpoint.startsWith("https://") && token.isNotBlank(),
                onClick = {
                    SyncClient.saveConfig(context, endpoint, token)
                    status = "Konfigurasi disimpan. Mengirim data…"
                    onStatus(status)
                    SyncClient.sync(context, db) { result -> status = result; onStatus(result) }
                }
            ) { Text("Simpan & sinkronkan") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Tutup") } }
    )
}
