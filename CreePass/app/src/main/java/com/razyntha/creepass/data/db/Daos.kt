package com.razyntha.creepass.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface VaultMetadataDao {
    @Query("SELECT * FROM vault_metadata LIMIT 1")
    suspend fun get(): VaultMetadataEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(metadata: VaultMetadataEntity)

    @Query("UPDATE vault_metadata SET salt = :salt, pbkdf2_iterations = :iterations WHERE id = :id")
    suspend fun updateCrypto(id: String, salt: ByteArray, iterations: Int)
}

@Dao
interface GroupDao {
    @Query("SELECT * FROM group_entity WHERE is_deleted = 0 AND name != '__recycle_bin__' ORDER BY name COLLATE NOCASE")
    fun observeActive(): Flow<List<GroupEntity>>

    @Query("SELECT * FROM group_entity WHERE is_deleted = 0 AND name != '__recycle_bin__' ORDER BY name COLLATE NOCASE")
    suspend fun getAllActive(): List<GroupEntity>

    @Query("SELECT * FROM group_entity ORDER BY name COLLATE NOCASE")
    suspend fun getAllIncludingDeleted(): List<GroupEntity>

    @Query("SELECT * FROM group_entity WHERE parent_id IS NULL AND is_deleted = 0 AND name != '__recycle_bin__' ORDER BY name COLLATE NOCASE")
    suspend fun getRootGroups(): List<GroupEntity>

    @Query("SELECT * FROM group_entity WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): GroupEntity?

    @Query("SELECT * FROM group_entity WHERE name = '__recycle_bin__' LIMIT 1")
    suspend fun getRecycleBin(): GroupEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(group: GroupEntity)

    @Update
    suspend fun update(group: GroupEntity)

    @Query("UPDATE group_entity SET is_deleted = 1 WHERE id IN (:ids)")
    suspend fun markDeleted(ids: List<String>)

    @Query("UPDATE group_entity SET is_deleted = 0 WHERE id = :id")
    suspend fun restore(id: String)

    @Delete
    suspend fun hardDelete(group: GroupEntity)
}

@Dao
interface EntryDao {
    @Query("SELECT * FROM entry_entity WHERE is_deleted = 0 ORDER BY title COLLATE NOCASE ASC")
    fun observeAllActive(): Flow<List<EntryEntity>>

    @Query("SELECT * FROM entry_entity WHERE is_deleted = 0")
    suspend fun getAllActive(): List<EntryEntity>

    @Query("SELECT * FROM entry_entity WHERE is_deleted = 1 ORDER BY modified_at DESC")
    suspend fun getRecycleBin(): List<EntryEntity>

    @Query("SELECT * FROM entry_entity WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): EntryEntity?

    @Query("SELECT * FROM entry_entity WHERE group_id = :groupId AND is_deleted = 0")
    suspend fun getByGroup(groupId: String): List<EntryEntity>

    @Query("SELECT * FROM entry_entity WHERE group_id IN (:groupIds) AND is_deleted = 0")
    suspend fun getByGroups(groupIds: List<String>): List<EntryEntity>

    @Query("""
        SELECT * FROM entry_entity
        WHERE is_deleted = 0 AND (
            title LIKE '%' || :query || '%' COLLATE NOCASE OR
            username LIKE '%' || :query || '%' COLLATE NOCASE OR
            COALESCE(url, '') LIKE '%' || :query || '%' COLLATE NOCASE OR
            COALESCE(notes, '') LIKE '%' || :query || '%' COLLATE NOCASE
        )
    """)
    suspend fun search(query: String): List<EntryEntity>

    @Query("SELECT * FROM entry_entity WHERE is_deleted = 0 AND expires_at IS NOT NULL AND expires_at < :now")
    suspend fun getExpired(now: Long): List<EntryEntity>

    @Query("SELECT * FROM entry_entity WHERE is_deleted = 0 AND expires_at BETWEEN :from AND :to")
    suspend fun getExpiring(from: Long, to: Long): List<EntryEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entry: EntryEntity)

    @Update
    suspend fun update(entry: EntryEntity)

    @Query("UPDATE entry_entity SET is_deleted = 1, modified_at = :now WHERE id = :id")
    suspend fun softDelete(id: String, now: Long)

    @Query("UPDATE entry_entity SET is_deleted = 1, modified_at = :now WHERE group_id IN (:groupIds)")
    suspend fun softDeleteByGroups(groupIds: List<String>, now: Long)

    @Delete
    suspend fun hardDelete(entry: EntryEntity)

    @Query("DELETE FROM entry_entity WHERE is_deleted = 1")
    suspend fun emptyRecycleBin()

    @Query("UPDATE entry_entity SET is_deleted = 0, group_id = :groupId, modified_at = :now WHERE id = :id")
    suspend fun restore(id: String, groupId: String, now: Long)

    @Query("UPDATE entry_entity SET group_id = :groupId, modified_at = :now WHERE id = :id")
    suspend fun move(id: String, groupId: String, now: Long)
}

@Dao
interface EntryHistoryDao {
    @Query("SELECT * FROM entry_history WHERE entry_id = :entryId ORDER BY modified_at DESC")
    suspend fun getHistory(entryId: String): List<EntryHistoryEntity>

    @Query("SELECT * FROM entry_history WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): EntryHistoryEntity?

    @Insert
    suspend fun insert(history: EntryHistoryEntity)

    @Query("SELECT COUNT(*) FROM entry_history WHERE entry_id = :entryId")
    suspend fun countForEntry(entryId: String): Int

    @Query("""
        DELETE FROM entry_history WHERE id IN (
            SELECT id FROM entry_history WHERE entry_id = :entryId
            ORDER BY modified_at ASC LIMIT :count
        )
    """)
    suspend fun deleteOldest(entryId: String, count: Int)

    @Query("DELETE FROM entry_history WHERE entry_id = :entryId")
    suspend fun clearForEntry(entryId: String)
}

@Dao
interface TagDao {
    @Query("SELECT * FROM tag_entity ORDER BY name COLLATE NOCASE ASC")
    suspend fun getAll(): List<TagEntity>

    @Query("SELECT * FROM tag_entity WHERE name = :name COLLATE NOCASE LIMIT 1")
    suspend fun getByName(name: String): TagEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(tag: TagEntity): Long

    @Delete
    suspend fun delete(tag: TagEntity)

    @Transaction
    @Query("SELECT * FROM entry_entity WHERE id = :entryId LIMIT 1")
    suspend fun getEntryWithTags(entryId: String): EntryWithTags?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertXref(xref: EntryTagXrefEntity)

    @Query("DELETE FROM entry_tag_xref WHERE entry_id = :entryId AND tag_id = :tagId")
    suspend fun deleteXref(entryId: String, tagId: String)

    @Query("DELETE FROM entry_tag_xref WHERE entry_id = :entryId")
    suspend fun deleteAllXrefForEntry(entryId: String)

    @Query("SELECT tag_id FROM entry_tag_xref WHERE entry_id = :entryId")
    suspend fun getTagIdsForEntry(entryId: String): List<String>

    @Query("SELECT entry_id FROM entry_tag_xref WHERE tag_id = :tagId")
    suspend fun getEntryIdsForTag(tagId: String): List<String>
}
