package com.razyntha.creepass.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.razyntha.creepass.AppViewModel
import com.razyntha.creepass.BuildConfig
import com.razyntha.creepass.ui.components.PasswordField

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SecuritySettingsScreen(
    viewModel: AppViewModel,
    onBack: () -> Unit,
    onChangePassword: () -> Unit
) {
    var autoLock by remember { mutableLongStateOf(viewModel.autoLockMillis) }
    var clipboard by remember { mutableLongStateOf(viewModel.clipboardMillis) }
    var iterations by remember { mutableIntStateOf(viewModel.configuredIterations) }
    var autoMenu by remember { mutableStateOf(false) }
    var clipboardMenu by remember { mutableStateOf(false) }
    var iterationMenu by remember { mutableStateOf(false) }

    val autoOptions = listOf(30_000L to "30 detik", 60_000L to "1 menit", 300_000L to "5 menit", 900_000L to "15 menit", -1L to "Tidak pernah")
    val clipboardOptions = listOf(15_000L to "15 detik", 30_000L to "30 detik", 60_000L to "1 menit", -1L to "Nonaktif")
    val iterationOptions = listOf(600_000, 800_000, 1_000_000, 1_500_000, 2_000_000)

    Scaffold(
        topBar = { TopAppBar(title = { Text("Pengaturan Keamanan") }, navigationIcon = { TextButton(onClick = onBack) { Text("Kembali") } }) }
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SettingCard("Auto-lock", autoOptions.firstOrNull { it.first == autoLock }?.second ?: "1 menit") {
                    autoMenu = true
                }
                DropdownMenu(expanded = autoMenu, onDismissRequest = { autoMenu = false }) {
                    autoOptions.forEach { (value, label) ->
                        DropdownMenuItem(text = { Text(label) }, onClick = {
                            autoLock = value
                            autoMenu = false
                            viewModel.setAutoLock(value)
                        })
                    }
                }
            }
            item {
                SettingCard("Clipboard auto-clear", clipboardOptions.firstOrNull { it.first == clipboard }?.second ?: "30 detik") { clipboardMenu = true }
                DropdownMenu(expanded = clipboardMenu, onDismissRequest = { clipboardMenu = false }) {
                    clipboardOptions.forEach { (value, label) ->
                        DropdownMenuItem(text = { Text(label) }, onClick = {
                            clipboard = value
                            clipboardMenu = false
                            viewModel.setClipboardTimeout(value)
                        })
                    }
                }
            }
            item {
                SettingCard("PBKDF2 untuk vault baru", "${iterations / 1000}k iterasi") { iterationMenu = true }
                DropdownMenu(expanded = iterationMenu, onDismissRequest = { iterationMenu = false }) {
                    iterationOptions.forEach { value ->
                        DropdownMenuItem(text = { Text("${value / 1000}k") }, onClick = {
                            iterations = value
                            iterationMenu = false
                            viewModel.setIterations(value)
                        })
                    }
                }
            }
            item {
                OutlinedButton(onClick = onChangePassword, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Icon(Icons.Default.Key, null)
                    Text(" Ganti Master Password")
                }
            }
            item {
                Text(
                    "Screen capture diblokir di seluruh aplikasi. Vault dikunci langsung saat layar perangkat dimatikan.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SettingCard(title: String, value: String, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Security, null, tint = MaterialTheme.colorScheme.secondary)
            Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                Text(title)
                Text(value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("Ubah", color = MaterialTheme.colorScheme.primary)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupScreen(viewModel: AppViewModel, onBack: () -> Unit) {
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let(viewModel::exportVault)
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let { viewModel.importVault(it) }
    }
    Scaffold(
        topBar = { TopAppBar(title = { Text("Backup & Import") }, navigationIcon = { TextButton(onClick = onBack) { Text("Kembali") } }) }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp)) {
                    Icon(Icons.Default.Backup, null, tint = MaterialTheme.colorScheme.secondary)
                    Spacer(Modifier.height(10.dp))
                    Text("Export Backup", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Menyalin database terenkripsi tanpa modifikasi bersama file metadata sidecar.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(14.dp))
                    Button(onClick = { exportLauncher.launch(null) }, modifier = Modifier.fillMaxWidth()) { Text("Pilih Folder Tujuan") }
                }
            }
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp)) {
                    Icon(Icons.Default.FileOpen, null, tint = MaterialTheme.colorScheme.secondary)
                    Spacer(Modifier.height(10.dp))
                    Text("Import Vault", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Pilih folder yang berisi pasangan nama.crp dan nama.crp.meta.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(14.dp))
                    OutlinedButton(onClick = { importLauncher.launch(null) }, modifier = Modifier.fillMaxWidth()) { Text("Pilih Folder Vault") }
                }
            }
            Text(
                "Tidak ada cloud sync, email, atau share sheet. Backup dilakukan manual untuk menjaga kontrol penuh atas data.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChangePasswordScreen(viewModel: AppViewModel, onBack: () -> Unit, onChanged: () -> Unit) {
    var old by remember { mutableStateOf("") }
    var new by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var keyfileDigest by remember { mutableStateOf<ByteArray?>(null) }
    var keyfileName by remember { mutableStateOf<String?>(null) }
    var iterations by remember { mutableIntStateOf(viewModel.configuredIterations) }
    var iterationMenu by remember { mutableStateOf(false) }
    val keyfileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            viewModel.hashKeyfile(it) { digest ->
                keyfileDigest = digest
                keyfileName = if (digest != null) it.lastPathSegment?.substringAfterLast('/') ?: "Keyfile dipilih" else null
            }
        }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Ganti Master Password") }, navigationIcon = { TextButton(onClick = onBack) { Text("Kembali") } }) }
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            PasswordField(old, { old = it }, "Password lama")
            PasswordField(new, { new = it }, "Password baru")
            PasswordField(
                confirmation,
                { confirmation = it },
                "Konfirmasi password baru",
                error = confirmation.isNotEmpty() && confirmation != new,
                supportingText = if (confirmation.isNotEmpty() && confirmation != new) "Password tidak sama" else null
            )
            OutlinedButton(onClick = { keyfileLauncher.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Key, null)
                Text(if (keyfileName == null) " Pilih Keyfile jika vault menggunakannya" else " $keyfileName")
            }
            Card(onClick = { iterationMenu = true }, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(16.dp)) {
                    Text("Iterasi baru", modifier = Modifier.weight(1f))
                    Text("${iterations / 1000}k", color = MaterialTheme.colorScheme.primary)
                }
            }
            DropdownMenu(expanded = iterationMenu, onDismissRequest = { iterationMenu = false }) {
                listOf(600_000, 800_000, 1_000_000, 1_500_000, 2_000_000).forEach { value ->
                    DropdownMenuItem(text = { Text("${value / 1000}k") }, onClick = { iterations = value; iterationMenu = false })
                }
            }
            Spacer(Modifier.height(4.dp))
            Button(
                enabled = old.isNotEmpty() && new.isNotEmpty() && new == confirmation,
                onClick = {
                    viewModel.changePassword(old, new, confirmation, keyfileDigest, iterations, onChanged)
                    old = ""; new = ""; confirmation = ""
                    keyfileDigest?.fill(0); keyfileDigest = null
                },
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) { Text("Ganti Password & Rekey Vault") }
            Text(
                "Proses membuat salinan pemulihan lokal. Jika rekey gagal, vault dikembalikan agar tetap dapat dibuka dengan password lama.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(onBack: () -> Unit) {
    Scaffold(
        topBar = { TopAppBar(title = { Text("Tentang CreePass") }, navigationIcon = { TextButton(onClick = onBack) { Text("Kembali") } }) }
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(Icons.Default.Info, null, tint = MaterialTheme.colorScheme.secondary)
            Spacer(Modifier.height(14.dp))
            Text("CreePass", style = MaterialTheme.typography.titleLarge)
            Text("Versi ${BuildConfig.VERSION_NAME}", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(24.dp))
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Stack", style = MaterialTheme.typography.titleMedium)
                    Text("Jetpack Compose + Material 3")
                    Text("Room 2.8.4")
                    Text("SQLCipher for Android 4.16.0")
                    Text("PBKDF2WithHmacSHA256 ≥600.000 iterasi")
                    Text("Android 11+ (API 30)")
                }
            }
            Spacer(Modifier.height(16.dp))
            Text(
                "Offline-only • tanpa akun • tanpa cloud sync • tanpa password recovery",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
