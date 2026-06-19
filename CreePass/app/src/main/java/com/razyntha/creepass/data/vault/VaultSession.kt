package com.razyntha.creepass.data.vault

import com.razyntha.creepass.core.crypto.CryptoEngine
import com.razyntha.creepass.data.db.CreePassDatabase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class VaultSession {
    private var key: ByteArray? = null
    var database: CreePassDatabase? = null
        private set
    var record: VaultRecord? = null
        private set

    private val _isUnlocked = MutableStateFlow(false)
    val isUnlocked: StateFlow<Boolean> = _isUnlocked.asStateFlow()

    @Synchronized
    fun open(record: VaultRecord, database: CreePassDatabase, key: ByteArray) {
        lock()
        this.record = record
        this.database = database
        this.key = key.copyOf()
        _isUnlocked.value = true
    }

    @Synchronized
    fun currentKeyCopy(): ByteArray? = key?.copyOf()

    @Synchronized
    fun replaceKey(newKey: ByteArray) {
        key?.fill(0)
        key = newKey.copyOf()
    }

    @Synchronized
    fun replaceDatabase(database: CreePassDatabase) {
        this.database?.close()
        this.database = database
    }

    @Synchronized
    fun lock() {
        runCatching { database?.close() }
        database = null
        record = null
        CryptoEngine.purge(key)
        key = null
        _isUnlocked.value = false
    }
}
