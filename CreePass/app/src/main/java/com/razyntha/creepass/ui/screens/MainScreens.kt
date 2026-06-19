package com.razyntha.creepass.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.razyntha.creepass.AppUiState
import com.razyntha.creepass.AppViewModel
import com.razyntha.creepass.data.db.EntryEntity
import com.razyntha.creepass.data.db.GroupEntity
import com.razyntha.creepass.data.repository.EntryQuery
import com.razyntha.creepass.data.repository.ExpiryFilter
import com.razyntha.creepass.data.repository.HealthIssue
import com.razyntha.creepass.data.repository.SortOrder
import com.razyntha.creepass.ui.components.ConfirmationDialog
import com.razyntha.creepass.ui.components.EmptyState
import com.razyntha.creepass.ui.components.EntryIcon
import com.razyntha.creepass.ui.theme.Warning
import java.text.DateFormat
import java.util.Date

private data class MainTab(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)

@Composable
fun MainShellScreen(
    state: AppUiState,
    viewModel: AppViewModel,
    onEntry: (String) -> Unit,
    onCreateEntry: () -> Unit,
    onSecurity: () -> Unit,
    onBackup: () -> Unit,
    onAbout: () -> Unit,
    onRecycleBin: () -> Unit
) {
    var selected by remember { mutableIntStateOf(0) }
    val tabs = remember {
        listOf(
            MainTab("Entries", Icons.Default.Lock),
            MainTab("Groups", Icons.Default.Folder),
            MainTab("Health", Icons.Default.Shield),
            MainTab("Settings", Icons.Default.Settings)
        )
    }
    Scaffold(
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { index, tab ->
                    NavigationBarItem(
                        selected = selected == index,
                        onClick = { selected = index },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) }
                    )
                }
            }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (selected) {
                0 -> EntriesScreen(state, viewModel, onEntry, onCreateEntry)
                1 -> GroupsScreen(state, viewModel) { groupId ->
                    selected = 0
                    viewModel.updateQuery(state.query.copy(groupId = groupId))
                }
                2 -> HealthCheckScreen(state, viewModel, onEntry)
                else -> SettingsScreen(
                    state = state,
                    onSecurity = onSecurity,
                    onBackup = onBackup,
                    onAbout = onAbout,
                    onRecycleBin = onRecycleBin,
                    onLock = viewModel::lockNow
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EntriesScreen(
    state: AppUiState,
    viewModel: AppViewModel,
    onEntry: (String) -> Unit,
    onCreate: () -> Unit
) {
    var sortExpanded by remember { mutableStateOf(false) }
    var filterExpanded by remember { mutableStateOf(false) }
    var groupExpanded by remember { mutableStateOf(false) }
    var tagExpanded by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<EntryEntity?>(null) }

    pendingDelete?.let { entry ->
        ConfirmationDialog(
            title = "Hapus entry?",
            message = "${entry.title} akan dipindahkan ke Recycle Bin.",
            onConfirm = {
                viewModel.deleteEntry(entry.id)
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(state.activeVault?.name ?: "Entries")
                        Text(
                            state.groups.firstOrNull { it.id == state.query.groupId }?.name ?: "Semua Entry",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    Box {
                        IconButton(onClick = { groupExpanded = true }) {
                            Icon(Icons.Default.Folder, contentDescription = "Filter group")
                        }
                        DropdownMenu(expanded = groupExpanded, onDismissRequest = { groupExpanded = false }) {
                            DropdownMenuItem(
                                text = { Text("Semua group") },
                                onClick = {
                                    groupExpanded = false
                                    viewModel.updateQuery(state.query.copy(groupId = null))
                                }
                            )
                            state.groups.forEach { group ->
                                DropdownMenuItem(
                                    text = { Text(group.name) },
                                    onClick = {
                                        groupExpanded = false
                                        viewModel.updateQuery(state.query.copy(groupId = group.id))
                                    }
                                )
                            }
                        }
                    }
                    Box {
                        IconButton(onClick = { filterExpanded = true }) {
                            Icon(Icons.Default.HealthAndSafety, contentDescription = "Filter expiry")
                        }
                        DropdownMenu(expanded = filterExpanded, onDismissRequest = { filterExpanded = false }) {
                            ExpiryFilter.entries.forEach { filter ->
                                DropdownMenuItem(
                                    text = { Text(filter.label()) },
                                    onClick = {
                                        filterExpanded = false
                                        viewModel.updateQuery(state.query.copy(expiry = filter))
                                    }
                                )
                            }
                        }
                    }
                    Box {
                        IconButton(
                            onClick = { tagExpanded = true },
                            enabled = state.tags.isNotEmpty()
                        ) {
                            Icon(Icons.Default.Label, contentDescription = "Filter tag")
                        }
                        DropdownMenu(expanded = tagExpanded, onDismissRequest = { tagExpanded = false }) {
                            DropdownMenuItem(
                                text = { Text("Semua tag") },
                                onClick = {
                                    tagExpanded = false
                                    viewModel.updateQuery(state.query.copy(tagId = null))
                                }
                            )
                            state.tags.forEach { tag ->
                                DropdownMenuItem(
                                    text = { Text(tag.name) },
                                    onClick = {
                                        tagExpanded = false
                                        viewModel.updateQuery(state.query.copy(tagId = tag.id))
                                    }
                                )
                            }
                        }
                    }
                    Box {
                        IconButton(onClick = { sortExpanded = true }) {
                            Icon(Icons.Default.Sort, contentDescription = "Urutkan")
                        }
                        DropdownMenu(expanded = sortExpanded, onDismissRequest = { sortExpanded = false }) {
                            SortOrder.entries.forEach { order ->
                                DropdownMenuItem(
                                    text = { Text(order.label()) },
                                    onClick = {
                                        sortExpanded = false
                                        viewModel.updateQuery(state.query.copy(sortOrder = order))
                                    }
                                )
                            }
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onCreate,
                icon = { Icon(Icons.Default.Add, null) },
                text = { Text("Tambah Entry") }
            )
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            OutlinedTextField(
                value = state.query.search,
                onValueChange = { viewModel.updateQuery(state.query.copy(search = it)) },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                label = { Text("Cari title, username, URL, atau notes") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            )
            if (state.entries.isEmpty()) {
                EmptyState(
                    title = if (state.query.search.isBlank()) "Belum ada entry" else "Tidak ada hasil",
                    message = if (state.query.search.isBlank()) "Tambahkan kredensial pertama Anda." else "Coba kata kunci atau filter lain.",
                    actionLabel = if (state.query.search.isBlank()) "Tambah Entry" else null,
                    onAction = if (state.query.search.isBlank()) onCreate else null
                )
            } else {
                LazyColumn(
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(state.entries, key = { it.id }) { entry ->
                        val dismissState = rememberSwipeToDismissBoxState(
                            confirmValueChange = { value ->
                                if (value == SwipeToDismissBoxValue.EndToStart) {
                                    pendingDelete = entry
                                }
                                false
                            }
                        )
                        SwipeToDismissBox(
                            state = dismissState,
                            enableDismissFromStartToEnd = false,
                            backgroundContent = {
                                Box(
                                    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.error).padding(20.dp),
                                    contentAlignment = Alignment.CenterEnd
                                ) { Icon(Icons.Default.Delete, "Hapus", tint = Color.White) }
                            }
                        ) {
                            EntryCard(entry, onClick = { onEntry(entry.id) })
                        }
                    }
                    item { Spacer(Modifier.height(72.dp)) }
                }
            }
        }
    }
}

@Composable
private fun EntryCard(entry: EntryEntity, onClick: () -> Unit) {
    val now = System.currentTimeMillis()
    val expired = entry.expires_at?.let { it < now } == true
    val soon = entry.expires_at?.let { it in now..(now + 30L * 24 * 60 * 60 * 1000) } == true
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            EntryIcon(entry.icon)
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(entry.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), maxLines = 1)
                    if (expired || soon) {
                        Text(
                            if (expired) "EXPIRED" else "SEGERA",
                            color = if (expired) MaterialTheme.colorScheme.error else Warning,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
                Text(
                    entry.username.ifBlank { "Tanpa username" },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Icon(Icons.Default.ArrowForwardIos, null, modifier = Modifier.width(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GroupsScreen(
    state: AppUiState,
    viewModel: AppViewModel,
    onOpenGroup: (String) -> Unit
) {
    var editing by remember { mutableStateOf<GroupEntity?>(null) }
    var creating by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<GroupEntity?>(null) }

    if (creating || editing != null) {
        GroupDialog(
            groups = state.groups,
            existing = editing,
            onDismiss = { creating = false; editing = null },
            onSave = { name, icon, parent ->
                if (editing == null) {
                    viewModel.createGroup(name, icon, parent) { creating = false }
                } else {
                    viewModel.updateGroup(editing!!.id, name, icon, parent) { editing = null }
                }
            }
        )
    }
    deleting?.let { group ->
        ConfirmationDialog(
            title = "Hapus group?",
            message = "Semua entry dalam group dan subgroup akan dipindahkan ke Recycle Bin.",
            onConfirm = { viewModel.deleteGroup(group.id) { deleting = null } },
            onDismiss = { deleting = null }
        )
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Groups") }) },
        floatingActionButton = {
            FloatingActionButton(onClick = { creating = true }) { Icon(Icons.Default.Add, "Buat group") }
        }
    ) { padding ->
        if (state.groups.isEmpty()) {
            EmptyState("Belum ada group", "Buat group untuk mengatur entry.", "Buat Group", { creating = true }, Icons.Default.Folder, Modifier.padding(padding))
        } else {
            val flattened = flattenGroups(state.groups)
            LazyColumn(
                Modifier.fillMaxSize().padding(padding),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(flattened, key = { it.first.id }) { (group, depth) ->
                    Card(modifier = Modifier.fillMaxWidth().padding(start = (depth * 16).dp)) {
                        Row(Modifier.fillMaxWidth().clickable { onOpenGroup(group.id) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Folder, null, tint = MaterialTheme.colorScheme.secondary)
                            Text(group.name, modifier = Modifier.weight(1f).padding(horizontal = 12.dp))
                            IconButton(onClick = { editing = group }) { Icon(Icons.Default.Edit, "Edit group") }
                            IconButton(onClick = { deleting = group }) { Icon(Icons.Default.Delete, "Hapus group") }
                        }
                    }
                }
                item { Spacer(Modifier.height(72.dp)) }
            }
        }
    }
}

@Composable
private fun GroupDialog(
    groups: List<GroupEntity>,
    existing: GroupEntity?,
    onDismiss: () -> Unit,
    onSave: (String, String, String?) -> Unit
) {
    var name by remember(existing?.id) { mutableStateOf(existing?.name.orEmpty()) }
    var icon by remember(existing?.id) { mutableStateOf(existing?.icon ?: "folder") }
    var parentId by remember(existing?.id) { mutableStateOf(existing?.parent_id) }
    var parentMenu by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Buat Group" else "Edit Group") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Nama") }, singleLine = true)
                OutlinedTextField(icon, { icon = it }, label = { Text("Icon (folder, shield, web)") }, singleLine = true)
                Box {
                    TextButton(onClick = { parentMenu = true }) {
                        Text("Parent: ${groups.firstOrNull { it.id == parentId }?.name ?: "Root"}")
                    }
                    DropdownMenu(expanded = parentMenu, onDismissRequest = { parentMenu = false }) {
                        DropdownMenuItem(text = { Text("Root") }, onClick = { parentId = null; parentMenu = false })
                        groups.filterNot { it.id == existing?.id }.forEach { group ->
                            DropdownMenuItem(text = { Text(group.name) }, onClick = { parentId = group.id; parentMenu = false })
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { onSave(name, icon, parentId) }) { Text("Simpan") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HealthCheckScreen(state: AppUiState, viewModel: AppViewModel, onEntry: (String) -> Unit) {
    LaunchedEffect(Unit) { viewModel.scanHealth() }
    val report = state.health
    Scaffold(topBar = { TopAppBar(title = { Text("Password Health") }) }) { padding ->
        if (report == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { Text("Memindai vault...") }
        } else {
            LazyColumn(
                Modifier.fillMaxSize().padding(padding),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(18.dp)) {
                            Text("${report.issues.size} dari ${report.totalEntries} entry memiliki masalah", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(12.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Metric("Duplikat", report.duplicateCount)
                                Metric("Pendek", report.shortCount)
                                Metric("Expired", report.expiredCount)
                                Metric("Segera", report.expiringSoonCount)
                            }
                        }
                    }
                }
                if (report.issues.isEmpty()) {
                    item { Text("Semua entry lolos pemeriksaan lokal.", color = MaterialTheme.colorScheme.secondary) }
                } else {
                    items(report.issues, key = { it.entry.id }) { issue ->
                        Card(onClick = { onEntry(issue.entry.id) }, modifier = Modifier.fillMaxWidth()) {
                            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Warning, null, tint = Warning)
                                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                    Text(issue.entry.title, style = MaterialTheme.typography.titleMedium)
                                    Text(issue.labels(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton(onClick = { viewModel.dismissHealthIssue(issue.entry.id) }) {
                                    Icon(Icons.Default.Close, contentDescription = "Abaikan warning untuk sesi ini")
                                }
                                Icon(Icons.Default.ArrowForwardIos, null, modifier = Modifier.width(16.dp))
                            }
                        }
                    }
                }
                item {
                    Text(
                        "Pemeriksaan sepenuhnya lokal: duplikat, password <8 karakter, expired, dan akan expire. Tidak ada koneksi ke layanan breach.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun Metric(label: String, value: Int) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value.toString(), style = MaterialTheme.typography.titleLarge)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsScreen(
    state: AppUiState,
    onSecurity: () -> Unit,
    onBackup: () -> Unit,
    onAbout: () -> Unit,
    onRecycleBin: () -> Unit,
    onLock: () -> Unit
) {
    Scaffold(topBar = { TopAppBar(title = { Text("Settings") }) }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            item { SettingsHeader("Keamanan") }
            item { SettingsRow(Icons.Default.Security, "Pengaturan keamanan", "Auto-lock, clipboard, PBKDF2", onSecurity) }
            item { SettingsRow(Icons.Default.LockOpen, "Kunci vault sekarang", "Hapus kunci dari RAM", onLock) }
            item { SettingsHeader("Data") }
            item { SettingsRow(Icons.Default.History, "Recycle Bin", "Restore atau hapus permanen", onRecycleBin) }
            item { SettingsRow(Icons.Default.Folder, "Backup & Import", "Salin .crp dan .crp.meta", onBackup) }
            item { SettingsHeader("Tentang") }
            item { SettingsRow(Icons.Default.Shield, "Tentang CreePass", "Versi dan library", onAbout) }
        }
    }
}

@Composable
private fun SettingsHeader(text: String) {
    Text(text, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(16.dp))
}

@Composable
private fun SettingsRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.secondary)
        Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
            Text(title)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Default.ArrowForwardIos, null, modifier = Modifier.width(16.dp))
    }
    HorizontalDivider()
}

private fun ExpiryFilter.label() = when (this) {
    ExpiryFilter.ALL -> "Semua expiry"
    ExpiryFilter.EXPIRED -> "Sudah expired"
    ExpiryFilter.EXPIRING_SOON -> "Akan expire 30 hari"
    ExpiryFilter.NEVER -> "Tidak pernah expire"
}

private fun SortOrder.label() = when (this) {
    SortOrder.TITLE_ASC -> "Title A–Z"
    SortOrder.TITLE_DESC -> "Title Z–A"
    SortOrder.MODIFIED_NEWEST -> "Terbaru diubah"
    SortOrder.MODIFIED_OLDEST -> "Terlama diubah"
    SortOrder.CREATED_NEWEST -> "Terbaru dibuat"
}

private fun flattenGroups(groups: List<GroupEntity>): List<Pair<GroupEntity, Int>> {
    val children = groups.groupBy { it.parent_id }
    val output = mutableListOf<Pair<GroupEntity, Int>>()
    fun walk(parent: String?, depth: Int) {
        children[parent].orEmpty().sortedBy { it.name.lowercase() }.forEach { group ->
            output += group to depth
            walk(group.id, depth + 1)
        }
    }
    walk(null, 0)
    return output
}

private fun HealthIssue.labels(): String = buildList {
    if (duplicate) add("Duplikat")
    if (short) add("Pendek")
    if (expired) add("Expired")
    if (expiringSoon) add("Akan expire")
}.joinToString(" • ")
