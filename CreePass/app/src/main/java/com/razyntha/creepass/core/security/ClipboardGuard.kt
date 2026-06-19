package com.razyntha.creepass.core.security

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Handler
import android.os.Looper

class ClipboardGuard(context: Context) {
    private val appContext = context.applicationContext
    private val clipboard = appContext.getSystemService(ClipboardManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var clearRunnable: Runnable? = null
    private var copiedText: String? = null
    private val clipListener = ClipboardManager.OnPrimaryClipChangedListener {
        val expected = copiedText ?: return@OnPrimaryClipChangedListener
        val current = clipboard.primaryClip?.getItemAt(0)?.coerceToText(appContext)?.toString()
        if (current != expected) cancel()
    }

    init {
        clipboard.addPrimaryClipChangedListener(clipListener)
    }

    fun copy(label: String, text: String, clearAfterMillis: Long?) {
        clearRunnable?.let(handler::removeCallbacks)
        copiedText = text
        clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
        if (clearAfterMillis != null) {
            clearRunnable = Runnable {
                val current = clipboard.primaryClip?.getItemAt(0)?.coerceToText(appContext)?.toString()
                if (current == copiedText) clipboard.clearPrimaryClip()
                copiedText = null
            }.also { handler.postDelayed(it, clearAfterMillis) }
        }
    }

    fun cancel() {
        clearRunnable?.let(handler::removeCallbacks)
        clearRunnable = null
        copiedText = null
    }
}
