package com.truckerload.presentation.screens.feedback

/** FORM: writing. MAIL_OPENED: back from the mail app; we cannot know whether Send was tapped. */
internal enum class FeedbackStage {
    FORM,
    MAIL_OPENED,
}
