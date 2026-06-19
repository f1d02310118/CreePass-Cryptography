@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.razyntha.creepass.ui.screens

import android.content.Intent
import android.net.Uri
import android.util.Patterns
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.razyntha.creepass.AppUiState
import com.razyntha.creepass.AppViewModel
import com.razyntha.creepass.core.crypto.PasswordGenerator
import com.razyntha.creepass.data.db.EntryEntity
import com.razyntha.creepass.data.repository.EntryDraft
import com.razyntha.creepass.data.repository.entryFromSnapshotJson
import com.razyntha.creepass.ui.components.ConfirmationDialog
import com.razyntha.creepass.ui.components.CopyableField
import com.razyntha.creepass.ui.components.EmptyState
import com.razyntha.creepass.ui.components.EntryIcon
import com.razyntha.creepass.ui.components.PasswordField
import com.razyntha.creepass.ui.components.PasswordStrengthIndicator
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntryDetailScreen(
    entryId: String,
    state: AppUiState,
    viewModel: AppViewModel,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onHistory: () -> Unit
) {
    LaunchedEffect(entryId) { viewModel.loadEntry(entryId) }
    val data = state.currentEntry?.takeIf { it.entry.id == entryId }
    var menuExpanded by remember { mutableStateOf(false) }
    var moveExpanded by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val context = LocalContext.current

    if (confirmDelete) {
        ConfirmationDialog(
            title = "Hapus entry?",
            message = "Entry akan dipindahkan ke Recycle Bin dan masih dapat dipulihkan.",
            onConfirm = {
                confirmDelete = false
                viewModel.deleteEntry(entryId, onBack)
            },
            onDismiss = { confirmDelete = false }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(data?.entry?.title ?: "Detail Entry") },
                navigationIcon = { TextButton(onClick = onBack) { Text("Kembali") } },
                actions = {
                    IconButton(onClick = onEdit) { Icon(Icons.Default.Edit, "Edit") }
                    Box {
                        IconButton(onClick = { menuExpanded = true }) { Icon(Icons.Default.MoreVert, "Menu") }
                        DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                            DropdownMenuItem(
                                text = { Text("History") },
                                leadingIcon = { Icon(Icons.Default.History, null) },
                                onClick = { menuExpanded = false; onHistory() }
                            )
                            DropdownMenuItem(
                                text = { Text("Pindah Group") },
                                leadingIcon = { Icon(Icons.Default.Folder, null) },
                                onClick = { menuExpanded = false; moveExpanded = true }
                            )
                            DropdownMenuItem(
                                text = { Text("Hapus") },
                                leadingIcon = { Icon(Icons.Default.Delete, null) },
                                onClick = { menuExpanded = false; confirmDelete = true }
                            )
                        }
                    }
                    Box {
                        DropdownMenu(expanded = moveExpanded, onDismissRequest = { moveExpanded = false }) {
                            state.groups.forEach { group ->
                                DropdownMenuItem(
                                    text = { Text(group.name) },
                                    onClick = {
                                        moveExpanded = false
                                        viewModel.moveEntry(entryId, group.id)
                                    }
                                )
                            }
                        }
                    }
                }
            )
        }
    ) { padding ->
        if (data == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { Text("Memuat entry...") }
        } else {
            val entry = data.entry
            LazyColumn(
                Modifier.fillMaxSize().padding(padding),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        EntryIcon(entry.icon)
                        Column(Modifier.padding(start = 16.dp)) {
                            Text(entry.title, style = MaterialTheme.typography.titleLarge)
                            Text(
                                state.groups.firstOrNull { it.id == entry.group_id }?.name ?: "Group tidak tersedia",
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                item { HorizontalDivider() }
                item { CopyableField("Username", entry.username, onCopy = { viewModel.copySensitive("username", it) }) }
                item { CopyableField("Password", entry.password, masked = true, onCopy = { viewModel.copySensitive("password", it) }) }
                entry.url?.let { url ->
                    item {
                        CopyableField("URL", url, onCopy = { viewModel.copySensitive("url", it) })
                        OutlinedButton(
                            onClick = {
                                val normalized = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(normalized))) }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Language, null)
                            Text(" Buka URL")
                        }
                    }
                }
                entry.notes?.let { notes ->
                    item {
                        Text("Notes", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(notes, modifier = Modifier.padding(top = 8.dp))
                    }
                }
                if (data.tags.isNotEmpty()) {
                    item {
                        Text("Tags", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            data.tags.forEach { AssistChip(onClick = {}, label = { Text(it.name) }) }
                        }
                    }
                }
                item {
                    DetailLine("Expiry", entry.expires_at?.let { DateFormat.getDateInstance().format(Date(it)) } ?: "Tidak pernah")
                    DetailLine("Dibuat", DateFormat.getDateTimeInstance().format(Date(entry.created_at)))
                    DetailLine("Diubah", DateFormat.getDateTimeInstance().format(Date(entry.modified_at)))
                }
            }
        }
    }
}

