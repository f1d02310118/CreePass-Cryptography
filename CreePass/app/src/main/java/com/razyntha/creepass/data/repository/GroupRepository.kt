package com.razyntha.creepass.data.repository

import androidx.room.withTransaction
import com.razyntha.creepass.data.db.CreePassDatabase
import com.razyntha.creepass.data.db.GroupEntity
import java.util.UUID

class GroupRepository(
    private val database: CreePassDatabase,
    private val afterMutation: suspend () -> Unit
) {
    private val groups = database.groupDao()
    private val entries = database.entryDao()

    suspend fun all(): List<GroupEntity> = groups.getAllActive()

    suspend fun get(id: String): GroupEntity? = groups.getById(id)

    suspend fun create(vaultId: String, name: String, icon: String, parentId: String?): String {
        require(name.isNotBlank()) { "Nama group wajib diisi" }
        require(name != "__recycle_bin__") { "Nama group dicadangkan" }
        if (parentId != null) require(groups.getById(parentId)?.is_deleted == false) { "Parent tidak valid" }
        val id = UUID.randomUUID().toString()
        groups.insert(
            GroupEntity(
                id = id,
                vault_id = vaultId,
                name = name.trim(),
                icon = icon.ifBlank { "folder" },
                parent_id = parentId,
                created_at = System.currentTimeMillis()
            )
        )
        afterMutation()
        return id
    }

    suspend fun update(id: String, name: String, icon: String, parentId: String?) {
        val current = groups.getById(id) ?: error("Group tidak ditemukan")
        require(current.name != "__recycle_bin__") { "Recycle Bin tidak dapat diedit" }
        require(name.isNotBlank() && name != "__recycle_bin__")
        require(parentId != id) { "Group tidak dapat menjadi parent dirinya sendiri" }
        if (parentId != null) {
            require(groups.getById(parentId)?.is_deleted == false) { "Parent tidak valid" }
        }
        val descendants = descendantIds(id)
        require(parentId !in descendants) { "Group tidak dapat dipindah ke child-nya" }
        groups.update(current.copy(name = name.trim(), icon = icon, parent_id = parentId))
        afterMutation()
    }

    suspend fun delete(id: String) {
        val group = groups.getById(id) ?: return
        require(group.name != "__recycle_bin__") { "Recycle Bin tidak dapat dihapus" }
        val ids = descendantIds(id).toList()
        database.withTransaction {
            entries.softDeleteByGroups(ids, System.currentTimeMillis())
            groups.markDeleted(ids)
        }
        afterMutation()
    }

    suspend fun descendantIds(id: String): Set<String> {
        val all = groups.getAllIncludingDeleted().filterNot(GroupEntity::is_deleted)
        val result = mutableSetOf(id)
        var changed: Boolean
        do {
            changed = false
            all.forEach { group ->
                if (group.parent_id in result && result.add(group.id)) changed = true
            }
        } while (changed)
        return result
    }
}
