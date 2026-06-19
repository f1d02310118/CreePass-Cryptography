package com.razyntha.creepass.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.razyntha.creepass.core.crypto.CryptoEngine
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import java.io.File

@Database(
    entities = [
        VaultMetadataEntity::class,
        GroupEntity::class,
        EntryEntity::class,
        EntryHistoryEntity::class,
        TagEntity::class,
        EntryTagXrefEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class CreePassDatabase : RoomDatabase() {
    abstract fun vaultMetadataDao(): VaultMetadataDao
    abstract fun groupDao(): GroupDao
    abstract fun entryDao(): EntryDao
    abstract fun entryHistoryDao(): EntryHistoryDao
    abstract fun tagDao(): TagDao
}

object DatabaseFactory {
    fun open(context: Context, file: File, key: ByteArray): CreePassDatabase {
        file.parentFile?.mkdirs()
        val passphrase = CryptoEngine.rawKeyBytes(key)
        val factory = SupportOpenHelperFactory(passphrase, null, false)
        val database = Room.databaseBuilder(
            context.applicationContext,
            CreePassDatabase::class.java,
            file.absolutePath
        )
            .openHelperFactory(factory)
            .setJournalMode(RoomDatabase.JournalMode.TRUNCATE)
            .build()

        // Force opening now so wrong passwords fail during unlock rather than later.
        val writable = database.openHelper.writableDatabase
        writable.execSQL("PRAGMA foreign_keys = ON")
        writable.execSQL("PRAGMA cipher_memory_security = ON")
        writable.query("PRAGMA cipher_version").use { cursor ->
            check(cursor.moveToFirst() && cursor.getString(0).isNotBlank()) {
                "SQLCipher is not active"
            }
        }
        return database
    }
}
