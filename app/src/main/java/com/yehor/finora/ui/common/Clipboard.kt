package com.yehor.finora.ui.common

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context

/** Puts [text] into the clipboard; [label] is what the system calls it. */
fun copyText(context: Context, label: String, text: String) {
    context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(label, text))
}

/** The clipboard as text; null when it is empty. Read only when the user asks for it: Android shows that it was read. */
fun pasteText(context: Context): String? =
    context.getSystemService(ClipboardManager::class.java)?.primaryClip?.takeIf { it.itemCount > 0 }
        ?.getItemAt(0)?.coerceToText(context)?.toString()?.takeIf { it.isNotBlank() }
