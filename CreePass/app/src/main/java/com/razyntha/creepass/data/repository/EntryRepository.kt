package com.razyntha.creepass.data.repository

import androidx.room.withTransaction
import com.razyntha.creepass.data.db.CreePassDatabase
import com.razyntha.creepass.data.db.EntryEntity
import com.razyntha.creepass.data.db.EntryHistoryEntity
import com.razyntha.creepass.data.db.EntryTagXrefEntity
import com.razyntha.creepass.data.db.EntryWithTags
import com.razyntha.creepass.data.db.GroupEntity
import com.razyntha.creepass.data.db.TagEntity
import java.util.UUID

class EntryRepository(
    private val database: CreePassDatabase,
    private val afterMutation: suspend () -> Unit
) {
    private val entries = database.entryDao()
    private val history = database.entryHistoryDao()
    private val tags = database.tagDao()
    private val groups = database.groupDao()

    suspend fun query(query: EntryQuery): List<EntryEntity> {
        val all = if (query.search.isNotBlank()) {
            entries.search(query.search.trim())
        } else {
            entries.getAllActive()
        }
        val groupIds = query.groupId?.let { descendantIds(it).toSet() }
        val byTag = query.tagId?.let { tags.getEntryIdsForTag(it).toSet() }
        val now = System.currentTimeMillis()
        val inThirtyDays = now + 30L * 24 * 60 * 60 * 1000
        val filtered = all.filter { entry ->
            val groupOk = groupIds == null || entry.group_id in groupIds
            val tagOk = byTag == null || entry.id in byTag
            val expiryOk = when (query.expiry) {
                ExpiryFilter.ALL -> true
                ExpiryFilter.EXPIRED -> entry.expires_at?.let { it < now } == true
                ExpiryFilter.EXPIRING_SOON -> entry.expires_at?.let { it in now..inThirtyDays } == true
                ExpiryFilter.NEVER -> entry.expires_at == null
            }
            groupOk && tagOk && expiryOk
        }
        return when (query.sortOrder) {
            SortOrder.TITLE_ASC -> filtered.sortedBy { it.title.lowercase() }
            SortOrder.TITLE_DESC -> filtered.sortedByDescending { it.title.lowercase() }
            SortOrder.MODIFIED_NEWEST -> filtered.sortedByDescending(EntryEntity::modified_at)
            SortOrder.MODIFIED_OLDEST -> filtered.sortedBy(EntryEntity::modified_at)
            SortOrder.CREATED_NEWEST -> filtered.sortedByDescending(EntryEntity::created_at)
        }
    }

    suspend fun get(id: String): EntryWithTags? = tags.getEntryWithTags(id)

    suspend fun getRecycleBin(): List<EntryEntity> = entries.getRecycleBin()

    suspend fun create(draft: EntryDraft): String {
        require(draft.title.isNotBlank()) { "Judul wajib diisi" }
        require(groups.getById(draft.groupId)?.is_deleted == false) { "Group tidak ditemukan" }
        val now = System.currentTimeMillis()
        val id = UUID.randomUUID().toString()
        database.withTransaction {
            entries.insert(
                EntryEntity(
                    id = id,
                    group_id = draft.groupId,
                    title = draft.title.trim(),
                    username = draft.username,
                    password = draft.password,
                    url = draft.url?.trim()?.takeIf(String::isNotBlank),
                    notes = draft.notes?.takeIf(String::isNotBlank),
                    expires_at = draft.expiresAt,
                    created_at = now,
                    modified_at = now,
                    is_deleted = false,
                    icon = draft.icon.ifBlank { "key" }
                )
            )
            replaceTags(id, draft.tags)
        }
        afterMutation()
        return id
    }

    suspend fun update(draft: EntryDraft): Boolean {
        require(draft.title.isNotBlank()) { "Judul wajib diisi" }
        require(groups.getById(draft.groupId)?.is_deleted == false) { "Group tidak ditemukan" }
        val id = requireNotNull(draft.id)
        val existing = entries.getById(id) ?: error("Entry tidak ditemukan")
        val currentTagNames = tags.getEntryWithTags(id)?.tags?.map { it.name.lowercase() }?.sorted().orEmpty()
        val newTagNames = draft.tags.map(String::trim).filter(String::isNotBlank).map(String::lowercase).distinct().sorted()
        val candidate = existing.copy(
            group_id = draft.groupId,
            title = draft.title.trim(),
            username = draft.username,
            password = draft.password,
            url = draft.url?.trim()?.takeIf(String::isNotBlank),
            notes = draft.notes?.takeIf(String::isNotBlank),
            expires_at = draft.expiresAt,
            icon = draft.icon.ifBlank { "key" }
        )
        if (candidate == existing && currentTagNames == newTagNames) return false

        database.withTransaction {
            saveSnapshot(existing)
            entries.update(candidate.copy(modified_at = System.currentTimeMillis()))
            replaceTags(id, draft.tags)
        }
        afterMutation()
        return true
    }

    suspend fun softDelete(id: String) {
        entries.softDelete(id, System.currentTimeMillis())
        afterMutation()
    }

    suspend fun restore(id: String) {
        database.withTransaction {
            val entry = entries.getById(id) ?: error("Entry tidak ditemukan")
            val originalGroup = groups.getById(entry.group_id)
            val target = if (originalGroup != null && !originalGroup.is_deleted) {
                originalGroup.id
            } else {
                groups.getRootGroups().firstOrNull()?.id ?: run {
                    val vaultId = database.vaultMetadataDao().get()?.id
                        ?: error("Metadata vault hilang")
                    val recoveredId = UUID.randomUUID().toString()
                    groups.insert(
                        GroupEntity(
                            id = recoveredId,
                            vault_id = vaultId,
                            name = "Dipulihkan",
                            icon = "folder",
                            parent_id = null,
                            created_at = System.currentTimeMillis()
                        )
                    )
                    recoveredId
                }
            }
            entries.restore(id, target, System.currentTimeMillis())
        }
        afterMutation()
    }

    suspend fun hardDelete(id: String) {
        val entry = entries.getById(id) ?: return
        require(entry.is_deleted) { "Penghapusan permanen hanya dari Recycle Bin" }
        entries.hardDelete(entry)
        afterMutation()
    }

    suspend fun emptyRecycleBin() {
        entries.emptyRecycleBin()
        afterMutation()
    }

    suspend fun move(id: String, groupId: String) {
        val group = groups.getById(groupId) ?: error("Group tidak ditemukan")
        require(!group.is_deleted && group.name != "__recycle_bin__")
        entries.move(id, groupId, System.currentTimeMillis())
        afterMutation()
    }

    suspend fun history(entryId: String): List<EntryHistoryEntity> = history.getHistory(entryId)

    suspend fun restoreHistory(historyId: String) {
        val snapshotRecord = history.getById(historyId) ?: error("Riwayat tidak ditemukan")
        val current = entries.getById(snapshotRecord.entry_id) ?: error("Entry tidak ditemukan")
        val snapshot = entryFromSnapshotJson(snapshotRecord.snapshot)
        database.withTransaction {
            saveSnapshot(current)
            entries.update(
                snapshot.copy(
                    id = current.id,
                    created_at = current.created_at,
                    modified_at = System.currentTimeMillis(),
                    is_deleted = current.is_deleted
                )
            )
        }
        afterMutation()
    }

    suspend fun health(): HealthReport {
        val all = entries.getAllActive()
        val duplicatePasswords = all.groupBy(EntryEntity::password)
            .filter { (password, matches) -> password.isNotEmpty() && matches.size > 1 }
            .keys
        val now = System.currentTimeMillis()
        val soon = now + 30L * 24 * 60 * 60 * 1000
        val issues = all.mapNotNull { entry ->
            val duplicate = entry.password in duplicatePasswords
            val short = entry.password.length < 8
            val expired = entry.expires_at?.let { it < now } == true
            val expiring = entry.expires_at?.let { it in now..soon } == true
            if (duplicate || short || expired || expiring) {
                HealthIssue(entry, duplicate, short, expired, expiring)
            } else null
        }
        return HealthReport(
            totalEntries = all.size,
            duplicateCount = issues.count(HealthIssue::duplicate),
            shortCount = issues.count(HealthIssue::short),
            expiredCount = issues.count(HealthIssue::expired),
            expiringSoonCount = issues.count(HealthIssue::expiringSoon),
            issues = issues
        )
    }

    private suspend fun saveSnapshot(entry: EntryEntity) {
        history.insert(
            EntryHistoryEntity(
                id = UUID.randomUUID().toString(),
                entry_id = entry.id,
                snapshot = entry.toSnapshotJson(),
                modified_at = entry.modified_at
            )
        )
        val count = history.countForEntry(entry.id)
        if (count > 50) history.deleteOldest(entry.id, count - 50)
    }

    private suspend fun replaceTags(entryId: String, names: List<String>) {
        tags.deleteAllXrefForEntry(entryId)
        names.map(String::trim).filter(String::isNotBlank).distinctBy(String::lowercase).forEach { name ->
            var tag = tags.getByName(name)
            if (tag == null) {
                tag = TagEntity(UUID.randomUUID().toString(), name, "#7B2FBE")
                tags.insert(tag)
                tag = tags.getByName(name) ?: tag
            }
            tags.insertXref(EntryTagXrefEntity(entryId, tag.id))
        }
    }

    private suspend fun descendantIds(rootId: String): List<String> {
        val all = groups.getAllActive()
        val result = mutableSetOf(rootId)
        var changed: Boolean
        do {
            changed = false
            all.forEach { group ->
                if (group.parent_id in result && result.add(group.id)) changed = true
            }
        } while (changed)
        return result.toList()
    }
}
