package com.truckerload.domain.ingest

import com.truckerload.domain.model.Load
import com.truckerload.domain.parser.JsonLoadParser
import com.truckerload.domain.parser.LoadCompleteness
import com.truckerload.domain.parser.LoadParsingEngine
import com.truckerload.domain.parser.MessageParseService
import com.truckerload.domain.parser.ParseInput
import com.truckerload.domain.parser.ParseOutcome

/**
 * Decides whether inbound Telegram file / paste text is a load that can be
 * saved immediately, a load that is missing fields, or a receipt that still
 * needs a type confirmation.
 */
object InboundDocumentResolver {

    data class Decision(
        val preview: ReceiptPreview,
        val loads: List<Load>,
        val autoSaveLoads: Boolean,
        /** Set when the text reads as a load but no complete load could be built. */
        val incompleteLoad: LoadCompleteness? = null,
        val outcome: ParseOutcome? = null,
    )

    data class PriorParse(val loads: List<Load>, val outcome: ParseOutcome?)

    data class Request(
        val text: String,
        val fileName: String? = null,
        val messageDateSeconds: Long? = null,
        val referenceMillis: Long = System.currentTimeMillis(),
        val parseService: MessageParseService = MessageParseService(),
        val priorParse: PriorParse? = null,
    )

    fun resolve(
        text: String,
        fileName: String? = null,
        messageDateSeconds: Long? = null,
        referenceMillis: Long = System.currentTimeMillis(),
        parseService: MessageParseService = MessageParseService(),
    ): Decision = resolve(
        Request(
            text = text,
            fileName = fileName,
            messageDateSeconds = messageDateSeconds,
            referenceMillis = referenceMillis,
            parseService = parseService,
        ),
    )

    fun resolve(request: Request): Decision {
        val text = request.text
        val fileName = request.fileName
        val referenceMillis = request.referenceMillis
        val loads = request.priorParse?.loads ?: LoadParsingEngine.parse(
            ParseInput.ExtractedDocument(
                text = text,
                fileName = fileName,
                referenceMillis = referenceMillis,
                messageDateSeconds = request.messageDateSeconds,
            ),
        ).getOrNull().orEmpty()
        val outcome = request.priorParse?.outcome
        val preview = ReceiptFieldExtractor.extract(
            text = text,
            fileName = fileName,
            messageDateSeconds = request.messageDateSeconds,
            preParsedLoads = loads,
        )
        val scores = ReceiptKindClassifier.scores(combinedText(text, fileName))
        val autoSaveLoads = shouldAutoSave(loads, outcome, request, preview, scores)
        val incomplete = if (loads.isEmpty() && looksLikeLoad(scores)) {
            request.parseService.completenessOf(text, referenceMillis, fileName)
        } else {
            null
        }
        return Decision(
            preview = preview,
            loads = loads,
            autoSaveLoads = autoSaveLoads,
            incompleteLoad = incomplete?.takeIf { !it.isComplete },
            outcome = outcome,
        )
    }

    private fun looksLikeLoad(scores: Map<ReceiptKind, Int>): Boolean {
        val loadScore = scores[ReceiptKind.LOAD] ?: 0
        val paycheckScore = scores[ReceiptKind.PAYCHECK] ?: 0
        val fuelScore = maxOf(scores[ReceiptKind.DIESEL] ?: 0, scores[ReceiptKind.DEF] ?: 0)
        return loadScore >= LOAD_SCORE_FLOOR &&
            loadScore > paycheckScore &&
            loadScore >= fuelScore
    }

    private fun shouldAutoSave(
        loads: List<Load>,
        outcome: ParseOutcome?,
        request: Request,
        preview: ReceiptPreview,
        scores: Map<ReceiptKind, Int>,
    ): Boolean {
        val loadScore = scores[ReceiptKind.LOAD] ?: 0
        val paycheckScore = scores[ReceiptKind.PAYCHECK] ?: 0
        val fuelScore = maxOf(scores[ReceiptKind.DIESEL] ?: 0, scores[ReceiptKind.DEF] ?: 0)
        val jsonOk = JsonLoadParser.parseAll(request.text, request.referenceMillis).isNotEmpty()
        val kindOk = preview.kind == ReceiptKind.LOAD ||
            preview.kind == ReceiptKind.UNKNOWN ||
            (loadScore >= 6 && loadScore >= fuelScore)
        return when {
            loads.isEmpty() || blocksAutoSave(outcome) -> false
            jsonOk -> paycheckScore <= loadScore
            else -> paycheckScore < loadScore && kindOk
        }
    }

    // NeedsReview means a complete load was recognized with unusual values (RPM,
    // swapped dates, low rate confidence). The bot saves those right away instead
    // of holding them behind the "Yes / Edit" review prompt.
    private fun blocksAutoSave(outcome: ParseOutcome?): Boolean =
        outcome is ParseOutcome.Incomplete ||
        outcome is ParseOutcome.Rejected ||
        outcome is ParseOutcome.Unrecognized

    internal fun combinedText(text: String, fileName: String?): String {
        val name = fileName?.replace('-', ' ')
        return listOfNotNull(name, text).joinToString("\n")
    }

    private const val LOAD_SCORE_FLOOR = 6
}
