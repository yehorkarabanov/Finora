package com.yehor.finora.ui.events

import android.content.Context
import android.content.Intent

/** An AI chat app that can be handed the prompt. Listed in the manifest's `queries`, or Android hides it from us. */
enum class AiApp(val label: String, val packageName: String) {
    CLAUDE("Claude", "com.anthropic.claude"),
    CHATGPT("ChatGPT", "com.openai.chatgpt"),
    GEMINI("Gemini", "com.google.android.apps.bard"),
}

/**
 * Passing a text to other apps the way Android does it ("Share"). None of the three apps documents a link that would
 * open a chat with ready text on Android, and a link would put the purchases into a URL.
 */
object AiApps {
    private fun intent(text: String) = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)

    /** The apps that are installed and say they take a shared text. */
    fun installed(context: Context): List<AiApp> = AiApp.entries.filter { app ->
        context.packageManager.queryIntentActivities(intent("").setPackage(app.packageName), 0).isNotEmpty()
    }

    fun open(context: Context, app: AiApp, text: String) {
        runCatching { context.startActivity(intent(text).setPackage(app.packageName)) }
    }

    /** The system's list of apps that take a text; [title] is its heading. */
    fun shareText(context: Context, text: String, title: String) {
        runCatching { context.startActivity(Intent.createChooser(intent(text), title)) }
    }
}
