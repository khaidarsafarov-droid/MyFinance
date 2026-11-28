package com.truckerload.domain.parser

import android.util.Log
import com.truckerload.domain.model.Load

/**
 * The only public load-parsing entry. Every channel runs the same ranker:
 * each parser proposes candidates, and [LoadCandidateRanker] keeps the group
 * whose rate, miles, and stops agree. Source metadata on [ParseInput] does not
 * pick a parser.
 *
 * Each strategy is isolated: a crash in one does not wipe the others.
 * [parse] keeps the historical [Result] contract and does not alter input text,
 * so existing callers and corpus tests see the same loads. [parseDetailed]
 * sanitizes first and returns a [ParseOutcome] for the bot and add-load UI.
 */
object LoadParsingEngine {
    private const val TAG = "LoadParsingEngine"

    fun parse(input: ParseInput): Result<List<Load>> = runCatching {
        chooseLoads(input.text, input.referenceMillis, input.fileName)
    }

    /**
     * Fault-tolerant entry: size/garbage guard, isolated strategies, quality gate,
     * and a partial-draft fallback when no complete load was ranked.
     */
    fun parseDetailed(input: ParseInput, parseService: MessageParseService = MessageParseService()): ParseOutcome {
        val sanitized = ParseInputSanitizer.sanitize(input.text)
        val clean = sanitized as? ParseInputSanitizer.SanitizeResult.Clean
        val loads = clean?.let { chooseLoads(it.text, input.referenceMillis, input.fileName) }.orEmpty()
        val draft = if (clean != null && loads.isEmpty()) {
            safeRun("extractLoadFields", LoadDraftFields()) {
                parseService.extractLoadFields(clean.text, input.referenceMillis, input.fileName)
            }
        } else {
            LoadDraftFields()
        }
        return when {
            sanitized is ParseInputSanitizer.SanitizeResult.Rejected ->
                ParseOutcome.Rejected(sanitized.reason)

            loads.isNotEmpty() && clean != null ->
                LoadQualityGate.evaluate(clean.text, loads, clean.wasTruncated)

            !draft.isEmpty() && clean != null -> ParseOutcome.Incomplete(
                draft = draft,
                completeness = LoadCompletenessChecker.of(draft),
                hint = PasteParseHint.of(clean.text),
            )

            else -> ParseOutcome.Unrecognized(PasteParseHint.of(clean?.text.orEmpty()))
        }
    }

    /** Ranked draft for form fill. Skips the paycheck/diesel gate so a partial paste still shows fields. */
    internal fun rankedLoad(input: ParseInput): Load? = LoadCandidateRanker.chooseOne(
        candidateGroups(input.text, input.referenceMillis, input.fileName),
    )

    private fun chooseLoads(rawMessage: String, referenceMillis: Long, fileName: String?): List<Load> {
        val chosen = LoadCandidateRanker.choose(
            candidateGroups(rawMessage, referenceMillis, fileName),
        )
        return if (LoadCandidateRanker.keepDespiteReceipt(MessageClassifier.classify(rawMessage), chosen)) {
            chosen
        } else {
            emptyList()
        }
    }

    /** Every parser that can read this text. The ranker, not call order, decides the winner. */
    private fun candidateGroups(rawMessage: String, referenceMillis: Long, fileName: String?): List<LoadParseGroup> {
        val flattened = safeRun("jsonFlatten", "") { JsonLoadParser.flattenToText(rawMessage) }
        val fromFlat = if (flattened.isBlank()) {
            emptyList()
        } else {
            safeStrategy("flexibleFlat") {
                listOfNotNull(
                    FlexibleLoadParser.parseOne(flattened, referenceMillis)?.copy(rawMessage = rawMessage),
                )
            }
        }
        return listOf(
            LoadParseGroup(
                LoadParseSource.JSON,
                safeStrategy("json") { JsonLoadParser.parseAll(rawMessage, referenceMillis) },
            ),
            LoadParseGroup(
                LoadParseSource.RELAY,
                safeStrategy("relay") { LoadMessageParser.parseAll(rawMessage, referenceMillis) },
            ),
            LoadParseGroup(
                LoadParseSource.EDI_204,
                safeStrategy("edi204") {
                    listOfNotNull(Edi204LoadParser.parseOne(rawMessage, referenceMillis))
                },
            ),
            LoadParseGroup(
                LoadParseSource.DELIMITED,
                safeStrategy("delimited") { DelimitedLoadParser.parseAll(rawMessage, referenceMillis) },
            ),
            LoadParseGroup(
                LoadParseSource.TEMPLATE,
                safeStrategy("template") {
                    listOfNotNull(BrokerRateTemplateEngine.parseOne(rawMessage, referenceMillis, fileName))
                },
            ),
            LoadParseGroup(
                LoadParseSource.RATE_CONFIRMATION,
                safeStrategy("rateCon") {
                    listOfNotNull(RateConfirmationLoadParser.parseOne(rawMessage, referenceMillis, fileName))
                },
            ),
            LoadParseGroup(
                LoadParseSource.FLEXIBLE,
                safeStrategy("flexible") {
                    listOfNotNull(FlexibleLoadParser.parseOne(rawMessage, referenceMillis))
                },
            ),
            LoadParseGroup(LoadParseSource.FLEXIBLE, fromFlat),
        )
    }

    @Suppress("MaxLineLength")
    private inline fun safeStrategy(name: String, block: () -> List<Load>): List<Load> = safeRun(name, emptyList(), block)

    @Suppress("TooGenericExceptionCaught", "SwallowedException")
    private inline fun <T> safeRun(name: String, fallback: T, block: () -> T): T = try {
        block()
    } catch (e: kotlin.coroutines.cancellation.CancellationException) {
        throw e
    } catch (e: Throwable) {
        val kind = e.javaClass.simpleName
        runCatching { Log.w(TAG, "Strategy '$name' failed safely: $kind") }
        fallback
    }
}
