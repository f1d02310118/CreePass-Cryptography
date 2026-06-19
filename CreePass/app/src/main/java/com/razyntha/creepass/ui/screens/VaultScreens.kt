package com.razyntha.creepass.ui.screens

import android.net.Uri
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.razyntha.creepass.AppViewModel
import com.razyntha.creepass.core.crypto.PasswordGenerator
import com.razyntha.creepass.data.vault.VaultRecord
import com.razyntha.creepass.ui.components.EmptyState
import com.razyntha.creepass.ui.components.PasswordField
import com.razyntha.creepass.ui.components.PasswordStrengthIndicator
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultListScreen(
    vaults: List<VaultRecord>,
    viewModel: AppViewModel,
    onCreate: () -> Unit,
    onUnlock: (String) -> Unit
) {
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let { viewModel.importVault(it) }
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("CreePass", style = MaterialTheme.typography.titleLarge)
                        Text("Vault lokal terenkripsi", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                actions = {
                    IconButton(onClick = { importLauncher.launch(null) }) {
                        Icon(Icons.Default.UploadFile, contentDescription = "Impor vault")
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onCreate,
                icon = { Icon(Icons.Default.Add, null) },
                text = { Text("Buat Vault") }
            )
        }
    ) { padding ->
        if (vaults.isEmpty()) {
            EmptyState(
                title = "Belum ada vault",
                message = "Buat vault pertama untuk menyimpan kredensial secara offline.",
                actionLabel = "Buat Vault Pertama",
                onAction = onCreate,
                modifier = Modifier.padding(padding)
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(vaults, key = { it.id }) { record ->
                    Card(onClick = { onUnlock(record.id) }, modifier = Modifier.fillMaxWidth()) {
                        Row(
                            Modifier.fillMaxWidth().padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Lock, null, tint = MaterialTheme.colorScheme.secondary)
                            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                                Text(record.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    java.io.File(record.dbPath).name,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(
                                    "Terakhir dibuka: ${DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(record.lastOpened))}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { viewModel.removeRecent(record.id) }) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Hapus dari recent")
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(72.dp)) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateVaultScreen(
    viewModel: AppViewModel,
    onBack: () -> Unit,
    onCreated: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var keyfileDigest by remember { mutableStateOf<ByteArray?>(null) }
    var keyfileName by remember { mutableStateOf<String?>(null) }
    var destination by remember { mutableStateOf<Uri?>(null) }
    var showKeyfileWarning by remember { mutableStateOf(false) }
    var showOverwriteWarning by remember { mutableStateOf(false) }

    val destinationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        destination = uri
    }
    val selectKeyfileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            viewModel.hashKeyfile(it) { digest ->
                keyfileDigest = digest
                keyfileName = if (digest != null) it.lastPathSegment?.substringAfterLast('/') ?: "Keyfile dipilih" else null
            }
        }
    }
    val generateKeyfileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        uri?.let {
            viewModel.generateKeyfile(it) { digest ->
                keyfileDigest = digest
                keyfileName = if (digest != null) it.lastPathSegment?.substringAfterLast('/') ?: "creepass-keyfile.bin" else null
            }
        }
    }

    fun submit(overwrite: Boolean) {
        val target = destination ?: return
        viewModel.createVault(
            name = name,
            password = password,
            confirmation = confirmation,
            keyfileDigest = keyfileDigest,
            destinationTree = target,
            overwrite = overwrite,
            onSuccess = onCreated
        )
        password = ""
        confirmation = ""
        keyfileDigest?.fill(0)
        keyfileDigest = null
    }

    if (showOverwriteWarning) {
        AlertDialog(
            onDismissRequest = { showOverwriteWarning = false },
            title = { Text("Vault dengan nama ini sudah ada") },
            text = { Text("Timpa pasangan file .crp dan .crp.meta yang sudah ada di folder tujuan?") },
            confirmButton = {
                TextButton(onClick = {
                    showOverwriteWarning = false
                    submit(overwrite = true)
                }) { Text("Timpa") }
            },
            dismissButton = {
                TextButton(onClick = { showOverwriteWarning = false }) { Text("Pilih Nama Lain") }
            }
        )
    }

    if (showKeyfileWarning) {
        AlertDialog(
            onDismissRequest = { showKeyfileWarning = false },
            title = { Text("Keyfile tidak dapat dipulihkan") },
            text = {
                Text("Simpan file ini di lokasi yang aman dan berbeda dari vault. Kehilangan keyfile berarti kehilangan akses ke vault secara permanen.")
            },
            confirmButton = {
                TextButton(onClick = {
                    showKeyfileWarning = false
                    generateKeyfileLauncher.launch("creepass-keyfile.bin")
                }) { Text("Saya Mengerti") }
            },
            dismissButton = { TextButton(onClick = { showKeyfileWarning = false }) { Text("Batal") } }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Buat Vault Baru") },
                navigationIcon = { TextButton(onClick = onBack) { Text("Batal") } },
                actions = {
                    TextButton(
                        enabled = name.isNotBlank() && password.isNotEmpty() && password == confirmation && destination != null,
                        onClick = {
                            viewModel.checkVaultConflict(name, destination!!) { conflict ->
                                if (conflict) showOverwriteWarning = true else submit(overwrite = false)
                            }
                        }
                    ) { Text("Buat") }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Text("Identitas vault", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama vault") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            item {
                Text("Keamanan", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                PasswordField(password, { password = it }, "Master password")
                if (password.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    val entropy = PasswordGenerator.estimateTextEntropy(password)
                    PasswordStrengthIndicator(entropy)
                    if (entropy < 60) {
                        Text(
                            "Peringatan: master password masih mudah ditebak. Password pendek tetap diizinkan sesuai desain vault.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                PasswordField(
                    confirmation,
                    { confirmation = it },
                    "Konfirmasi master password",
                    error = confirmation.isNotEmpty() && password != confirmation,
                    supportingText = if (confirmation.isNotEmpty() && password != confirmation) "Password tidak sama" else null
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Tidak ada fitur lupa password. Gunakan password kuat yang dapat Anda simpan dengan aman.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            item {
                Text("Keyfile opsional", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = { selectKeyfileLauncher.launch(arrayOf("*/*")) }) {
                        Icon(Icons.Default.FolderOpen, null)
                        Text(" Pilih")
                    }
                    OutlinedButton(onClick = { showKeyfileWarning = true }) {
                        Icon(Icons.Default.Key, null)
                        Text(" Generate")
                    }
                }
                keyfileName?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                    TextButton(onClick = {
                        keyfileDigest?.fill(0)
                        keyfileDigest = null
                        keyfileName = null
                    }) { Text("Lepaskan keyfile") }
                }
            }
            item {
                Text("Lokasi file vault", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = { destinationLauncher.launch(null) }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.FolderOpen, null)
                    Text(if (destination == null) " Pilih Folder Penyimpanan" else " Folder Dipilih")
                }
                Text(
                    "Aplikasi memakai working copy terenkripsi di penyimpanan internal dan menyinkronkan pasangan file ke folder ini.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnlockVaultScreen(
    record: VaultRecord,
    viewModel: AppViewModel,
    onBack: () -> Unit,
    onUnlocked: () -> Unit
) {
    var password by remember { mutableStateOf("") }
    var keyfileDigest by remember { mutableStateOf<ByteArray?>(null) }
    var keyfileName by remember { mutableStateOf<String?>(null) }
    val keyfileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            viewModel.hashKeyfile(it) { digest ->
                keyfileDigest = digest
                keyfileName = if (digest != null) it.lastPathSegment?.substringAfterLast('/') ?: "Keyfile dipilih" else null
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Buka Vault") },
                navigationIcon = { TextButton(onClick = onBack) { Text("Kembali") } }
            )
        }
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(24.dp))
            Icon(Icons.Default.Lock, null, modifier = Modifier.height(72.dp), tint = MaterialTheme.colorScheme.secondary)
            Spacer(Modifier.height(16.dp))
            Text(record.name, style = MaterialTheme.typography.titleLarge)
            Text(
                java.io.File(record.dbPath).name,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(28.dp))
            PasswordField(password, { password = it }, "Master password")
            Spacer(Modifier.height(12.dp))
            OutlinedButton(onClick = { keyfileLauncher.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Key, null)
                Text(if (keyfileName == null) " Pilih Keyfile (Opsional)" else " $keyfileName")
            }
            Spacer(Modifier.height(20.dp))
            Button(
                enabled = password.isNotEmpty(),
                onClick = {
                    viewModel.unlock(record.id, password, keyfileDigest, onUnlocked)
                    password = ""
                    keyfileDigest?.fill(0)
                    keyfileDigest = null
                },
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) { Text("Buka Vault") }
        }
    }
}
