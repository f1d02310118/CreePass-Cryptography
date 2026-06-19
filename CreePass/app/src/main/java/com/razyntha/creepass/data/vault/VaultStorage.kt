package com.razyntha.creepass.data.vault

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

class VaultStorage(private val context: Context) {
    private val syncMutex = Mutex()
    private val root = File(context.noBackupFilesDir, "vaults").apply { mkdirs() }

    fun allocate(name: String): VaultRecord {
        val id = UUID.randomUUID().toString()
        val safeName = sanitizeName(name)
        val directory = File(root, id).apply { mkdirs() }
        return VaultRecord(
            id = id,
            name = name.trim(),
            dbPath = File(directory, "$safeName.crp").absolutePath,
            metaPath = File(directory, "$safeName.crp.meta").absolutePath,
            externalTreeUri = null,
            lastOpened = System.currentTimeMillis()
        )
    }

    fun readMeta(record: VaultRecord): VaultMeta = readMeta(File(record.metaPath))

    fun readMeta(file: File): VaultMeta = VaultMeta.fromJson(JSONObject(file.readText(Charsets.UTF_8)))

    fun writeMeta(record: VaultRecord, meta: VaultMeta) = writeMeta(File(record.metaPath), meta)

    fun writeMeta(file: File, meta: VaultMeta) {
        file.parentFile?.mkdirs()
        val temp = File(file.parentFile, "${file.name}.tmp")
        temp.writeText(meta.toJson().toString(2), Charsets.UTF_8)
        FileOutputStream(temp, true).fd.sync()
        check(temp.renameTo(file)) { "Gagal menyimpan metadata vault" }
    }

    suspend fun destinationHasVault(name: String, treeUri: Uri): Boolean = withContext(Dispatchers.IO) {
        val tree = DocumentFile.fromTreeUri(context, treeUri)
            ?: error("Folder tujuan tidak dapat dibuka")
        val fileName = "${sanitizeName(name)}.crp"
        tree.findFile(fileName) != null || tree.findFile("$fileName.meta") != null
    }

