package com.razyntha.creepass.data.vault

import android.content.Context
import org.json.JSONArray

class VaultRegistry(context: Context) {
    private val prefs = context.getSharedPreferences("creepass_recent_vaults", Context.MODE_PRIVATE)

    fun getAll(): List<VaultRecord> {
        val raw = prefs.getString(KEY, "[]") ?: "[]"
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) add(VaultRecord.fromJson(array.getJSONObject(index)))
            }
        }.getOrElse { emptyList() }
    }

    fun upsert(record: VaultRecord) {
        val list = getAll().filterNot { it.id == record.id }.toMutableList()
        list.add(0, record)
        save(list.take(20))
    }

    fun remove(id: String) = save(getAll().filterNot { it.id == id })

    fun pruneMissing() {
        save(getAll().filter { java.io.File(it.dbPath).exists() && java.io.File(it.metaPath).exists() })
    }

    private fun save(records: List<VaultRecord>) {
        val array = JSONArray()
        records.forEach { array.put(it.toJson()) }
        prefs.edit().putString(KEY, array.toString()).apply()
    }

    companion object { private const val KEY = "vaults" }
}
