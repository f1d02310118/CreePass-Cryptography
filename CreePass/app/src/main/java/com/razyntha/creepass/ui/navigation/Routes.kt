package com.razyntha.creepass.ui.navigation

object Routes {
    const val VAULT_LIST = "vault_list"
    const val VAULT_CREATE = "vault_create"
    const val VAULT_UNLOCK = "vault_unlock/{vaultId}"
    fun unlock(vaultId: String) = "vault_unlock/$vaultId"

    const val MAIN = "main"
    const val ENTRY_DETAIL = "entry_detail/{entryId}"
    fun entryDetail(entryId: String) = "entry_detail/$entryId"
    const val ENTRY_CREATE = "entry_create"
    const val ENTRY_EDIT = "entry_edit/{entryId}"
    fun entryEdit(entryId: String) = "entry_edit/$entryId"
    const val HISTORY = "history/{entryId}"
    fun history(entryId: String) = "history/$entryId"
    const val RECYCLE_BIN = "recycle_bin"
    const val SECURITY = "settings/security"
    const val CHANGE_PASSWORD = "settings/change_password"
    const val BACKUP = "settings/backup"
    const val ABOUT = "settings/about"
}