    suspend fun exportPair(
        record: VaultRecord,
        treeUri: Uri,
        overwrite: Boolean = true
    ): VaultRecord = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            context.contentResolver.takePersistableUriPermission(
                treeUri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
            val tree = DocumentFile.fromTreeUri(context, treeUri)
                ?: error("Folder tujuan tidak dapat dibuka")
            require(tree.canWrite()) { "Folder tujuan tidak dapat ditulis" }
            copyPairToDocument(
                tree = tree,
                databaseSource = File(record.dbPath),
                metadataSource = File(record.metaPath),
                overwrite = overwrite
            )
            record.copy(externalTreeUri = treeUri.toString())
        }
    }

    suspend fun syncExternal(record: VaultRecord): Result<Unit> = runCatching {
        val uri = record.externalTreeUri?.let(Uri::parse) ?: return@runCatching
        exportPair(record, uri)
    }

    suspend fun importFromTree(treeUri: Uri): VaultRecord = withContext(Dispatchers.IO) {
        context.contentResolver.takePersistableUriPermission(
            treeUri,
            android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
        )
        val tree = DocumentFile.fromTreeUri(context, treeUri) ?: error("Folder tidak dapat dibuka")
        val dbDoc = tree.listFiles().firstOrNull { it.isFile && it.name?.endsWith(".crp") == true }
            ?: error("Tidak ditemukan file .crp")
        val metaDoc = tree.findFile("${dbDoc.name}.meta")
            ?: error("File vault tidak valid atau rusak: .crp.meta tidak ditemukan")

        val baseName = dbDoc.name!!.removeSuffix(".crp")
        val record = allocate(baseName).copy(externalTreeUri = treeUri.toString())
        context.contentResolver.openInputStream(dbDoc.uri).use { input ->
            requireNotNull(input) { "File .crp tidak dapat dibaca" }
            File(record.dbPath).outputStream().use(input::copyTo)
        }
        context.contentResolver.openInputStream(metaDoc.uri).use { input ->
            requireNotNull(input) { "File .crp.meta tidak dapat dibaca" }
            File(record.metaPath).outputStream().use(input::copyTo)
        }
        // Validate JSON and cryptographic parameters before adding to recent vaults.
        readMeta(record)
        record
    }

    fun cleanup(record: VaultRecord) {
        File(record.dbPath).parentFile?.deleteRecursively()
    }

    private fun copyPairToDocument(
        tree: DocumentFile,
        databaseSource: File,
        metadataSource: File,
        overwrite: Boolean
    ) {
        require(databaseSource.exists()) { "File sumber tidak ditemukan: ${databaseSource.name}" }
        require(metadataSource.exists()) { "File sumber tidak ditemukan: ${metadataSource.name}" }

        val databaseName = databaseSource.name
        val metadataName = metadataSource.name
        val existingDatabase = tree.findFile(databaseName)
        val existingMetadata = tree.findFile(metadataName)
        if (!overwrite && (existingDatabase != null || existingMetadata != null)) {
            error("Vault dengan nama tersebut sudah ada")
        }

        val token = UUID.randomUUID().toString()
        var stagedDatabase: DocumentFile? = null
        var stagedMetadata: DocumentFile? = null
        var databaseBackup: DocumentFile? = null
        var metadataBackup: DocumentFile? = null
        var databasePromoted = false
        var metadataPromoted = false

        try {
            stagedDatabase = writeStagedDocument(
                tree, databaseSource, "$databaseName.$token.tmp"
            )
            stagedMetadata = writeStagedDocument(
                tree, metadataSource, "$metadataName.$token.tmp"
            )

            if (existingDatabase != null) {
                check(existingDatabase.renameTo("$databaseName.$token.bak")) {
                    "File $databaseName tidak dapat disiapkan untuk ditimpa"
                }
                databaseBackup = existingDatabase
            }
            if (existingMetadata != null) {
                check(existingMetadata.renameTo("$metadataName.$token.bak")) {
                    "File $metadataName tidak dapat disiapkan untuk ditimpa"
                }
                metadataBackup = existingMetadata
            }

            check(stagedDatabase.renameTo(databaseName)) { "Gagal menyimpan $databaseName" }
            databasePromoted = true
            check(stagedMetadata.renameTo(metadataName)) { "Gagal menyimpan $metadataName" }
            metadataPromoted = true

            databaseBackup?.delete()
            metadataBackup?.delete()
        } catch (error: Throwable) {
            if (databasePromoted) tree.findFile(databaseName)?.delete()
            if (metadataPromoted) tree.findFile(metadataName)?.delete()
            runCatching { databaseBackup?.renameTo(databaseName) }
            runCatching { metadataBackup?.renameTo(metadataName) }
            throw error
        } finally {
            if (!databasePromoted) runCatching { stagedDatabase?.delete() }
            if (!metadataPromoted) runCatching { stagedMetadata?.delete() }
        }
    }

    private fun writeStagedDocument(
        tree: DocumentFile,
        source: File,
        stagedName: String
    ): DocumentFile {
        val document = tree.createFile("application/octet-stream", stagedName)
            ?: error("Gagal membuat file sementara")
        try {
            context.contentResolver.openOutputStream(document.uri, "wt").use { output ->
                requireNotNull(output) { "Gagal membuka file tujuan" }
                source.inputStream().use { it.copyTo(output) }
                output.flush()
            }
            return document
        } catch (error: Throwable) {
            document.delete()
            throw error
        }
    }

    private fun sanitizeName(name: String): String {
        val cleaned = name.trim().replace(Regex("[^A-Za-z0-9._-]+"), "_").trim('_')
        return cleaned.ifBlank { "creepass_vault" }.take(80)
    }
}
