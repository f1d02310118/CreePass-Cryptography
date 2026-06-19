package com.razyntha.creepass.data.repository

import com.razyntha.creepass.data.db.EntryEntity

data class EntryDraft(
    val id: String? = null,
    val groupId: String,
    val title: String,
    val username: String,
    val password: String,
    val url: String? = null,
    val notes: String? = null,
    val expiresAt: Long? = null,
    val icon: String = "key",
    val tags: List<String> = emptyList()
)

enum class SortOrder { TITLE_ASC, TITLE_DESC, MODIFIED_NEWEST, MODIFIED_OLDEST, CREATED_NEWEST }
enum class ExpiryFilter { ALL, EXPIRED, EXPIRING_SOON, NEVER }

data class EntryQuery(
    val search: String = "",
    val groupId: String? = null,
    val tagId: String? = null,
    val expiry: ExpiryFilter = ExpiryFilter.ALL,
    val sortOrder: SortOrder = SortOrder.TITLE_ASC
)

data class HealthIssue(
    val entry: EntryEntity,
    val duplicate: Boolean = false,
    val short: Boolean = false,
    val expired: Boolean = false,
    val expiringSoon: Boolean = false
)

data class HealthReport(
    val totalEntries: Int,
    val duplicateCount: Int,
    val shortCount: Int,
    val expiredCount: Int,
    val expiringSoonCount: Int,
    val issues: List<HealthIssue>
)
