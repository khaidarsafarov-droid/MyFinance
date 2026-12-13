package com.truckerload.utils

import android.content.ClipboardManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.truckerload.domain.feedback.ImprovementFeedbackMail
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class ImprovementFeedbackSenderTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val draft = ImprovementFeedbackMail.Draft(
        to = ImprovementFeedbackMail.SUPPORT_EMAIL,
        subject = "[TruckoRig] Does not work",
        body = "Save button does nothing",
    )

    @Test
    fun send_withoutAnyMailApp_reportsNoEmailAppInsteadOfSent() {
        assertEquals(ImprovementFeedbackSendResult.NO_EMAIL_APP, ImprovementFeedbackSender.send(context, draft))
    }

    @Test
    fun copyDraft_putsAddressSubjectAndBodyOnClipboard() {
        ImprovementFeedbackSender.copyDraft(context, draft)
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val text = clipboard.primaryClip!!.getItemAt(0).text.toString()
        assertEquals(ImprovementFeedbackMail.plainText(draft), text)
    }
}
