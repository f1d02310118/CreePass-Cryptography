package com.razyntha.creepass.data.repository

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.razyntha.creepass.core.crypto.CryptoEngine
import com.razyntha.creepass.data.db.DatabaseFactory
import com.razyntha.creepass.data.db.GroupEntity
import com.razyntha.creepass.data.db.VaultMetadataEntity
import com.razyntha.creepass.data.vault.VaultMeta
import com.razyntha.creepass.data.vault.VaultRecord
import com.razyntha.creepass.data.vault.VaultRegistry
import com.razyntha.creepass.data.vault.VaultSession
import com.razyntha.creepass.data.vault.VaultStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class InvalidVaultException(message: String, cause: Throwable? = null) : Exception(message, cause)
class InvalidCredentialException : Exception("Password atau keyfile salah")

class VaultRepository(
    private val context: Context,
    private val registry: VaultRegistry,
    private val storage: VaultStorage,
    private val session: VaultSession
) {

    suspend fun destinationHasVault(name: String, treeUri: Uri): Boolean =
        storage.destinationHasVault(name, treeUri)

    fun recentVaults(): List<VaultRecord> {
        registry.pruneMissing()
        return registry.getAll()
    }

    suspend fun create(
        name: String,
        masterPassword: CharArray,
        keyfileDigest: ByteArray?,
        iterations: Int,
        destinationTree: Uri,
        overwrite: Boolean = false
    ): VaultRecord = withContext(Dispatchers.IO) {
        require(name.isNotBlank()) { "Nama vault wajib diisi" }
        require(masterPassword.isNotEmpty()) { "Master password wajib diisi" }
        val record = storage.allocate(name)
        val salt = CryptoEngine.generateSalt()
        val meta = VaultMeta(
            displayName = name.trim(),
            salt = salt,
            pbkdf2Iterations = iterations,
            keyfileRequired = keyfileDigest != null
        )
        var key: ByteArray? = null
        var database: com.razyntha.creepass.data.db.CreePassDatabase? = null
        try {
            storage.writeMeta(record, meta)
            val derivedKey = CryptoEngine.deriveKeyWithDigest(masterPassword, salt, iterations, keyfileDigest)
            key = derivedKey
            val openedDatabase = DatabaseFactory.open(context, File(record.dbPath), derivedKey)
            database = openedDatabase
            val vaultId = UUID.randomUUID().toString()
            val now = System.currentTimeMillis()
            openedDatabase.withTransaction {
                openedDatabase.vaultMetadataDao().insert(
                    VaultMetadataEntity(vaultId, now, salt.copyOf(), iterations)
                )
                openedDatabase.groupDao().insert(
                    GroupEntity(
                        id = UUID.randomUUID().toString(),
                        vault_id = vaultId,
                        name = "Umum",
                        icon = "folder",
                        parent_id = null,
                        created_at = now
                    )
                )
                openedDatabase.groupDao().insert(
                    GroupEntity(
                        id = UUID.randomUUID().toString(),
                        vault_id = vaultId,
                        name = "__recycle_bin__",
                        icon = "delete",
                        parent_id = null,
                        created_at = now
                    )
                )
            }
            val exported = storage.exportPair(record, destinationTree, overwrite)
                .copy(lastOpened = System.currentTimeMillis())
            registry.upsert(exported)
            session.open(exported, openedDatabase, derivedKey)
            database = null // ownership transferred to session
            exported
        } catch (error: Throwable) {
            runCatching { database?.close() }
            storage.cleanup(record)
            throw error
        } finally {
            CryptoEngine.purge(key, salt)
            masterPassword.fill('\u0000')
            keyfileDigest?.fill(0)
        }
    }

    suspend fun unlock(
        record: VaultRecord,
        masterPassword: CharArray,
        keyfileDigest: ByteArray?
    ): VaultRecord = withContext(Dispatchers.IO) {
        val meta = try {
            if (!File(record.dbPath).exists() || !File(record.metaPath).exists()) {
                throw InvalidVaultException("File vault tidak valid atau rusak")
            }
            storage.readMeta(record)
        } catch (error: InvalidVaultException) {
            throw error
        } catch (error: Throwable) {
            throw InvalidVaultException("File vault tidak valid atau rusak", error)
        }

        var key: ByteArray? = null
        var database: com.razyntha.creepass.data.db.CreePassDatabase? = null
        try {
            if (meta.keyfileRequired && keyfileDigest == null) throw InvalidCredentialException()
            val derivedKey = CryptoEngine.deriveKeyWithDigest(
                masterPassword, meta.salt, meta.pbkdf2Iterations, keyfileDigest
            )
            key = derivedKey
            val openedDatabase = DatabaseFactory.open(context, File(record.dbPath), derivedKey)
            database = openedDatabase
            val internalMeta = openedDatabase.vaultMetadataDao().get()
                ?: throw InvalidVaultException("Metadata internal vault hilang")
            if (!internalMeta.salt.contentEquals(meta.salt) || internalMeta.pbkdf2_iterations != meta.pbkdf2Iterations) {
                throw InvalidVaultException("Metadata vault tidak konsisten")
            }
            val opened = record.copy(lastOpened = System.currentTimeMillis())
            registry.upsert(opened)
            session.open(opened, openedDatabase, derivedKey)
            database = null
            opened
        } catch (error: InvalidVaultException) {
            database?.close()
            throw error
        } catch (_: InvalidCredentialException) {
            database?.close()
            throw InvalidCredentialException()
        } catch (_: Throwable) {
            database?.close()
            throw InvalidCredentialException()
        } finally {
            CryptoEngine.purge(key)
            masterPassword.fill('\u0000')
            keyfileDigest?.fill(0)
        }
    }

    suspend fun import(treeUri: Uri): VaultRecord = withContext(Dispatchers.IO) {
        val record = try {
            storage.importFromTree(treeUri)
        } catch (error: Throwable) {
            throw InvalidVaultException(error.message ?: "File vault tidak valid atau rusak", error)
        }
        registry.upsert(record)
        record
    }

    suspend fun export(treeUri: Uri): VaultRecord = withContext(Dispatchers.IO) {
        val record = session.record ?: error("Vault belum dibuka")
        val database = session.database ?: error("Vault belum dibuka")
        database.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").close()
        val updated = storage.exportPair(record, treeUri).copy(lastOpened = record.lastOpened)
        registry.upsert(updated)
        updated
    }

    suspend fun syncCurrent(): Result<Unit> = withContext(Dispatchers.IO) {
        val record = session.record ?: return@withContext Result.success(Unit)
        val database = session.database ?: return@withContext Result.success(Unit)
        runCatching { database.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").close() }
        storage.syncExternal(record)
    }

    suspend fun changeMasterPassword(
        oldPassword: CharArray,
        newPassword: CharArray,
        keyfileDigest: ByteArray?,
        newIterations: Int
    ) = withContext(Dispatchers.IO) {
        val record = session.record ?: error("Vault belum dibuka")
        session.database ?: error("Vault belum dibuka")
        val oldMeta = storage.readMeta(record)
        var derivedOld: ByteArray? = null
        var currentKey: ByteArray? = null
        var newKey: ByteArray? = null
        var workingDatabase: com.razyntha.creepass.data.db.CreePassDatabase? = null
        var reopenedDatabase: com.razyntha.creepass.data.db.CreePassDatabase? = null
        val newSalt = CryptoEngine.generateSalt()
        val dbFile = File(record.dbPath)
        val metaFile = File(record.metaPath)
        val dbBackup = File(record.dbPath + ".rekey.bak")
        val metaBackup = File(record.metaPath + ".rekey.bak")

        try {
            derivedOld = CryptoEngine.deriveKeyWithDigest(
                oldPassword,
                oldMeta.salt,
                oldMeta.pbkdf2Iterations,
                keyfileDigest
            )
            val oldKey = session.currentKeyCopy() ?: error("Kunci sesi tidak tersedia")
            currentKey = oldKey
            if (!CryptoEngine.constantTimeEquals(derivedOld, oldKey)) {
                throw InvalidCredentialException()
            }

            // Close Room before copying so the recovery files are a consistent database image.
            session.lock()
            dbFile.copyTo(dbBackup, overwrite = true)
            metaFile.copyTo(metaBackup, overwrite = true)

            val replacementKey = CryptoEngine.deriveKeyWithDigest(
                newPassword,
                newSalt,
                newIterations,
                keyfileDigest
            )
            newKey = replacementKey
            val rekeyDatabase = DatabaseFactory.open(context, dbFile, oldKey)
            workingDatabase = rekeyDatabase
            rekeyDatabase.openHelper.writableDatabase.execSQL(
                "PRAGMA rekey = \"${CryptoEngine.rawKeyLiteral(replacementKey)}\""
            )
            val metadata = rekeyDatabase.vaultMetadataDao().get()
                ?: error("Metadata vault hilang")
            rekeyDatabase.vaultMetadataDao().updateCrypto(
                metadata.id,
                newSalt,
                newIterations
            )
            rekeyDatabase.close()
            workingDatabase = null

            storage.writeMeta(
                record,
                oldMeta.copy(salt = newSalt.copyOf(), pbkdf2Iterations = newIterations)
            )
            val reopened = DatabaseFactory.open(context, dbFile, replacementKey)
            reopenedDatabase = reopened
            session.open(record, reopened, replacementKey)
            reopenedDatabase = null // ownership transferred to session

            // A failed external update is treated as a failed password change and rolls back.
            storage.syncExternal(record).getOrThrow()
            dbBackup.delete()
            metaBackup.delete()
        } catch (error: Throwable) {
            runCatching { workingDatabase?.close() }
            runCatching { reopenedDatabase?.close() }
            session.lock()

            if (dbBackup.exists()) dbBackup.copyTo(dbFile, overwrite = true)
            if (metaBackup.exists()) metaBackup.copyTo(metaFile, overwrite = true)
            dbBackup.delete()
            metaBackup.delete()

            currentKey?.let { oldKey ->
                runCatching {
                    val restored = DatabaseFactory.open(context, dbFile, oldKey)
                    session.open(record, restored, oldKey)
                }
            }
            throw error
        } finally {
            CryptoEngine.purge(derivedOld, currentKey, newKey, newSalt)
            oldPassword.fill('\u0000')
            newPassword.fill('\u0000')
            keyfileDigest?.fill(0)
        }
    }

    fun removeRecent(id: String) = registry.remove(id)

    fun lock() = session.lock()
}
