package com.razyntha.creepass.data.vault

import android.util.Base64
import org.json.JSONObject

data class VaultRecord(
    val id: String,
    val name: String,
    val dbPath: String,
    val metaPath: String,
    val externalTreeUri: String?,
    val lastOpened: Long
) {
    fun toJson() = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("dbPath", dbPath)
        put("metaPath", metaPath)
        put("externalTreeUri", externalTreeUri)
        put("lastOpened", lastOpened)
    }

    companion object {
        fun fromJson(json: JSONObject) = VaultRecord(
            id = json.getString("id"),
            name = json.getString("name"),
            dbPath = json.getString("dbPath"),
            metaPath = json.getString("metaPath"),
            externalTreeUri = json.optString("externalTreeUri").takeIf { it.isNotBlank() && it != "null" },
            lastOpened = json.optLong("lastOpened", 0L)
        )
    }
}

data class VaultMeta(
    val version: Int = 1,
    val displayName: String,
    val salt: ByteArray,
    val pbkdf2Iterations: Int,
    val keyfileRequired: Boolean
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("version", version)
        put("display_name", displayName)
        put("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
        put("pbkdf2_iterations", pbkdf2Iterations)
        put("keyfile_required", keyfileRequired)
    }

    companion object {
        fun fromJson(json: JSONObject): VaultMeta {
            val version = json.optInt("version", 1)
            require(version == 1) { "Versi metadata vault belum didukung" }
            val salt = Base64.decode(json.getString("salt"), Base64.NO_WRAP)
            require(salt.size == 16) { "Salt metadata tidak valid" }
            val iterations = json.getInt("pbkdf2_iterations")
            require(iterations in 600_000..2_000_000) { "Jumlah iterasi metadata tidak valid" }
            return VaultMeta(
                version = version,
                displayName = json.optString("display_name", "CreePass Vault"),
                salt = salt,
                pbkdf2Iterations = iterations,
                keyfileRequired = json.optBoolean("keyfile_required", false)
            )
        }
    }
}
