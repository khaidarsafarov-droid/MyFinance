@file:Suppress("ktlint")

package com.truckerload.sync.telegram

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.truckerload.R
import com.truckerload.data.remote.TelegramApi
import com.truckerload.data.remote.TelegramUpdate
import com.truckerload.data.repository.DieselRepository
import com.truckerload.data.repository.LoadRepository
import com.truckerload.data.repository.PaycheckRepository
import com.truckerload.domain.importing.DieselSpreadsheetParser
import com.truckerload.domain.ingest.FleetDieselPreview
import com.truckerload.domain.ingest.InboundDocumentResolver
import com.truckerload.domain.ingest.ReceiptAmountCandidates
import com.truckerload.domain.ingest.ReceiptKind
import com.truckerload.domain.ingest.ReceiptPreview
import com.truckerload.domain.ingest.ReceiptPreviewFormatter
import com.truckerload.domain.model.Load
import com.truckerload.domain.parser.IncompleteLoadFill
import com.truckerload.domain.parser.LoadCompleteness
import com.truckerload.domain.parser.LoadCompletenessChecker
import com.truckerload.domain.parser.LoadDraftFields
import com.truckerload.domain.parser.LoadParsingEngine
import com.truckerload.domain.parser.ManualLoadFactory
import com.truckerload.domain.parser.MessageParseService
import com.truckerload.domain.parser.ParseInput
import com.truckerload.utils.LogRedactor
import com.truckerload.utils.PaycheckSourceFiles
import java.util.Locale

