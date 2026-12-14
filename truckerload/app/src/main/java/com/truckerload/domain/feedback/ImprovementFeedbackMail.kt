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
        ;

        /** "Love it" offers the store rating card (the note can still be sent). */
        val offersStoreRating: Boolean get() = this == WORKS

        companion object {
            /** Chip order on both platforms: Bug / broken, Improvement, New feature, Love it. */
            val displayOrder: List<Topic> = listOf(BROKEN, IMPROVE, ADD, WORKS)
        }
    }

    data class Draft(val to: String, val subject: String, val body: String)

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
        plan: String = "",
        locale: String = "",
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
                diagnosticsParts(appVersion, androidRelease, deviceModel, plan, locale).forEach { appendLine(it) }
            }
        }.trimEnd()
        return Draft(to = SUPPORT_EMAIL, subject = subject, body = body)
    }

    /**
     * App version, OS, phone model, plan and locale, in English key-value form so support can
     * read them in any app language. Same parts as iOS.
     */
    fun diagnosticsParts(
        appVersion: String,
        androidRelease: String,
        deviceModel: String = "",
        plan: String = "",
        locale: String = "",
    ): List<String> = buildList {
        add("${BrandConstants.DISPLAY_NAME} $appVersion")
        add("Android $androidRelease")
        if (deviceModel.isNotBlank()) add(deviceModel.trim())
        if (plan.isNotBlank()) add("Plan: ${plan.trim()}")
        if (locale.isNotBlank()) add("Locale: ${locale.trim()}")
    }

    /** One line for the preview under the diagnostics switch, e.g. "TruckoRig 1.6.6 (27) · Android 15 · Pixel 8". */
    fun diagnosticsLine(
        appVersion: String,
        androidRelease: String,
        deviceModel: String = "",
        plan: String = "",
        locale: String = "",
    ): String = diagnosticsParts(appVersion, androidRelease, deviceModel, plan, locale).joinToString(" · ")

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
