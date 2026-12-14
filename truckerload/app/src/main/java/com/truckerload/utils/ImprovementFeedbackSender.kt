package com.truckerload.utils

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.truckerload.R
import com.truckerload.domain.feedback.ImprovementFeedbackMail

enum class ImprovementFeedbackSendResult {
    /** A mail app (or the mail chooser) was opened. Whether the driver tapped Send is unknown. */
    OPENED_EMAIL,

    /** No app on the phone handles email. The screen offers Copy text and Share instead. */
    NO_EMAIL_APP,
}

object ImprovementFeedbackSender {

    fun send(context: Context, draft: ImprovementFeedbackMail.Draft): ImprovementFeedbackSendResult {
        val mailto = Intent(Intent.ACTION_SENDTO, Uri.parse(ImprovementFeedbackMail.mailtoUriString(draft))).apply {
            putExtra(Intent.EXTRA_EMAIL, arrayOf(draft.to))
            putExtra(Intent.EXTRA_SUBJECT, draft.subject)
            putExtra(Intent.EXTRA_TEXT, draft.body)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val opened = (mailto.resolveActivity(context.packageManager) != null && start(context, mailto)) ||
            openMailChooser(context, draft)
        return if (opened) ImprovementFeedbackSendResult.OPENED_EMAIL else ImprovementFeedbackSendResult.NO_EMAIL_APP
    }

    /** "message/rfc822" chooser for phones whose mail app does not answer mailto. False when none exists. */
    private fun openMailChooser(context: Context, draft: ImprovementFeedbackMail.Draft): Boolean {
        val rfc822 = Intent(Intent.ACTION_SEND).apply {
            type = "message/rfc822"
            putExtra(Intent.EXTRA_EMAIL, arrayOf(draft.to))
            putExtra(Intent.EXTRA_SUBJECT, draft.subject)
            putExtra(Intent.EXTRA_TEXT, draft.body)
        }
        if (context.packageManager.queryIntentActivities(rfc822, 0).isEmpty()) return false
        val chooser = Intent.createChooser(rfc822, context.getString(R.string.improve_send)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return start(context, chooser)
    }

    /** Puts the address, subject and body on the clipboard. Only on an explicit "Copy text" tap. */
    fun copyDraft(context: Context, draft: ImprovementFeedbackMail.Draft) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val text = ImprovementFeedbackMail.plainText(draft)
        clipboard.setPrimaryClip(ClipData.newPlainText(BrandConstants.DISPLAY_NAME, text))
    }

    /** Puts only the support address on the clipboard (the "Copy email address" fallback). */
    fun copyAddress(context: Context) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val address = ImprovementFeedbackMail.SUPPORT_EMAIL
        clipboard.setPrimaryClip(ClipData.newPlainText(BrandConstants.DISPLAY_NAME, address))
    }

    /** Plain-text share sheet (messengers, web mail in a browser, notes). False when nothing can take it. */
    fun shareDraft(context: Context, draft: ImprovementFeedbackMail.Draft): Boolean {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, draft.subject)
            putExtra(Intent.EXTRA_TEXT, ImprovementFeedbackMail.plainText(draft))
        }
        val chooser = Intent.createChooser(send, context.getString(R.string.improve_share_text)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return start(context, chooser)
    }

    private fun start(context: Context, intent: Intent): Boolean = try {
        context.startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }
}
