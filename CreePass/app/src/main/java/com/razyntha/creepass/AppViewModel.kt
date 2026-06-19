package com.razyntha.creepass

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.razyntha.creepass.core.crypto.CryptoEngine
import com.razyntha.creepass.data.db.EntryEntity
import com.razyntha.creepass.data.db.EntryHistoryEntity
import com.razyntha.creepass.data.db.EntryWithTags
import com.razyntha.creepass.data.db.GroupEntity
import com.razyntha.creepass.data.db.TagEntity
import com.razyntha.creepass.data.repository.EntryDraft
import com.razyntha.creepass.data.repository.EntryQuery
import com.razyntha.creepass.data.repository.HealthReport
import com.razyntha.creepass.data.repository.InvalidCredentialException
import com.razyntha.creepass.data.repository.InvalidVaultException
import com.razyntha.creepass.data.repository.SortOrder
import com.razyntha.creepass.data.repository.VaultRepository
import com.razyntha.creepass.data.vault.VaultRecord
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.security.MessageDigest

sealed interface AppEvent {
    data class Message(val text: String) : AppEvent
    data object Locked : AppEvent
}

data class AppUiState(
    val vaults: List<VaultRecord> = emptyList(),
    val activeVault: VaultRecord? = null,
    val entries: List<EntryEntity> = emptyList(),
    val groups: List<GroupEntity> = emptyList(),
    val tags: List<TagEntity> = emptyList(),
    val recycleBin: List<EntryEntity> = emptyList(),
    val currentEntry: EntryWithTags? = null,
    val history: List<EntryHistoryEntity> = emptyList(),
    val health: HealthReport? = null,
    val query: EntryQuery = EntryQuery(),
    val busy: Boolean = false
)

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as CreePassApplication).container
    private val vaults: VaultRepository = container.vaultRepository

    private val initialSortOrder = runCatching {
        SortOrder.valueOf(container.settings.sortOrder)
    }.getOrDefault(SortOrder.TITLE_ASC)
    private val _state = MutableStateFlow(
        AppUiState(
            vaults = vaults.recentVaults(),
            query = EntryQuery(sortOrder = initialSortOrder)
        )
    )
    val state: StateFlow<AppUiState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<AppEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<AppEvent> = _events.asSharedFlow()

    private var searchJob: Job? = null
    private var autoLockJob: Job? = null
    private val ignoredHealthEntryIds = mutableSetOf<String>()

    val autoLockMillis: Long get() = container.settings.autoLockMillis
    val clipboardMillis: Long get() = container.settings.clipboardClearMillis
    val configuredIterations: Int get() = container.settings.pbkdf2Iterations

    fun refreshVaults() {
        _state.value = _state.value.copy(vaults = vaults.recentVaults())
    }

    fun createVault(
        name: String,
        password: String,
        confirmation: String,
        keyfileDigest: ByteArray?,
        destinationTree: Uri,
        overwrite: Boolean = false,
        onSuccess: () -> Unit
    ) {
        when {
            name.isBlank() -> return message("Nama vault wajib diisi")
            password.isEmpty() -> return message("Master password wajib diisi")
            password != confirmation -> return message("Konfirmasi password tidak sama")
        }
        val digestCopy = keyfileDigest?.copyOf()
        runBusy {
            val record = vaults.create(
                name = name,
                masterPassword = password.toCharArray(),
                keyfileDigest = digestCopy,
                iterations = configuredIterations,
                destinationTree = destinationTree,
                overwrite = overwrite
            )
            _state.value = _state.value.copy(activeVault = record, vaults = vaults.recentVaults())
            refreshAllInternal()
            onSuccess()
        }
    }


    fun checkVaultConflict(name: String, destinationTree: Uri, onResult: (Boolean) -> Unit) {
        if (name.isBlank()) return onResult(false)
        viewModelScope.launch {
            _state.value = _state.value.copy(busy = true)
            try {
                onResult(vaults.destinationHasVault(name, destinationTree))
            } catch (error: Throwable) {
                message(error.userMessage())
            } finally {
                _state.value = _state.value.copy(busy = false)
            }
        }
    }

    fun unlock(
        recordId: String,
        password: String,
        keyfileDigest: ByteArray?,
        onSuccess: () -> Unit
    ) {
        val record = _state.value.vaults.firstOrNull { it.id == recordId }
            ?: return message("Vault tidak ditemukan")
        if (password.isEmpty()) return message("Master password wajib diisi")
        val digestCopy = keyfileDigest?.copyOf()
        runBusy(genericCredentialError = true) {
            val opened = vaults.unlock(record, password.toCharArray(), digestCopy)
            _state.value = _state.value.copy(activeVault = opened, vaults = vaults.recentVaults())
            refreshAllInternal()
            onSuccess()
        }
    }

    fun importVault(treeUri: Uri, onSuccess: (VaultRecord) -> Unit = {}) {
        runBusy {
            val record = vaults.import(treeUri)
            refreshVaults()
            onSuccess(record)
            message("Vault berhasil diimpor")
        }
    }

    fun exportVault(treeUri: Uri) {
        runBusy {
            val record = vaults.export(treeUri)
            _state.value = _state.value.copy(activeVault = record, vaults = vaults.recentVaults())
            message("Backup .crp dan .crp.meta berhasil dibuat")
        }
    }

    fun removeRecent(id: String) {
        vaults.removeRecent(id)
        refreshVaults()
    }

    fun refreshAll() = viewModelScope.launch {
        runCatching { refreshAllInternal() }.onFailure { message(it.userMessage()) }
    }

    private suspend fun refreshAllInternal() {
        val database = container.session.database ?: return
        val groups = container.groupRepository().all()
        val tags = database.tagDao().getAll()
        val entries = container.entryRepository().query(_state.value.query)
        _state.value = _state.value.copy(groups = groups, tags = tags, entries = entries)
    }

    fun updateQuery(query: EntryQuery) {
        _state.value = _state.value.copy(query = query)
        container.settings.sortOrder = query.sortOrder.name
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(120)
            runCatching { container.entryRepository().query(query) }
                .onSuccess { _state.value = _state.value.copy(entries = it) }
                .onFailure { message(it.userMessage()) }
        }
    }

    fun loadEntry(id: String) = viewModelScope.launch {
        runCatching { container.entryRepository().get(id) }
            .onSuccess { _state.value = _state.value.copy(currentEntry = it) }
            .onFailure { message(it.userMessage()) }
    }

    fun saveEntry(draft: EntryDraft, onSuccess: (String) -> Unit) {
        runBusy {
            val repository = container.entryRepository()
            val id = if (draft.id == null) repository.create(draft) else {
                repository.update(draft)
                draft.id
            }
            refreshAllInternal()
            _state.value = _state.value.copy(currentEntry = repository.get(id))
            onSuccess(id)
        }
    }

    fun deleteEntry(id: String, onDone: () -> Unit = {}) = runBusy {
        container.entryRepository().softDelete(id)
        refreshAllInternal()
        onDone()
        message("Entry dipindahkan ke Recycle Bin")
    }

    fun moveEntry(id: String, groupId: String, onDone: () -> Unit = {}) = runBusy {
        container.entryRepository().move(id, groupId)
        refreshAllInternal()
        loadEntry(id)
        onDone()
    }

    fun loadRecycleBin() = viewModelScope.launch {
        runCatching { container.entryRepository().getRecycleBin() }
            .onSuccess { _state.value = _state.value.copy(recycleBin = it) }
            .onFailure { message(it.userMessage()) }
    }

    fun restoreEntry(id: String) = runBusy {
        container.entryRepository().restore(id)
        loadRecycleBin()
        refreshAllInternal()
    }

    fun permanentlyDelete(id: String) = runBusy {
        container.entryRepository().hardDelete(id)
        loadRecycleBin()
    }

    fun emptyRecycleBin() = runBusy {
        container.entryRepository().emptyRecycleBin()
        loadRecycleBin()
    }

    fun loadHistory(entryId: String) = viewModelScope.launch {
        runCatching { container.entryRepository().history(entryId) }
            .onSuccess { _state.value = _state.value.copy(history = it) }
            .onFailure { message(it.userMessage()) }
    }

    fun restoreHistory(historyId: String, entryId: String, onDone: () -> Unit) = runBusy {
        container.entryRepository().restoreHistory(historyId)
        loadEntry(entryId)
        loadHistory(entryId)
        onDone()
    }

    fun scanHealth() = runBusy {
        val report = container.entryRepository().health()
        _state.value = _state.value.copy(health = report.withoutIgnored(ignoredHealthEntryIds))
    }

    fun dismissHealthIssue(entryId: String) {
        ignoredHealthEntryIds += entryId
        _state.value = _state.value.copy(health = _state.value.health?.withoutIgnored(ignoredHealthEntryIds))
    }

    fun createGroup(name: String, icon: String, parentId: String?, onDone: () -> Unit = {}) = runBusy {
        val vaultId = container.session.database?.vaultMetadataDao()?.get()?.id ?: error("Vault belum dibuka")
        container.groupRepository().create(vaultId, name, icon, parentId)
        refreshAllInternal()
        onDone()
    }

    fun updateGroup(id: String, name: String, icon: String, parentId: String?, onDone: () -> Unit = {}) = runBusy {
        container.groupRepository().update(id, name, icon, parentId)
        refreshAllInternal()
        onDone()
    }

    fun deleteGroup(id: String, onDone: () -> Unit = {}) = runBusy {
        container.groupRepository().delete(id)
        refreshAllInternal()
        onDone()
    }

    fun changePassword(
        oldPassword: String,
        newPassword: String,
        confirmation: String,
        keyfileDigest: ByteArray?,
        iterations: Int,
        onSuccess: () -> Unit
    ) {
        if (newPassword.isEmpty()) return message("Password baru wajib diisi")
        if (newPassword != confirmation) return message("Konfirmasi password baru tidak sama")
        val digestCopy = keyfileDigest?.copyOf()
        runBusy(genericCredentialError = true) {
            vaults.changeMasterPassword(
                oldPassword.toCharArray(),
                newPassword.toCharArray(),
                digestCopy,
                iterations
            )
            onSuccess()
            message("Master password berhasil diubah")
        }
    }

    fun setAutoLock(millis: Long) {
        container.settings.autoLockMillis = millis
        message("Pengaturan auto-lock diperbarui")
    }

    fun setClipboardTimeout(millis: Long) {
        container.settings.clipboardClearMillis = millis
        message("Pengaturan clipboard diperbarui")
    }

    fun setIterations(iterations: Int) {
        container.settings.pbkdf2Iterations = iterations
        message("Iterasi PBKDF2 untuk vault baru diperbarui")
    }

    fun copySensitive(label: String, value: String) {
        val timeout = container.settings.clipboardClearMillis.takeIf { it >= 0 }
        container.clipboard.copy(label, value, timeout)
        message(if (timeout == null) "Disalin ke clipboard" else "Disalin; clipboard akan dibersihkan otomatis")
    }

    fun hashKeyfile(uri: Uri, onResult: (ByteArray?) -> Unit) = viewModelScope.launch {
        _state.value = _state.value.copy(busy = true)
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            getApplication<Application>().contentResolver.openInputStream(uri).use { input ->
                requireNotNull(input) { "Keyfile tidak dapat dibaca" }
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    digest.update(buffer, 0, read)
                }
                buffer.fill(0)
            }
            onResult(digest.digest())
        } catch (error: Throwable) {
            onResult(null)
            message(error.userMessage())
        } finally {
            _state.value = _state.value.copy(busy = false)
        }
    }

    fun generateKeyfile(uri: Uri, onResult: (ByteArray?) -> Unit) = viewModelScope.launch {
        _state.value = _state.value.copy(busy = true)
        val bytes = CryptoEngine.generateKeyfile()
        try {
            getApplication<Application>().contentResolver.openOutputStream(uri, "wt").use { output ->
                requireNotNull(output) { "Lokasi keyfile tidak dapat ditulis" }
                output.write(bytes)
                output.flush()
            }
            val digest = CryptoEngine.keyfileDigest(bytes)
            onResult(digest)
            message("Keyfile berhasil dibuat. Simpan terpisah dari vault.")
        } catch (error: Throwable) {
            onResult(null)
            message(error.userMessage())
        } finally {
            bytes.fill(0)
            _state.value = _state.value.copy(busy = false)
        }
    }

    fun onBackground() {
        autoLockJob?.cancel()
        val timeout = container.settings.autoLockMillis
        if (timeout < 0 || !container.session.isUnlocked.value) return
        autoLockJob = viewModelScope.launch {
            delay(timeout)
            lockNow()
        }
    }

    fun onForeground() {
        autoLockJob?.cancel()
        autoLockJob = null
    }

    fun onScreenOff() = lockNow()

    fun lockNow() {
        autoLockJob?.cancel()
        container.clipboard.cancel()
        vaults.lock()
        ignoredHealthEntryIds.clear()
        _state.value = AppUiState(
            vaults = vaults.recentVaults(),
            query = EntryQuery(sortOrder = initialSortOrder)
        )
        _events.tryEmit(AppEvent.Locked)
    }

    private fun runBusy(
        genericCredentialError: Boolean = false,
        block: suspend () -> Unit
    ) {
        viewModelScope.launch {
            _state.value = _state.value.copy(busy = true)
            try {
                block()
            } catch (error: Throwable) {
                val text = when {
                    genericCredentialError && error is InvalidCredentialException -> "Password atau keyfile salah"
                    error is InvalidVaultException -> error.message ?: "File vault tidak valid atau rusak"
                    else -> error.userMessage()
                }
                message(text)
            } finally {
                _state.value = _state.value.copy(busy = false)
            }
        }
    }

    private fun message(text: String) {
        _events.tryEmit(AppEvent.Message(text))
    }

    private fun Throwable.userMessage(): String = when (this) {
        is IllegalArgumentException -> message ?: "Input tidak valid"
        is IllegalStateException -> message ?: "Operasi tidak dapat dilakukan"
        else -> message?.takeIf { it.isNotBlank() } ?: "Terjadi kesalahan"
    }

    override fun onCleared() {
        autoLockJob?.cancel()
        searchJob?.cancel()
        container.clipboard.cancel()
        container.session.lock()
        super.onCleared()
    }

    private fun HealthReport.withoutIgnored(ignored: Set<String>): HealthReport {
        if (ignored.isEmpty()) return this
        val remaining = issues.filterNot { it.entry.id in ignored }
        return copy(
            duplicateCount = remaining.count { it.duplicate },
            shortCount = remaining.count { it.short },
            expiredCount = remaining.count { it.expired },
            expiringSoonCount = remaining.count { it.expiringSoon },
            issues = remaining
        )
    }

    class Factory(private val application: Application) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            AppViewModel(application) as T
    }
}
