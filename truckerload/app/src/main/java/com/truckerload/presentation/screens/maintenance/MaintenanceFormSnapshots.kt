package com.truckerload.presentation.screens.maintenance

/*
 * Fingerprints of the Maintenance form drafts, used to tell whether the driver changed anything since the
 * sheet opened (unsaved-changes guard). Only fields the form can edit take part.
 */

private const val SEP = "\u0000"

private fun List<ArchiveLineDraft>.snapshot(): String =
    joinToString(SEP) { line -> line.description + SEP + line.amount }

/** Add / edit reminder. */
internal fun TaskDraft.formSnapshot(): String = listOf(
    title,
    startDate,
    intervalMiles,
    intervalDays,
    odometerAtStart,
    dueDate,
    editingId.toString(),
).joinToString(SEP)

/** Add / edit service visit, including pictures attached while the form is open. */
internal fun ArchiveDraft.formSnapshot(): String = listOf(
    serviceName,
    serviceDate,
    odometer,
    category.key,
    photoPaths.joinToString(SEP),
    lines.snapshot(),
).joinToString(SEP)

/** "Done" on a reminder. */
internal fun DoneDraft.formSnapshot(): String = listOf(
    taskId.toString(),
    date,
    odometer,
    cost,
    shop,
    scheduleNext.toString(),
    category.key,
    photoPaths.joinToString(SEP),
    lines.snapshot(),
).joinToString(SEP)

/** "Update odometer". */
internal fun OdometerDraft.formSnapshot(): String = value
