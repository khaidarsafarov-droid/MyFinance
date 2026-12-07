@file:Suppress("ktlint")

package com.truckerload.sync.telegram

import android.content.Context
import android.content.SharedPreferences
import com.truckerload.R
import com.truckerload.data.repository.LoadRepository
import com.truckerload.domain.ingest.InboundDocumentResolver
import com.truckerload.domain.ingest.ReceiptKind
import com.truckerload.domain.ingest.ReceiptPreview
import com.truckerload.domain.ingest.ReceiptPreviewFormatter
import com.truckerload.domain.model.Load
import com.truckerload.domain.parser.BrokerRateTemplateEngine
import com.truckerload.domain.parser.IncompleteLoadFill
import com.truckerload.domain.parser.LoadCompleteness
import com.truckerload.domain.parser.LoadCompletenessChecker
import com.truckerload.domain.parser.LoadDraftFields
import com.truckerload.domain.parser.LoadField
import com.truckerload.domain.parser.LoadParsingEngine
import com.truckerload.domain.parser.MessageParseService
import com.truckerload.domain.parser.ParseInput
import com.truckerload.domain.parser.ParseOutcome
import com.truckerload.domain.parser.ReviewFlag
import com.truckerload.utils.PaycheckSourceFiles

/**
 * Routes a [ParseOutcome] for Telegram: auto-save, review, incomplete fill, or hint.
 */
