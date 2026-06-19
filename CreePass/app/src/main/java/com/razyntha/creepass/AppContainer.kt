package com.razyntha.creepass

import android.content.Context
import com.razyntha.creepass.core.security.ClipboardGuard
import com.razyntha.creepass.core.security.SettingsStore
import com.razyntha.creepass.data.repository.EntryRepository
import com.razyntha.creepass.data.repository.GroupRepository
import com.razyntha.creepass.data.repository.VaultRepository
import com.razyntha.creepass.data.vault.VaultRegistry
import com.razyntha.creepass.data.vault.VaultSession
import com.razyntha.creepass.data.vault.VaultStorage

class AppContainer(context: Context) {
    val settings = SettingsStore(context)
    val clipboard = ClipboardGuard(context)
    val session = VaultSession()
    private val registry = VaultRegistry(context)
    private val storage = VaultStorage(context)
    val vaultRepository = VaultRepository(context, registry, storage, session)

    fun entryRepository(): EntryRepository {
        val database = session.database ?: error("Vault belum dibuka")
        return EntryRepository(database) { vaultRepository.syncCurrent().getOrThrow() }
    }

    fun groupRepository(): GroupRepository {
        val database = session.database ?: error("Vault belum dibuka")
        return GroupRepository(database) { vaultRepository.syncCurrent().getOrThrow() }
    }
}
