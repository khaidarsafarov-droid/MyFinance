package com.truckerload.share

import com.truckerload.domain.ingest.ReceiptKind
import com.truckerload.domain.ingest.ReceiptKindClassifier
import com.truckerload.domain.share.FuelFileTypes
import com.truckerload.domain.share.ShareLoadClassifier
import com.truckerload.domain.share.SharedImportKind
import com.truckerload.sync.telegram.MaintenanceReceiptHint

internal data class SharedImportGuess(val kind: SharedImportKind?, val confident: Boolean)

/**
 * Suggests a picker row from text the share pipeline already extracted.
 * A confident load stays on today's direct save. Anything else can be preselected
 * in the picker. Does not parse or save.
 */
internal object SharedImportDetector {

    private val rateCon = Regex(
        """rate[\s\-]*confirmation|\brate\s*con\b|load[\s\-]*confirmation|carrier[\s\-]*rate""",
        RegexOption.IGNORE_CASE,
    )

    private const val CONFIDENT = 4

    fun guess(text: String, fileName: String?, mime: String?): SharedImportGuess {
        val spreadsheet = FuelFileTypes.isSpreadsheet(mime, fileName)
        val load = !spreadsheet && ShareLoadClassifier.read(text, fileName).accept
        val maintenance = !spreadsheet && !load && MaintenanceReceiptHint.matches(text, fileName)
        return when {
            spreadsheet -> SharedImportGuess(SharedImportKind.DIESEL, confident = true)
            load -> SharedImportGuess(SharedImportKind.LOAD, confident = true)
            maintenance -> SharedImportGuess(SharedImportKind.MAINTENANCE, confident = true)
            else -> fromReceipt(text, fileName)
        }
    }

    fun preselect(guess: SharedImportGuess): SharedImportKind? = guess.kind?.takeIf { guess.confident }

    /** True only for a confident load, which keeps the existing direct import. */
    fun opensLoadDirectly(guess: SharedImportGuess): Boolean = guess.confident && guess.kind == SharedImportKind.LOAD

    private fun fromReceipt(text: String, fileName: String?): SharedImportGuess {
        val scores = ReceiptKindClassifier.scores(text, fileName)
        val rate = rateGuess(text, fileName)
        return when (ReceiptKindClassifier.classify(text, fileName)) {
            ReceiptKind.DIESEL, ReceiptKind.DEF ->
                SharedImportGuess(SharedImportKind.DIESEL, confident = fuelScore(scores) >= CONFIDENT)

            ReceiptKind.PAYCHECK ->
                SharedImportGuess(
                    SharedImportKind.PAYCHECK,
                    confident = (scores[ReceiptKind.PAYCHECK] ?: 0) >= CONFIDENT,
                )

            ReceiptKind.LOAD, ReceiptKind.UNKNOWN -> rate
        }
    }

    private fun fuelScore(scores: Map<ReceiptKind, Int>): Int {
        val diesel = scores[ReceiptKind.DIESEL] ?: 0
        val def = scores[ReceiptKind.DEF] ?: 0
        return maxOf(diesel, def)
    }

    private fun rateGuess(text: String, fileName: String?): SharedImportGuess {
        val hay = listOfNotNull(fileName, text).joinToString("\n")
        return if (rateCon.containsMatchIn(hay)) {
            SharedImportGuess(SharedImportKind.RATE_CONFIRMATION, confident = true)
        } else {
            SharedImportGuess(kind = null, confident = false)
        }
    }
}
