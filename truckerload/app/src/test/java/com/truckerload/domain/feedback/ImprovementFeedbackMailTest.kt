package com.truckerload.domain.feedback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImprovementFeedbackMailTest {

    @Test
    fun compose_blankMessage_returnsNull() {
        assertNull(
            ImprovementFeedbackMail.compose(
                topic = ImprovementFeedbackMail.Topic.ADD,
                message = "   ",
                topicLabel = "Need to add",
                appVersion = "1.0 (1)",
                androidRelease = "14",
                topicLine = "Topic:",
            ),
        )
    }

    @Test
    fun compose_buildsSubjectBodyAndSupportAddress() {
        val draft = ImprovementFeedbackMail.compose(
            topic = ImprovementFeedbackMail.Topic.BROKEN,
            message = "Diesel save button does nothing",
            topicLabel = "Does not work",
            appVersion = "1.4.2 (88)",
            androidRelease = "14",
            topicLine = "Topic:",
        )!!

        assertEquals("truckorig@gmail.com", draft.to)
        assertEquals("[TruckoRig] Does not work", draft.subject)
        assertTrue(draft.body.contains("Topic: Does not work"))
        assertTrue(draft.body.contains("Diesel save button does nothing"))
        assertTrue(draft.body.contains("TruckoRig 1.4.2 (88)"))
        assertTrue(draft.body.contains("Android 14"))
    }

    @Test
    fun mailtoUri_targetsSupportInboxWithEncodedSubject() {
        val draft = ImprovementFeedbackMail.Draft(
            to = ImprovementFeedbackMail.SUPPORT_EMAIL,
            subject = "[TruckoRig] Need to add",
            body = "Please add DEF tracking",
        )
        val uri = ImprovementFeedbackMail.mailtoUriString(draft)
        assertTrue(uri.startsWith("mailto:truckorig@gmail.com?"))
        assertTrue(uri.contains("subject="))
        assertTrue(uri.contains("Need%20to%20add") || uri.contains("Need+to+add"))
        assertTrue(uri.contains("body="))
        assertTrue(uri.contains("DEF"))
    }

    @Test
    fun supportAddress_isLowercaseLikeIos() {
        assertEquals("truckorig@gmail.com", ImprovementFeedbackMail.SUPPORT_EMAIL)
    }

    @Test
    fun compose_appendsDeviceModelWhenKnown() {
        val draft = ImprovementFeedbackMail.compose(
            topic = ImprovementFeedbackMail.Topic.IMPROVE,
            message = "Bigger buttons",
            topicLabel = "Improve",
            appVersion = "2.0 (120)",
            androidRelease = "15 (API 35)",
            topicLine = "Topic:",
            deviceModel = "Samsung SM-S918U",
        )!!
        assertTrue(draft.body.endsWith("Samsung SM-S918U"))
        assertTrue(draft.body.contains("Android 15 (API 35)"))
    }

    @Test
    fun compose_withoutDeviceModel_hasNoTrailingBlankLine() {
        val draft = ImprovementFeedbackMail.compose(
            topic = ImprovementFeedbackMail.Topic.WORKS,
            message = "All good",
            topicLabel = "Works",
            appVersion = "2.0 (120)",
            androidRelease = "14",
            topicLine = "Topic:",
        )!!
        assertTrue(draft.body.endsWith("Android 14"))
    }

    @Test
    fun deviceModel_doesNotRepeatTheMaker() {
        assertEquals("Samsung SM-S918U", ImprovementFeedbackMail.deviceModel("samsung", "SM-S918U"))
        assertEquals("Google Pixel 8", ImprovementFeedbackMail.deviceModel("Google", "Pixel 8"))
        assertEquals("motorola edge", ImprovementFeedbackMail.deviceModel("motorola", "motorola edge"))
        assertEquals("Xiaomi", ImprovementFeedbackMail.deviceModel("xiaomi", ""))
    }

    @Test
    fun plainText_startsWithAddressThenSubjectThenBody() {
        val draft = ImprovementFeedbackMail.Draft("truckorig@gmail.com", "[TruckoRig] Works", "Hello")
        assertEquals("truckorig@gmail.com\n[TruckoRig] Works\n\nHello", ImprovementFeedbackMail.plainText(draft))
    }

    @Test
    fun compose_withoutDiagnostics_omitsVersionAndDevice() {
        val draft = ImprovementFeedbackMail.compose(
            topic = ImprovementFeedbackMail.Topic.WORKS,
            message = "Love the RPM colors",
            topicLabel = "Works",
            appVersion = "2.0 (120)",
            androidRelease = "15 (API 35)",
            topicLine = "Topic:",
            deviceModel = "Pixel 8",
            includeDiagnostics = false,
        )!!

        assertTrue(draft.body.contains("Love the RPM colors"))
        assertTrue(!draft.body.contains("2.0 (120)"))
        assertTrue(!draft.body.contains("Android 15"))
        assertTrue(!draft.body.contains("Pixel 8"))
    }

    @Test
    fun topics_displayOrderMatchesIos() {
        assertEquals(
            listOf(
                ImprovementFeedbackMail.Topic.BROKEN,
                ImprovementFeedbackMail.Topic.IMPROVE,
                ImprovementFeedbackMail.Topic.ADD,
                ImprovementFeedbackMail.Topic.WORKS,
            ),
            ImprovementFeedbackMail.Topic.displayOrder,
        )
        assertEquals(ImprovementFeedbackMail.Topic.entries.toSet(), ImprovementFeedbackMail.Topic.displayOrder.toSet())
    }

    @Test
    fun onlyLoveItOffersStoreRating() {
        assertTrue(ImprovementFeedbackMail.Topic.WORKS.offersStoreRating)
        assertTrue(ImprovementFeedbackMail.Topic.entries.filter { it.offersStoreRating } == listOf(ImprovementFeedbackMail.Topic.WORKS))
    }

    @Test
    fun diagnostics_includePlanAndLocaleInBodyAndPreview() {
        val draft = ImprovementFeedbackMail.compose(
            topic = ImprovementFeedbackMail.Topic.IMPROVE,
            message = "Please add a thing",
            topicLabel = "Improvement",
            appVersion = "2.0 (120)",
            androidRelease = "15 (API 35)",
            topicLine = "Topic:",
            deviceModel = "Pixel 8",
            plan = "Premium",
            locale = "en_US",
        )!!
        assertTrue(draft.body.contains("Plan: Premium"))
        assertTrue(draft.body.contains("Locale: en_US"))
        assertEquals(
            "TruckoRig 2.0 (120) · Android 15 (API 35) · Pixel 8 · Plan: Premium · Locale: en_US",
            ImprovementFeedbackMail.diagnosticsLine("2.0 (120)", "15 (API 35)", "Pixel 8", "Premium", "en_US"),
        )
        assertEquals(
            "TruckoRig 2.0 (120) · Android 15",
            ImprovementFeedbackMail.diagnosticsLine("2.0 (120)", "15"),
        )
    }
}
