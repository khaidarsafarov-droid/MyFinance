package com.truckerload.presentation.components

/** What the first-run auto-restore dialog shows. */
internal sealed interface AutoRestoreUi {
    data object Hidden : AutoRestoreUi

    /** Offer to restore; [error] is the last failed attempt's message, shown inside the dialog. */
    data class Offer(val error: String? = null) : AutoRestoreUi

    /** Restore running: dialog stays up, buttons off, so a second tap can't start another restore. */
    data object Restoring : AutoRestoreUi
}

/**
 * Pure rules for the first-run auto-restore dialog (critical #9).
 * Only an explicit choice ends first run: a tap outside / Back just hides the dialog for now,
 * and a failed restore keeps the offer open with the error.
 */
internal object AutoRestoreFlow {

    data class Step(val ui: AutoRestoreUi, val markFirstRunDone: Boolean)

    fun shouldOffer(firstRun: Boolean, hasLoads: Boolean, intact: Boolean): Boolean = firstRun && !hasLoads && intact

    /** Back / outside tap: hide for this launch, ask again next launch. */
    fun onDismissed(): Step = Step(AutoRestoreUi.Hidden, markFirstRunDone = false)

    /** "Skip": the driver said no, remember it. */
    fun onSkip(): Step = Step(AutoRestoreUi.Hidden, markFirstRunDone = true)

    fun onRestoreStarted(): Step = Step(AutoRestoreUi.Restoring, markFirstRunDone = false)

    fun onRestoreFinished(error: String?): Step = if (error == null) {
        Step(AutoRestoreUi.Hidden, markFirstRunDone = true)
    } else {
        Step(AutoRestoreUi.Offer(error), markFirstRunDone = false)
    }
}