private data class EntryFormBaseline(
    val title: String,
    val username: String,
    val password: String,
    val url: String,
    val notes: String,
    val expiry: Long?,
    val groupId: String?,
    val tags: String,
    val icon: String
)

@Composable
private fun DetailLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(label, modifier = Modifier.width(90.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, modifier = Modifier.weight(1f))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntryFormScreen(
    entryId: String?,
    state: AppUiState,
    viewModel: AppViewModel,
    onBack: () -> Unit,
    onSaved: (String) -> Unit
) {
    val editing = entryId != null
    var title by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var expiry by remember { mutableStateOf<Long?>(null) }
    var groupId by remember { mutableStateOf<String?>(state.query.groupId ?: state.groups.firstOrNull()?.id) }
    var tags by remember { mutableStateOf("") }
    var icon by remember { mutableStateOf("key") }
    var initialized by remember(entryId) { mutableStateOf(false) }
    var showGenerator by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var groupMenu by remember { mutableStateOf(false) }
    var iconMenu by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var baseline by remember(entryId) { mutableStateOf<EntryFormBaseline?>(null) }

    LaunchedEffect(entryId) {
        if (entryId != null) viewModel.loadEntry(entryId)
    }
    LaunchedEffect(state.currentEntry?.entry?.id, state.groups) {
        if (!initialized && editing && state.currentEntry?.entry?.id == entryId) {
            val data = state.currentEntry!!
            title = data.entry.title
            username = data.entry.username
            password = data.entry.password
            url = data.entry.url.orEmpty()
            notes = data.entry.notes.orEmpty()
            expiry = data.entry.expires_at
            groupId = data.entry.group_id
            tags = data.tags.joinToString(", ") { it.name }
            icon = data.entry.icon
            initialized = true
            baseline = EntryFormBaseline(title, username, password, url, notes, expiry, groupId, tags, icon)
        } else if (!editing && groupId == null && state.groups.isNotEmpty()) {
            groupId = state.query.groupId ?: state.groups.first().id
            initialized = true
            baseline = EntryFormBaseline("", "", "", "", "", null, groupId, "", "key")
        }
    }

    val currentForm = EntryFormBaseline(title, username, password, url, notes, expiry, groupId, tags, icon)
    val hasChanges = baseline?.let { currentForm != it }
        ?: (title.isNotBlank() || username.isNotEmpty() || password.isNotEmpty() || url.isNotEmpty() || notes.isNotEmpty() || tags.isNotEmpty())
    fun requestBack() {
        if (hasChanges) confirmDiscard = true else onBack()
    }
    BackHandler(onBack = ::requestBack)

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("Buang perubahan?") },
            text = { Text("Perubahan yang belum disimpan akan hilang.") },
            confirmButton = { TextButton(onClick = onBack) { Text("Buang") } },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("Lanjut Edit") } }
        )
    }

    if (showDatePicker) {
        val picker = rememberDatePickerState(initialSelectedDateMillis = expiry)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = { expiry = picker.selectedDateMillis; showDatePicker = false }) { Text("Pilih") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Batal") } }
        ) { DatePicker(picker) }
    }

    if (showGenerator) {
        PasswordGeneratorSheet(
            viewModel = viewModel,
            onUse = { password = it; showGenerator = false },
            onDismiss = { showGenerator = false }
        )
    }

    val invalidUrl = url.isNotBlank() && !Patterns.WEB_URL.matcher(url).matches()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (editing) "Edit Entry" else "Tambah Entry") },
                navigationIcon = { TextButton(onClick = ::requestBack) { Text("Batal") } },
                actions = {
                    TextButton(
                        enabled = title.isNotBlank() && groupId != null && !invalidUrl,
                        onClick = {
                            viewModel.saveEntry(
                                EntryDraft(
                                    id = entryId,
                                    groupId = groupId!!,
                                    title = title,
                                    username = username,
                                    password = password,
                                    url = url,
                                    notes = notes,
                                    expiresAt = expiry,
                                    icon = icon,
                                    tags = tags.split(',')
                                ),
                                onSaved
                            )
                        }
                    ) { Text("Simpan") }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                OutlinedTextField(
                    title,
                    { title = it },
                    label = { Text("Title *") },
                    singleLine = true,
                    isError = title.isEmpty(),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            item { OutlinedTextField(username, { username = it }, label = { Text("Username") }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
            item { PasswordField(password, { password = it }, onGenerate = { showGenerator = true }) }
            item {
                OutlinedTextField(
                    url,
                    { url = it },
                    label = { Text("URL") },
                    isError = invalidUrl,
                    supportingText = if (invalidUrl) ({ Text("Format URL tidak valid") }) else null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            item { OutlinedTextField(notes, { notes = it }, label = { Text("Notes") }, minLines = 4, modifier = Modifier.fillMaxWidth()) }
            item { OutlinedTextField(tags, { tags = it }, label = { Text("Tags, pisahkan dengan koma") }, modifier = Modifier.fillMaxWidth()) }
            item {
                Box {
                    OutlinedButton(onClick = { groupMenu = true }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.Folder, null)
                        Text(" Group: ${state.groups.firstOrNull { it.id == groupId }?.name ?: "Pilih"}")
                    }
                    DropdownMenu(expanded = groupMenu, onDismissRequest = { groupMenu = false }) {
                        state.groups.forEach { group ->
                            DropdownMenuItem(text = { Text(group.name) }, onClick = { groupId = group.id; groupMenu = false })
                        }
                    }
                }
            }
            item {
                Box {
                    OutlinedButton(onClick = { iconMenu = true }, modifier = Modifier.fillMaxWidth()) { Text("Icon: $icon") }
                    DropdownMenu(expanded = iconMenu, onDismissRequest = { iconMenu = false }) {
                        listOf("key", "mail", "web", "shield").forEach { value ->
                            DropdownMenuItem(text = { Text(value) }, onClick = { icon = value; iconMenu = false })
                        }
                    }
                }
            }
            item {
                OutlinedButton(onClick = { showDatePicker = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(expiry?.let { "Expiry: ${DateFormat.getDateInstance().format(Date(it))}" } ?: "Atur Expiry Date")
                }
                if (expiry != null) TextButton(onClick = { expiry = null }) { Text("Hapus expiry") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PasswordGeneratorSheet(
    viewModel: AppViewModel,
    onUse: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val words = remember {
        context.assets.open("bip39_english.txt").bufferedReader().useLines { it.filter(String::isNotBlank).toList() }
    }
    var tab by remember { mutableIntStateOf(0) }
    var length by remember { mutableFloatStateOf(20f) }
    var upper by remember { mutableStateOf(true) }
    var lower by remember { mutableStateOf(true) }
    var digits by remember { mutableStateOf(true) }
    var symbols by remember { mutableStateOf(true) }
    var ambiguous by remember { mutableStateOf(true) }
    var wordCount by remember { mutableFloatStateOf(5f) }
    var separator by remember { mutableStateOf("-") }
    var capitalize by remember { mutableStateOf(false) }
    var appendNumber by remember { mutableStateOf(false) }
    var nonce by remember { mutableIntStateOf(0) }

    val passwordOptions = PasswordGenerator.PasswordOptions(length.toInt(), upper, lower, digits, symbols, ambiguous)
    val phraseOptions = PasswordGenerator.PassphraseOptions(wordCount.toInt(), separator, capitalize, appendNumber)
    val generatedResult = remember(tab, passwordOptions, phraseOptions, nonce) {
        runCatching {
            if (tab == 0) PasswordGenerator.generatePassword(passwordOptions)
            else PasswordGenerator.generatePassphrase(words, phraseOptions)
        }
    }
    val generated = generatedResult.getOrElse { "Aktifkan minimal satu kategori" }
    val generationValid = generatedResult.isSuccess
    val entropy = if (tab == 0) PasswordGenerator.passwordEntropy(passwordOptions)
    else PasswordGenerator.passphraseEntropy(words.size, phraseOptions.wordCount, phraseOptions.appendNumber)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
            Text("Password Generator", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(12.dp))
            TabRow(tab) {
                Tab(tab == 0, { tab = 0 }, text = { Text("Password") })
                Tab(tab == 1, { tab = 1 }, text = { Text("Passphrase") })
            }
            Spacer(Modifier.height(18.dp))
            Card(Modifier.fillMaxWidth()) {
                Text(
                    generated,
                    modifier = Modifier.padding(18.dp),
                    style = MaterialTheme.typography.titleMedium,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(12.dp))
            PasswordStrengthIndicator(entropy)
            Spacer(Modifier.height(18.dp))
            if (tab == 0) {
                Text("Panjang: ${length.toInt()}")
                Slider(length, { length = it }, valueRange = 8f..128f, steps = 119)
                ToggleRow("Huruf besar A–Z", upper) { upper = it }
                ToggleRow("Huruf kecil a–z", lower) { lower = it }
                ToggleRow("Angka 0–9", digits) { digits = it }
                ToggleRow("Simbol", symbols) { symbols = it }
                ToggleRow("Exclude 0OIl1", ambiguous) { ambiguous = it }
            } else {
                Text("Jumlah kata: ${wordCount.toInt()}")
                Slider(wordCount, { wordCount = it }, valueRange = 3f..10f, steps = 6)
                Text("Separator")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(" " to "Spasi", "-" to "-", "_" to "_", "." to ".", "" to "None").forEach { (value, label) ->
                        FilterChip(selected = separator == value, onClick = { separator = value }, label = { Text(label) })
                    }
                }
                ToggleRow("Kapital di awal kata", capitalize) { capitalize = it }
                ToggleRow("Tambah angka di akhir", appendNumber) { appendNumber = it }
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = { nonce++ }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Refresh, null)
                    Text(" Refresh")
                }
                OutlinedButton(
                    onClick = { viewModel.copySensitive("generated password", generated) },
                    enabled = generationValid,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.ContentCopy, null)
                    Text(" Copy")
                }
            }
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = { onUse(generated) },
                enabled = generationValid,
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) { Text("Gunakan Password Ini") }
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChecked: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked, onChecked)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    entryId: String,
    state: AppUiState,
    viewModel: AppViewModel,
    onBack: () -> Unit
) {
    LaunchedEffect(entryId) { viewModel.loadHistory(entryId) }
    var preview by remember { mutableStateOf<EntryEntity?>(null) }
    var restoreId by remember { mutableStateOf<String?>(null) }

    preview?.let { entry ->
        AlertDialog(
            onDismissRequest = { preview = null },
            title = { Text(entry.title) },
            text = {
                Column {
                    DetailLine("Username", entry.username)
                    DetailLine("URL", entry.url ?: "-")
                    DetailLine("Expiry", entry.expires_at?.let { DateFormat.getDateInstance().format(Date(it)) } ?: "-")
                    Text(entry.notes.orEmpty(), maxLines = 5, overflow = TextOverflow.Ellipsis)
                }
            },
            confirmButton = { TextButton(onClick = { preview = null }) { Text("Tutup") } }
        )
    }
    restoreId?.let { historyId ->
        ConfirmationDialog(
            title = "Restore snapshot?",
            message = "Kondisi entry saat ini akan disimpan sebagai history sebelum snapshot diterapkan.",
            confirmLabel = "Restore",
            destructive = false,
            onConfirm = {
                viewModel.restoreHistory(historyId, entryId) { restoreId = null }
            },
            onDismiss = { restoreId = null }
        )
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Entry History") }, navigationIcon = { TextButton(onClick = onBack) { Text("Kembali") } }) }
    ) { padding ->
        if (state.history.isEmpty()) {
            EmptyState("Belum ada history", "Snapshot dibuat setiap kali entry diubah.", modifier = Modifier.padding(padding))
        } else {
            LazyColumn(
                Modifier.fillMaxSize().padding(padding),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(state.history, key = { it.id }) { item ->
                    val snapshot = remember(item.snapshot) { entryFromSnapshotJson(item.snapshot) }
                    Card(onClick = { preview = snapshot }, modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.History, null)
                            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                Text(DateFormat.getDateTimeInstance().format(Date(item.modified_at)))
                                Text(snapshot.title, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { restoreId = item.id }) { Icon(Icons.Default.Restore, "Restore snapshot") }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecycleBinScreen(
    state: AppUiState,
    viewModel: AppViewModel,
    onBack: () -> Unit
) {
    LaunchedEffect(Unit) { viewModel.loadRecycleBin() }
    var deleteId by remember { mutableStateOf<String?>(null) }
    var emptyAll by remember { mutableStateOf(false) }

    deleteId?.let { id ->
        ConfirmationDialog(
            title = "Hapus permanen?",
            message = "Tindakan ini tidak dapat dibatalkan. Entry dan seluruh history-nya akan dihapus.",
            onConfirm = { viewModel.permanentlyDelete(id); deleteId = null },
            onDismiss = { deleteId = null }
        )
    }
    if (emptyAll) {
        ConfirmationDialog(
            title = "Kosongkan Recycle Bin?",
            message = "Semua entry di Recycle Bin akan dihapus permanen dan tidak dapat dipulihkan.",
            confirmLabel = "Hapus Semua",
            onConfirm = { viewModel.emptyRecycleBin(); emptyAll = false },
            onDismiss = { emptyAll = false }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Recycle Bin") },
                navigationIcon = { TextButton(onClick = onBack) { Text("Kembali") } },
                actions = {
                    if (state.recycleBin.isNotEmpty()) TextButton(onClick = { emptyAll = true }) { Text("Kosongkan") }
                }
            )
        }
    ) { padding ->
        if (state.recycleBin.isEmpty()) {
            EmptyState("Recycle Bin kosong", "Entry yang dihapus akan muncul di sini.", modifier = Modifier.padding(padding))
        } else {
            LazyColumn(
                Modifier.fillMaxSize().padding(padding),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(state.recycleBin, key = { it.id }) { entry ->
                    Card(Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            EntryIcon(entry.icon)
                            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                Text(entry.title)
                                Text(entry.username, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { viewModel.restoreEntry(entry.id) }) { Icon(Icons.Default.Restore, "Restore") }
                            IconButton(onClick = { deleteId = entry.id }) { Icon(Icons.Default.Delete, "Hapus permanen") }
                        }
                    }
                }
            }
        }
    }
}
