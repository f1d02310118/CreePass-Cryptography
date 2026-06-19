package com.razyntha.creepass.data.repository

import com.razyntha.creepass.data.db.EntryEntity
import org.json.JSONObject

internal fun EntryEntity.toSnapshotJson(): String = JSONObject().apply {
    put("id", id)
    put("group_id", group_id)
    put("title", title)
    put("username", username)
    put("password", password)
    put("url", url)
    put("notes", notes)
    put("expires_at", expires_at)
    put("created_at", created_at)
    put("modified_at", modified_at)
    put("is_deleted", is_deleted)
    put("icon", icon)
}.toString()

internal fun entryFromSnapshotJson(raw: String): EntryEntity {
    val json = JSONObject(raw)
    return EntryEntity(
        id = json.getString("id"),
        group_id = json.getString("group_id"),
        title = json.getString("title"),
        username = json.getString("username"),
        password = json.getString("password"),
        url = json.optString("url").takeIf { it.isNotBlank() && it != "null" },
        notes = json.optString("notes").takeIf { it.isNotBlank() && it != "null" },
        expires_at = if (json.isNull("expires_at")) null else json.getLong("expires_at"),
        created_at = json.optLong("created_at", json.getLong("modified_at")),
        modified_at = json.getLong("modified_at"),
        is_deleted = json.optBoolean("is_deleted", false),
        icon = json.optString("icon", "key")
    )
}
