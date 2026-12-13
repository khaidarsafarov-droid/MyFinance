package com.truckerload.domain.feedback

import com.truckerload.utils.BrandConstants
import java.net.URLEncoder
import java.util.Locale

/** Builds the support email the driver sends from in-app improvement feedback. */
object ImprovementFeedbackMail {
    /** Same lowercase address as iOS `ImprovementFeedbackMail.supportEmail`. */
    const val SUPPORT_EMAIL = "truckorig@gmail.com"

    enum class Topic {
        ADD,
        IMPROVE,
        WORKS,
        BROKEN,
    }

    data class Draft(
        val to: String,
        val subject: String,
        val body: String,
    )

    /**
     * Empty text is rejected. The body ends with the app version, the Android version and the
     * phone model so a bug report can be answered without a second email, unless the driver
     * turned [includeDiagnostics] off.
     */
    @Suppress("LongParameterList", "MaxLineLength")
    fun compose(
        topic: Topic,
        message: String,
        topicLabel: String,
        appVersion: String,
        androidRelease: String,
        topicLine: String,
        deviceModel: String = "",
        includeDiagnostics: Boolean = true,
    ): Draft? {
        val text = message.trim()
        if (text.isEmpty()) return null
        val subject = "[${BrandConstants.DISPLAY_NAME}] $topicLabel"
        val body = buildString {
            appendLine("$topicLine $topicLabel")
            appendLine()
            appendLine(text)
            if (includeDiagnostics) {
                appendLine()
                appendLine("—")
                appendLine("${BrandConstants.DISPLAY_NAME} $appVersion")
                appendLine("Android $androidRelease")
                if (deviceModel.isNotBlank()) appendLine(deviceModel.trim())
            }
        }.trimEnd()
        return Draft(to = SUPPORT_EMAIL, subject = subject, body = body)
    }

    /** "Samsung SM-S918U"; the maker is not repeated when the model already starts with it. */
    fun deviceModel(manufacturer: String, model: String): String {
        val maker = manufacturer.trim().replaceFirstChar { it.titlecase(Locale.US) }
        val name = model.trim()
        return when {
            name.isEmpty() -> maker
            maker.isEmpty() || name.lowercase(Locale.US).startsWith(maker.lowercase(Locale.US)) -> name
            else -> "$maker $name"
        }
    }

    /** What "Copy text" puts on the clipboard when the phone has no mail app. */
    fun plainText(draft: Draft): String = "${draft.to}\n${draft.subject}\n\n${draft.body}"

    fun mailtoUriString(draft: Draft): String {
        val subject = encode(draft.subject)
        val body = encode(draft.body)
        return "mailto:${draft.to}?subject=$subject&body=$body"
    }

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8").replace("+", "%20")
}
