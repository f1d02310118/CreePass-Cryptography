package com.razyntha.creepass.data.db

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Junction
import androidx.room.PrimaryKey
import androidx.room.Relation

@Entity(tableName = "vault_metadata")
data class VaultMetadataEntity(
    @PrimaryKey val id: String,
    val created_at: Long,
    val salt: ByteArray,
    val pbkdf2_iterations: Int
)

@Entity(
    tableName = "group_entity",
    foreignKeys = [
        ForeignKey(
            entity = VaultMetadataEntity::class,
            parentColumns = ["id"],
            childColumns = ["vault_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = GroupEntity::class,
            parentColumns = ["id"],
            childColumns = ["parent_id"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("parent_id"), Index("vault_id"), Index("is_deleted")]
)
data class GroupEntity(
    @PrimaryKey val id: String,
    val vault_id: String,
    val name: String,
    val icon: String,
    val parent_id: String?,
    val created_at: Long,
    /** Logical deletion preserves entry.group_id for recycle-bin restoration. */
    val is_deleted: Boolean = false
)

@Entity(
    tableName = "entry_entity",
    foreignKeys = [
        ForeignKey(
            entity = GroupEntity::class,
            parentColumns = ["id"],
            childColumns = ["group_id"],
            onDelete = ForeignKey.NO_ACTION
        )
    ],
    indices = [Index("group_id"), Index("is_deleted"), Index("modified_at"), Index("created_at")]
)
data class EntryEntity(
    @PrimaryKey val id: String,
    val group_id: String,
    val title: String,
    val username: String,
    val password: String,
    val url: String?,
    val notes: String?,
    val expires_at: Long?,
    val created_at: Long,
    val modified_at: Long,
    val is_deleted: Boolean,
    val icon: String
)

@Entity(
    tableName = "entry_history",
    foreignKeys = [
        ForeignKey(
            entity = EntryEntity::class,
            parentColumns = ["id"],
            childColumns = ["entry_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("entry_id")]
)
data class EntryHistoryEntity(
    @PrimaryKey val id: String,
    val entry_id: String,
    val snapshot: String,
    val modified_at: Long
)

@Entity(
    tableName = "tag_entity",
    indices = [Index(value = ["name"], unique = true)]
)
data class TagEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(collate = ColumnInfo.NOCASE) val name: String,
    val color: String
)

@Entity(
    tableName = "entry_tag_xref",
    primaryKeys = ["entry_id", "tag_id"],
    foreignKeys = [
        ForeignKey(
            entity = EntryEntity::class,
            parentColumns = ["id"],
            childColumns = ["entry_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = TagEntity::class,
            parentColumns = ["id"],
            childColumns = ["tag_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("tag_id")]
)
data class EntryTagXrefEntity(
    val entry_id: String,
    val tag_id: String
)

data class EntryWithTags(
    @Embedded val entry: EntryEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(
            value = EntryTagXrefEntity::class,
            parentColumn = "entry_id",
            entityColumn = "tag_id"
        )
    )
    val tags: List<TagEntity>
)