class TelegramFileIngestHandler(
    private val context: Context,
    private val apiClient: TelegramApiClient,
    private val messageParser: TelegramMessageParser,
    private val extractor: TelegramFileTextExtractor = TelegramFileTextExtractor(context),
    private val writer: TelegramReceiptWriter = TelegramReceiptWriter(context, apiClient),
    private val parseService: MessageParseService = MessageParseService(),
) {
    private val loadOutcomes by lazy {
        TelegramLoadOutcomeHandler(
            context = context,
            apiClient = apiClient,
            parseService = parseService,
            saveLoads = ::saveLoads,
            askConfirmation = ::askConfirmation,
        )
    }

    @Suppress("ReturnCount")
    suspend fun handleMedia(update: TelegramUpdate, loadRepository: LoadRepository, prefs: SharedPreferences) {
        val fileId = update.documentFileId ?: update.photoFileId
        if (fileId == null) return
        val declaredSize = update.documentFileSize
        if (declaredSize != null && declaredSize > TelegramApi.MAX_DOWNLOAD_BYTES) {
            apiClient.sendWithMenu(
                update.chatId,
                context.getString(
                    R.string.sync_import_file_too_large,
                    (TelegramApi.MAX_DOWNLOAD_BYTES / (1024 * 1024)).toInt(),
                ),
            )
            return
        }
        val bytes = apiClient.downloadFile(fileId).getOrElse { e ->
            Log.e(TAG, "download failed: ${LogRedactor.redact(e.message)}", LogRedactor.redactThrowable(e))
            apiClient.sendWithMenu(
                update.chatId,
                context.getString(R.string.sync_receipt_download_failed),
            )
            return
        }
        val fileName = update.documentFileName?.takeIf { it.isNotBlank() }
            ?: if (update.photoFileId != null) "telegram_photo.jpg" else "telegram_file"
        val storedPath = PaycheckSourceFiles.copyFromBytes(context, bytes, fileName)
        val fleet = runCatching { DieselSpreadsheetParser.parse(bytes, fileName) }.getOrNull()
            ?.let { FleetDieselPreview.from(it, storedPath, update.messageDateSeconds) }
        if (fleet != null) {
            askConfirmation(update.chatId, fleet, prefs)
            return
        }
        val fileText = extractor.extract(bytes, fileName, update.documentMimeType)
            .getOrElse { e ->
                Log.e(TAG, "extract failed: ${LogRedactor.redact(e.message)}", e)
                ""
            }
        val caption = update.text.trim()
        val combined = listOf(caption, fileText).filter { it.isNotBlank() }.joinToString("\n\n")
        if (MaintenanceReceiptHint.matches(combined, fileName)) {
            PaycheckSourceFiles.delete(context, storedPath)
            apiClient.sendWithMenu(update.chatId, context.getString(R.string.sync_maintenance_receipt_in_app))
            return
        }
        if (combined.isBlank()) {
            PaycheckSourceFiles.delete(context, storedPath)
            apiClient.sendWithMenu(update.chatId, context.getString(R.string.sync_receipt_empty_ocr))
            return
        }
        applyText(
            chatId = update.chatId,
            text = combined,
            fileName = fileName,
            messageDateSeconds = update.messageDateSeconds,
            loadRepository = loadRepository,
            prefs = prefs,
            sourceFilePath = storedPath,
        )
    }

    suspend fun applyText(
        chatId: String,
        text: String,
        fileName: String?,
        messageDateSeconds: Long?,
        loadRepository: LoadRepository,
        prefs: SharedPreferences,
        sourceFilePath: String? = null,
    ) {
        loadOutcomes.applyText(
            pending = TelegramLoadOutcomeHandler.PendingIngest(
                chatId = chatId,
                text = text,
                fileName = fileName,
                messageDateSeconds = messageDateSeconds,
                prefs = prefs,
                sourceFilePath = sourceFilePath,
            ),
            loadRepository = loadRepository,
        )
    }

    suspend fun handleCallback(
        data: String,
        chatId: String,
        loadRepository: LoadRepository,
        paycheckRepository: PaycheckRepository,
        dieselRepository: DieselRepository,
        prefs: SharedPreferences,
        callbackQueryId: String?,
    ) {
        // Stop the button spinner before Room or prefs work. A late answer looks like a dead tap.
        callbackQueryId?.let { apiClient.answerCallbackQuery(it, "OK") }
        if (TelegramReceiptKeyboard.isLoadReviewCallback(data)) {
            loadOutcomes.handleLoadReviewCallback(data, chatId, loadRepository, prefs)
            return
        }
        if (TelegramReplaceConfirm(context, apiClient).handleCallback(data, chatId, loadRepository, replacePrefs())) {
            return
        }
        if (TelegramPaycheckDuplicate(context, apiClient)
                .handleCallback(data, chatId, paycheckRepository, dieselRepository, replacePrefs())
        ) {
            return
        }
        val store = TelegramReceiptConfirmStore(prefs, context)
        if (data == TelegramReceiptKeyboard.CANCEL) {
            store.clear(chatId, discardFile = true)
            apiClient.sendWithMenu(chatId, context.getString(R.string.sync_receipt_cancelled))
            return
        }
        val preview = when (val found = store.lookup(chatId)) {
            is ReceiptDraftLookup.Ready -> found.preview
            is ReceiptDraftLookup.Expired -> {
                announceExpiredReceipt(chatId, store, found.savedAtMillis)
                return
            }
            ReceiptDraftLookup.Missing -> return
        }
        if (data == TelegramReceiptKeyboard.TYPE_AMOUNT) {
            store.save(chatId, preview.copy(awaitingTypedAmount = true))
            apiClient.sendWithMenu(chatId, context.getString(R.string.sync_amount_type_prompt))
            return
        }
        TelegramReceiptKeyboard.parseAmountCallback(data)?.let { picked ->
            val updated = preview.copy(
                amount = picked,
                highlightToken = String.format(Locale.US, "%.2f", picked),
                awaitingTypedAmount = false,
            )
            if (updated.kind == ReceiptKind.LOAD) {
                savePickedLoad(chatId, updated, loadRepository)
                store.clear(chatId)
                return
            }
            val reply = writer.save(updated.kind, chatId, updated, paycheckRepository, dieselRepository, prefs)
            store.clear(chatId)
            if (reply.isNotBlank()) apiClient.sendWithMenu(chatId, reply)
            return
        }
        val kind = when (data) {
            TelegramReceiptKeyboard.LOAD -> ReceiptKind.LOAD

            TelegramReceiptKeyboard.DIESEL -> ReceiptKind.DIESEL

            TelegramReceiptKeyboard.DEF -> ReceiptKind.DEF

            TelegramReceiptKeyboard.PAYCHECK,
            TelegramReceiptKeyboard.CONFIRM,
            -> if (preview.kind == ReceiptKind.UNKNOWN) ReceiptKind.PAYCHECK else preview.kind

            else -> preview.kind
        }
        if (data == TelegramReceiptKeyboard.PAYCHECK ||
            data == TelegramReceiptKeyboard.DIESEL ||
            data == TelegramReceiptKeyboard.DEF
        ) {
            val typed = preview.copy(kind = kind, awaitingTypedAmount = false)
            store.save(chatId, typed)
            askAmountConfirm(chatId, typed, prefs)
            return
        }
        if (kind == ReceiptKind.LOAD) {
            val referenceMillis = preview.messageDateSeconds?.times(1000) ?: System.currentTimeMillis()
            val loads = LoadParsingEngine.parse(
                ParseInput.ExtractedDocument(
                    text = preview.extractedText,
                    fileName = preview.sourceFileName,
                    referenceMillis = referenceMillis,
                    messageDateSeconds = preview.messageDateSeconds,
                ),
            ).getOrNull().orEmpty().ifEmpty {
                listOfNotNull(loadFromPreview(preview, referenceMillis))
            }
            store.clear(chatId)
            if (loads.isEmpty()) {
                PaycheckSourceFiles.delete(context, preview.sourceFilePath)
                apiClient.sendWithMenu(chatId, context.getString(R.string.sync_receipt_load_parse_failed))
                return
            }
            saveLoads(
                chatId = chatId,
                loads = loads,
                rawMessage = preview.extractedText,
                messageDateSeconds = preview.messageDateSeconds,
                loadRepository = loadRepository,
            )
            PaycheckSourceFiles.delete(context, preview.sourceFilePath)
            return
        }
        val reply = writer.save(kind, chatId, preview, paycheckRepository, dieselRepository, prefs)
        store.clear(chatId)
        if (reply.isNotBlank()) apiClient.sendWithMenu(chatId, reply)
    }

    /**
     * One announcement per expired draft. Repeated taps, and a second sync pass
     * that sees the same draft, do not send the line again.
     */
    private suspend fun announceExpiredReceipt(
        chatId: String,
        store: TelegramReceiptConfirmStore,
        savedAtMillis: Long,
    ) {
        if (!store.claimExpiredNotice(chatId, savedAtMillis)) return
        apiClient.sendWithMenu(chatId, context.getString(R.string.sync_receipt_expired))
    }

    private suspend fun saveLoads(
        chatId: String,
        loads: List<Load>,
        rawMessage: String,
        messageDateSeconds: Long?,
        loadRepository: LoadRepository,
    ) {
        // Same Trip ID with different fields: ask Replace / Keep old instead of replacing silently.
        val split = TelegramReplaceConfirm(context, apiClient).split(chatId, loads, loadRepository, replacePrefs())
        if (split.ready.isNotEmpty()) {
            val reply = messageParser.telegramLoadHandler(loadRepository).handleLoads(
                loads = split.ready,
                rawMessage = rawMessage,
                messageDateSeconds = messageDateSeconds,
            )
            if (reply.isNotBlank()) apiClient.sendWithMenu(chatId, reply)
        }
    }

    private fun replacePrefs(): SharedPreferences =
        context.getSharedPreferences("telegram_replace_confirm", Context.MODE_PRIVATE)

    private fun loadFromPreview(preview: ReceiptPreview, referenceMillis: Long): Load? {
        val rate = preview.amount?.takeIf { it > 0 } ?: return null
        return ManualLoadFactory.build(
            tripId = preview.tripId.orEmpty(),
            date = preview.date.orEmpty(),
            rate = rate,
            miles = preview.miles ?: 0.0,
            pointA = preview.pointA.orEmpty(),
            pointB = preview.pointB.orEmpty(),
            rawMessage = preview.extractedText,
            nowMillis = referenceMillis,
        )
    }

    private suspend fun askConfirmation(chatId: String, preview: ReceiptPreview, prefs: SharedPreferences) {
        TelegramReceiptConfirmStore(prefs, context).save(chatId, preview)
        if (preview.kind == ReceiptKind.PAYCHECK ||
            preview.kind == ReceiptKind.DIESEL ||
            preview.kind == ReceiptKind.DEF
        ) {
            askAmountConfirm(chatId, preview, prefs)
            return
        }
        val html = ReceiptPreviewFormatter.toHtml(
            preview = preview,
            guessedLabel = receiptGuess(preview.kind),
            askLabel = context.getString(R.string.sync_receipt_ask_type),
        )
        apiClient.sendHtml(
            chatId = chatId,
            html = html,
            replyMarkup = TelegramReceiptKeyboard.inline(
                load = context.getString(R.string.sync_receipt_btn_load),
                diesel = context.getString(R.string.sync_receipt_btn_diesel),
                def = context.getString(R.string.sync_receipt_btn_def),
                paycheck = context.getString(R.string.sync_receipt_btn_paycheck),
                cancel = context.getString(R.string.common_cancel),
            ),
        )
    }

    /**
     * A short reply that fills the rate or a city on an incomplete rate confirmation.
     * A long paste clears the draft and returns false so it is parsed as a new document.
     */
    suspend fun tryCompleteIncompleteLoad(
        chatId: String,
        text: String,
        loadRepository: LoadRepository,
        prefs: SharedPreferences,
    ): Boolean {
        val store = TelegramIncompleteLoadStore(prefs)
        val saved = store.load(chatId) ?: return false
        val filled = IncompleteLoadFill.apply(saved.draft, text)
        if (filled == null) {
            if (IncompleteLoadFill.isFollowUpTypo(text)) {
                val gaps = LoadCompletenessChecker.of(saved.draft)
                loadOutcomes.askIncomplete(chatId, saved.draft, gaps, typo = true)
                return true
            }
            return false
        }
        val gaps = LoadCompletenessChecker.of(filled)
        if (!gaps.canSave) {
            store.save(chatId, filled, saved.rawText, saved.messageDateSeconds)
            loadOutcomes.askIncomplete(chatId, filled, gaps)
            return true
        }
        val rate = filled.parsedRate()
        if (rate == null) {
            store.save(chatId, filled, saved.rawText, saved.messageDateSeconds)
            loadOutcomes.askIncomplete(chatId, filled, gaps)
            return true
        }
        store.clear(chatId)
        val referenceMillis = saved.messageDateSeconds?.times(1000) ?: System.currentTimeMillis()
        val load = ManualLoadFactory.build(
            tripId = filled.tripId,
            date = filled.date,
            rate = rate,
            miles = filled.parsedMiles(),
            pointA = filled.pointA,
            pointB = filled.pointB,
            rawMessage = listOf(saved.rawText, text).filter { it.isNotBlank() }.joinToString("\n"),
            nowMillis = referenceMillis,
        )
        saveLoads(
            chatId = chatId,
            loads = listOf(load),
            rawMessage = load.rawMessage,
            messageDateSeconds = saved.messageDateSeconds,
            loadRepository = loadRepository,
        )
        return true
    }

    /**
     * "Yes, save", a dollar button, Cancel, or a typed number while a draft is open.
     * Returns false when [text] is a new statement and should be parsed as usual.
     */
    suspend fun tryHandlePendingReply(
        chatId: String,
        text: String,
        loadRepository: LoadRepository,
        paycheckRepository: PaycheckRepository,
        dieselRepository: DieselRepository,
        prefs: SharedPreferences,
    ): Boolean {
        val choice = TelegramReceiptChoice.matchLabel(
            text = text,
            yes = context.getString(R.string.sync_paycheck_confirm_yes),
            typeOwn = context.getString(R.string.sync_amount_type_own),
            cancel = context.getString(R.string.common_cancel),
            load = context.getString(R.string.sync_receipt_btn_load),
            diesel = context.getString(R.string.sync_receipt_btn_diesel),
            defLabel = context.getString(R.string.sync_receipt_btn_def),
            paycheck = context.getString(R.string.sync_receipt_btn_paycheck),
        ) ?: return false
        val store = TelegramReceiptConfirmStore(prefs, context)
        when (val found = store.lookup(chatId)) {
            is ReceiptDraftLookup.Ready -> Unit
            is ReceiptDraftLookup.Expired -> {
                if (choice.kind == TelegramReceiptChoice.Kind.Amount) return false
                announceExpiredReceipt(chatId, store, found.savedAtMillis)
                return true
            }
            ReceiptDraftLookup.Missing -> {
                // A button label with no draft is not a new load and not an expiry.
                if (choice.kind == TelegramReceiptChoice.Kind.Amount) return false
                return true
            }
        }
        val data = choice.toCallbackData() ?: return false
        handleCallback(
            data = data,
            chatId = chatId,
            loadRepository = loadRepository,
            paycheckRepository = paycheckRepository,
            dieselRepository = dieselRepository,
            prefs = prefs,
            callbackQueryId = null,
        )
        return true
    }

    suspend fun tryHandleTypedAmount(
        chatId: String,
        text: String,
        loadRepository: LoadRepository,
        paycheckRepository: PaycheckRepository,
        dieselRepository: DieselRepository,
        prefs: SharedPreferences,
    ): Boolean {
        val store = TelegramReceiptConfirmStore(prefs, context)
        val preview = store.load(chatId) ?: return false
        if (!preview.awaitingTypedAmount) return false
        val typed = ReceiptAmountCandidates.parseTypedAmount(text)
        if (typed == null) {
            apiClient.sendWithMenu(chatId, context.getString(R.string.sync_amount_type_not_number))
            return true
        }
        val updated = preview.copy(
            amount = typed,
            highlightToken = String.format(Locale.US, "%.2f", typed),
            awaitingTypedAmount = false,
        )
        store.clear(chatId)
        if (updated.kind == ReceiptKind.LOAD) {
            savePickedLoad(chatId, updated, loadRepository)
            return true
        }
        val reply = writer.save(updated.kind, chatId, updated, paycheckRepository, dieselRepository, prefs)
        if (reply.isNotBlank()) apiClient.sendWithMenu(chatId, reply)
        return true
    }

    private suspend fun savePickedLoad(chatId: String, preview: ReceiptPreview, loadRepository: LoadRepository) {
        val referenceMillis = preview.messageDateSeconds?.times(1000) ?: System.currentTimeMillis()
        val load = loadFromPreview(preview, referenceMillis)
        if (load == null) {
            PaycheckSourceFiles.delete(context, preview.sourceFilePath)
            apiClient.sendWithMenu(chatId, context.getString(R.string.sync_receipt_load_parse_failed))
            return
        }
        saveLoads(
            chatId = chatId,
            loads = listOf(load),
            rawMessage = preview.extractedText,
            messageDateSeconds = preview.messageDateSeconds,
            loadRepository = loadRepository,
        )
        PaycheckSourceFiles.delete(context, preview.sourceFilePath)
    }

    private suspend fun askAmountConfirm(chatId: String, preview: ReceiptPreview, prefs: SharedPreferences) {
        val amount = preview.amount
        if (amount == null || amount <= 0.0) {
            TelegramReceiptConfirmStore(prefs, context).save(
                chatId,
                preview.copy(awaitingTypedAmount = true),
            )
            apiClient.sendWithMenu(chatId, context.getString(R.string.sync_amount_type_prompt))
            return
        }
        val choices = if (preview.includeStatement) {
            ReceiptAmountCandidates.forPreview(preview)
        } else {
            emptyList()
        }
        val formatted = String.format(Locale.US, "%,.2f", amount)
        val ask = if (!preview.includeStatement) {
            context.getString(R.string.sync_diesel_save_ask, formatted)
        } else {
            buildString {
                append(context.getString(R.string.sync_amount_confirm_ask, formatted))
                val others = choices.filter { kotlin.math.abs(it.amount - amount) >= 0.015 }
                if (others.isNotEmpty()) {
                    append("\n")
                    append(context.getString(R.string.sync_amount_other_found))
                    others.forEach { choice ->
                        append("\n• $")
                        append(String.format(Locale.US, "%,.2f", choice.amount))
                        amountCaption(choice.label)?.let { caption ->
                            append(" (")
                            append(caption)
                            append(")")
                        }
                    }
                }
                append("\n")
                append(context.getString(R.string.sync_amount_or_type))
            }
        }
        val html = ReceiptPreviewFormatter.toHtml(
            preview = preview,
            guessedLabel = receiptGuess(preview.kind),
            askLabel = ask,
        )
        apiClient.sendHtml(
            chatId = chatId,
            html = html,
            replyMarkup = TelegramReceiptKeyboard.amountPicker(
                amounts = choices.map { it.amount },
                yes = context.getString(R.string.sync_paycheck_confirm_yes),
                typeOwn = context.getString(R.string.sync_amount_type_own),
                cancel = context.getString(R.string.common_cancel),
            ),
        )
    }

    private companion object {
        const val TAG = "TgFileIngest"
    }

    private fun receiptGuess(kind: ReceiptKind): String = when (kind) {
        ReceiptKind.PAYCHECK -> context.getString(R.string.sync_receipt_guess_paycheck)
        ReceiptKind.DIESEL -> context.getString(R.string.sync_receipt_guess_diesel)
        ReceiptKind.DEF -> context.getString(R.string.sync_receipt_guess_def)
        ReceiptKind.LOAD -> context.getString(R.string.sync_receipt_guess_load)
        ReceiptKind.UNKNOWN -> context.getString(R.string.sync_receipt_guess_unknown)
    }

    private fun amountCaption(label: String): String? = when (label) {
        "gross" -> context.getString(R.string.sync_amount_label_gross)
        "loads net" -> context.getString(R.string.sync_amount_label_loads)
        "deductions" -> context.getString(R.string.sync_amount_label_deductions)
        else -> null
    }
}