internal class TelegramLoadOutcomeHandler(
    private val context: Context,
    private val apiClient: TelegramApiClient,
    private val parseService: MessageParseService,
    private val saveLoads: suspend (
        chatId: String,
        loads: List<Load>,
        rawMessage: String,
        messageDateSeconds: Long?,
        loadRepository: LoadRepository,
    ) -> Unit,
    private val askConfirmation: suspend (
        chatId: String,
        preview: ReceiptPreview,
        prefs: SharedPreferences,
    ) -> Unit,
) {
    internal data class PendingIngest(
        val chatId: String,
        val text: String,
        val fileName: String?,
        val messageDateSeconds: Long?,
        val prefs: SharedPreferences,
        val sourceFilePath: String?,
    )

    suspend fun applyText(pending: PendingIngest, loadRepository: LoadRepository) {
        val referenceMillis = pending.messageDateSeconds?.times(MILLIS_PER_SECOND)
            ?: System.currentTimeMillis()
        val outcome = LoadParsingEngine.parseDetailed(
            ParseInput.ExtractedDocument(
                text = pending.text,
                fileName = pending.fileName,
                referenceMillis = referenceMillis,
                messageDateSeconds = pending.messageDateSeconds,
            ),
            parseService = parseService,
        )
        val parsedLoads = when (outcome) {
            is ParseOutcome.Ready -> outcome.loads
            is ParseOutcome.NeedsReview -> outcome.loads
            else -> emptyList()
        }
        val decision = InboundDocumentResolver.resolve(
            InboundDocumentResolver.Request(
                text = pending.text,
                fileName = pending.fileName,
                messageDateSeconds = pending.messageDateSeconds,
                referenceMillis = referenceMillis,
                parseService = parseService,
                priorParse = InboundDocumentResolver.PriorParse(parsedLoads, outcome),
            ),
        )
        if (decision.autoSaveLoads) {
            autoSaveOrAskParts(pending, decision, loadRepository)
        } else {
            routeNonReady(pending, outcome, decision, parsedLoads, referenceMillis)
        }
    }

    private suspend fun autoSaveOrAskParts(
        pending: PendingIngest,
        decision: InboundDocumentResolver.Decision,
        loadRepository: LoadRepository,
    ) {
        val parts = BrokerRateTemplateEngine.ratePartCheck(pending.text)
        if (parts != null && parts.labeledCents != parts.partsCents) {
            TelegramRatePartAsk(context, apiClient).ask(
                chatId = pending.chatId,
                text = pending.text,
                fileName = pending.fileName,
                messageDateSeconds = pending.messageDateSeconds,
                sourceFilePath = pending.sourceFilePath,
                prefs = pending.prefs,
                check = parts,
                load = decision.loads.firstOrNull(),
            )
            return
        }
        TelegramIncompleteLoadStore(pending.prefs).clear(pending.chatId)
        PaycheckSourceFiles.delete(context, pending.sourceFilePath)
        saveLoads(
            pending.chatId,
            decision.loads,
            pending.text,
            pending.messageDateSeconds,
            loadRepository,
        )
    }

    private suspend fun routeNonReady(
        pending: PendingIngest,
        outcome: ParseOutcome,
        decision: InboundDocumentResolver.Decision,
        parsedLoads: List<Load>,
        referenceMillis: Long,
    ) {
        when {
            outcome is ParseOutcome.NeedsReview && parsedLoads.isNotEmpty() ->
                askLoadReview(pending, outcome)

            outcome is ParseOutcome.Unrecognized || outcome is ParseOutcome.Rejected ->
                if (isConfirmableReceipt(decision.preview.kind)) {
                    askConfirmation(
                        pending.chatId,
                        decision.preview.copy(sourceFilePath = pending.sourceFilePath),
                        pending.prefs,
                    )
                } else {
                    PaycheckSourceFiles.delete(context, pending.sourceFilePath)
                    apiClient.sendWithMenu(
                        pending.chatId,
                        context.getString(R.string.sync_parse_unrecognized),
                    )
                }

            outcome is ParseOutcome.Incomplete ->
                offerIncomplete(pending, outcome.draft, outcome.completeness)

            decision.incompleteLoad != null -> {
                val draft = parseService.extractLoadFields(
                    pending.text,
                    referenceMillis,
                    pending.fileName,
                )
                offerIncomplete(pending, draft, decision.incompleteLoad)
            }

            else -> askConfirmation(
                pending.chatId,
                decision.preview.copy(sourceFilePath = pending.sourceFilePath),
                pending.prefs,
            )
        }
    }

    private fun loadFieldLabel(field: LoadField): Int = when (field) {
        LoadField.RATE -> R.string.add_load_field_rate

        LoadField.PICKUP -> R.string.add_load_field_pickup

        LoadField.DELIVERY -> R.string.add_load_field_delivery

        LoadField.MILES -> if (com.truckerload.domain.units.DisplayUnits.isMetric) {
            R.string.add_load_field_miles_km
        } else {
            R.string.add_load_field_miles
        }

        LoadField.DATE -> R.string.add_load_field_date

        LoadField.TRIP_ID -> R.string.add_load_field_trip_id
    }

    suspend fun askIncomplete(chatId: String, draft: LoadDraftFields, gaps: LoadCompleteness, typo: Boolean = false) {
        val missing = gaps.allMissing.joinToString(", ") { context.getString(loadFieldLabel(it)) }
        val message = when {
            typo -> {
                val next = gaps.allMissing.firstOrNull()?.let { context.getString(loadFieldLabel(it)) } ?: missing
                context.getString(R.string.sync_load_typo_again, next)
            }
            missing.isBlank() -> context.getString(
                R.string.sync_load_review_edit_hint,
            )
            else -> context.getString(
                R.string.sync_load_found_ask,
                IncompleteLoadFill.foundSummary(draft),
                missing,
            )
        }
        apiClient.sendWithMenu(chatId, message)
    }

    private fun isConfirmableReceipt(kind: ReceiptKind): Boolean =
        kind == ReceiptKind.PAYCHECK || kind == ReceiptKind.DIESEL || kind == ReceiptKind.DEF

    private suspend fun offerIncomplete(pending: PendingIngest, draft: LoadDraftFields, gaps: LoadCompleteness) {
        PaycheckSourceFiles.delete(context, pending.sourceFilePath)
        if (IncompleteLoadFill.foundSummary(draft).isNotBlank()) {
            TelegramIncompleteLoadStore(pending.prefs).save(
                pending.chatId,
                draft,
                pending.text,
                pending.messageDateSeconds,
            )
            askIncomplete(pending.chatId, draft, gaps)
        } else {
            TelegramIncompleteLoadStore(pending.prefs).clear(pending.chatId)
            apiClient.sendWithMenu(
                pending.chatId,
                context.getString(
                    R.string.sync_load_missing_fields,
                    gaps.allMissing.joinToString(", ") { context.getString(loadFieldLabel(it)) },
                ),
            )
        }
    }

    private suspend fun askLoadReview(pending: PendingIngest, outcome: ParseOutcome.NeedsReview) {
        TelegramIncompleteLoadStore(pending.prefs).save(
            pending.chatId,
            outcome.draft,
            pending.text,
            pending.messageDateSeconds,
        )
        PaycheckSourceFiles.delete(context, pending.sourceFilePath)
        val flags = outcome.review.flags.joinToString("\n") { flag ->
            context.getString(reviewFlagLabel(flag))
        }
        val summary = IncompleteLoadFill.foundSummary(outcome.draft)
        val body = listOf(summary, flags).filter { it.isNotBlank() }.joinToString("\n")
        apiClient.sendHtml(
            chatId = pending.chatId,
            html = context.getString(R.string.sync_load_needs_review, ReceiptPreviewFormatter.escape(body)),
            replyMarkup = TelegramReceiptKeyboard.loadReview(
                yes = context.getString(R.string.sync_load_review_yes),
                edit = context.getString(R.string.sync_load_review_edit),
            ),
        )
    }

    private fun reviewFlagLabel(flag: ReviewFlag): Int = when (flag) {
        ReviewFlag.RPM_LOW -> R.string.add_load_review_flag_rpm_low
        ReviewFlag.RPM_HIGH -> R.string.add_load_review_flag_rpm_high
        ReviewFlag.REVISED -> R.string.add_load_review_flag_revised
        ReviewFlag.PICKUP_AFTER_DELIVERY -> R.string.add_load_review_flag_pickup_after_delivery
        ReviewFlag.STOP_ORDER -> R.string.add_load_review_flag_stop_order
    }

    @Suppress("MaxLineLength")
    suspend fun handleLoadReviewCallback(data: String, chatId: String, loadRepository: LoadRepository, prefs: SharedPreferences) {
        val store = TelegramIncompleteLoadStore(prefs)
        val saved = store.load(chatId)
        // The receipt-expired line is only for a receipt draft that aged out.
        // A load review that was just saved (or was never opened) is not that draft,
        // and saying so after "Yes" repeated the message on every extra tap and sync pass.
        if (saved == null) return
        when {
            data == TelegramReceiptKeyboard.REVIEW_EDIT -> {
                val gaps = LoadCompletenessChecker.of(saved.draft)
                if (gaps.allMissing.isEmpty()) {
                    apiClient.sendWithMenu(chatId, context.getString(R.string.sync_load_review_edit_hint))
                } else {
                    askIncomplete(chatId, saved.draft, gaps)
                }
            }

            data == TelegramReceiptKeyboard.REVIEW_YES -> {
                val referenceMillis = saved.messageDateSeconds?.times(MILLIS_PER_SECOND)
                    ?: System.currentTimeMillis()
                val loads = LoadParsingEngine.parse(
                    ParseInput.ExtractedDocument(
                        text = saved.rawText,
                        referenceMillis = referenceMillis,
                        messageDateSeconds = saved.messageDateSeconds,
                    ),
                ).getOrNull().orEmpty()
                store.clear(chatId)
                if (loads.isEmpty()) {
                    apiClient.sendWithMenu(
                        chatId,
                        context.getString(R.string.sync_receipt_load_parse_failed),
                    )
                } else {
                    saveLoads(
                        chatId,
                        loads,
                        saved.rawText,
                        saved.messageDateSeconds,
                        loadRepository,
                    )
                }
            }
        }
    }

    private companion object {
        const val MILLIS_PER_SECOND = 1_000L
    }
}
