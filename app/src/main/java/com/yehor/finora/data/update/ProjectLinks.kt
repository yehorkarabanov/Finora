package com.yehor.finora.data.update

import com.yehor.finora.domain.model.StyleId
import java.net.URLEncoder

/**
 * Links to the project on GitHub. Every URL the app opens in the browser is built here from fixed
 * parts, never taken from a server response.
 */
object ProjectLinks {
    const val REPO = "yehorkarabanov/Finora"
    private const val WEB = "https://github.com/$REPO"

    fun releasePage(version: String): String = "$WEB/releases/tag/v$version"

    /**
     * New bug report from `.github/ISSUE_TEMPLATE/bug_report.yml`. The query keys are the form's
     * field ids, so GitHub prefills them; the user sees and can edit everything before submitting.
     */
    fun bugReport(appVersion: String, android: String, device: String, style: StyleId): String =
        "$WEB/issues/new?" + query(
            "template" to "bug_report.yml",
            "app-version" to appVersion,
            "android-version" to android,
            "device" to device,
            "style" to style.formOption(),
        )

    fun suggestion(style: StyleId): String = "$WEB/issues/new?" + query("template" to "suggestion.yml", "style" to style.formOption())

    /** GitHub's chooser: every template plus a blank issue. */
    fun chooseIssue(): String = "$WEB/issues/new/choose"

    /** The option of the field "App style" in both forms, word for word. */
    private fun StyleId.formOption(): String = when (this) {
        StyleId.FINORA -> "Finora"
        StyleId.NOTHING -> "Nothing"
    }

    private fun query(vararg pairs: Pair<String, String>): String =
        pairs.joinToString("&") { (k, v) -> "$k=${encode(v)}" }

    private fun encode(value: String): String = URLEncoder.encode(value, Charsets.UTF_8.name()).replace("+", "%20")
}
