@file:Suppress("MagicNumber", "ReturnCount", "CyclomaticComplexMethod", "ComplexCondition", "MaxLineLength")

package com.truckerload.domain.share

import com.truckerload.domain.parser.DieselTextParser
import com.truckerload.domain.parser.PaycheckTextParser
import com.truckerload.domain.parser.RateConfirmationLoadParser
import com.truckerload.sync.telegram.MaintenanceReceiptHint

data class SmartFileInput(
    val text: String,
    val fileName: String? = null,
    val format: SharedFileFormat = SharedFileFormat.TEXT,
    val fileHash: String = "",
    val dieselSheet: Boolean = false,
    val previewFault: SmartFilePreviewFault? = null,
)

/**
 * Multi-stage weighted scoring with hard vetoes. Settlement packets that list
 * trips never become a Load. Mixed diesel+DEF receipts stay Diesel.
 */
object SmartFileClassifier {

    fun classify(
        input: SmartFileInput,
        index: ShareImportIndex? = null,
        existingTripId: (String) -> String? = { null },
    ): SmartFileVerdict {
        val text = input.text.replace("\r\n", "\n").trim()
        val header = SmartFileMarkers.headerOf(text)
        val hay = SmartFileMarkers.haystack(text, input.fileName)
        val scores = scoreAll(text, header, hay, input)
        val vetoed = applyVetoes(scores, text, header, hay, input)
        val winner = pickWinner(vetoed, input)
        val confidence = confidenceOf(winner, vetoed, input, text)
        val duplicate = duplicateOf(input, text, index, existingTripId)
        return SmartFileVerdict(
            kind = winner,
            confidence = confidence,
            scores = vetoed,
            duplicate = duplicate,
            previewFault = input.previewFault,
        )
    }

    private fun scoreAll(text: String, header: String, hay: String, input: SmartFileInput): MutableMap<InboundKind, Int> {
        val scores = InboundKind.entries.associateWith { 0 }.toMutableMap()
        scores[InboundKind.PAYCHECK] = paycheckScore(text, header, hay, input.fileName)
        scores[InboundKind.LOAD] = loadScore(text, header, hay, input.fileName)
        scores[InboundKind.RATE_CONFIRMATION] = rateScore(text, hay, input.fileName)
        scores[InboundKind.DIESEL] = dieselScore(text, hay, input)
        scores[InboundKind.DEF] = defScore(hay)
        scores[InboundKind.MAINTENANCE] = maintenanceScore(text, hay, input.fileName)
        scores[InboundKind.EXPENSES] = expenseScore(hay)
        scores[InboundKind.TRUCK] = truckScore(hay, input)
        scores[InboundKind.OTHER] = otherScore(hay, input)
        filenameBoost(scores, input.fileName)
        return scores
    }

    private fun paycheckScore(text: String, header: String, hay: String, fileName: String?): Int {
        var score = SmartFileMarkers.paycheck(hay) * 3
        score += SmartFileMarkers.paycheck(header) * 2
        if (PaycheckTextParser.looksLikePaycheck(text, fileName)) score += 8
        if (SmartFileMarkers.settlementHeaderOrName(header, fileName)) score += 10
        return score
    }

    private fun loadScore(text: String, header: String, hay: String, fileName: String?): Int {
        var score = SmartFileMarkers.load(hay) * 2
        score += SmartFileMarkers.load(header)
        val reading = ShareLoadClassifier.read(text, fileName)
        if (reading.accept) score += 8
        if (reading.hasRate) score += 2
        if (reading.locationCount >= 2) score += 2
        return score
    }

    private fun rateScore(text: String, hay: String, fileName: String?): Int {
        var score = 0
        if (RateConfirmationLoadParser.looksLike(text, fileName)) score += 10
        if (SmartFileMarkers.rateOrLinehaul(hay) && SmartFileMarkers.load(hay) >= 2) score += 4
        return score
    }

    private fun dieselScore(text: String, hay: String, input: SmartFileInput): Int {
        var score = SmartFileMarkers.diesel(hay) * 3
        if (DieselTextParser.looksLikeDiesel(text)) score += 8
        if (input.dieselSheet || SmartFileMarkers.looksLikeDieselSheet(text, input.fileName)) score += 10
        if (input.format == SharedFileFormat.XLSX || input.format == SharedFileFormat.CSV) {
            if (SmartFileMarkers.diesel(hay) > 0) score += 4
        }
        return score
    }

    private fun defScore(hay: String): Int = SmartFileMarkers.def(hay) * 4

    private fun maintenanceScore(text: String, hay: String, fileName: String?): Int {
        var score = SmartFileMarkers.maintenance(hay) * 4
        if (MaintenanceReceiptHint.matches(text, fileName)) score += 8
        return score
    }

    private fun expenseScore(hay: String): Int = SmartFileMarkers.expenses(hay) * 3

    private fun truckScore(hay: String, input: SmartFileInput): Int {
        if (input.format != SharedFileFormat.IMAGE) return 0
        val photo = hay.isBlank() || hay.length < 24
        return if (photo) 2 else 0
    }

    private fun otherScore(hay: String, input: SmartFileInput): Int {
        var score = 1
        if (SmartFileMarkers.pod(hay) && !SmartFileMarkers.rateOrLinehaul(hay)) score += 8
        if (input.previewFault != null) score += 2
        return score
    }

    private fun filenameBoost(scores: MutableMap<InboundKind, Int>, fileName: String?) {
        val name = fileName.orEmpty().lowercase()
        if (name.isBlank()) return
        if (SmartFileMarkers.settlement(name)) scores.add(InboundKind.PAYCHECK, 8)
        if (name.contains("rate") && name.contains("con")) scores.add(InboundKind.RATE_CONFIRMATION, 6)
        if (name.contains("diesel") || name.contains("fuel")) scores.add(InboundKind.DIESEL, 5)
        if (name.contains("settlement") || name.contains("paycheck") || name.contains("paystub")) {
            scores.add(InboundKind.PAYCHECK, 6)
        }
        if (name.contains("maint") || name.contains("invoice") || name.contains("repair")) {
            scores.add(InboundKind.MAINTENANCE, 4)
        }
        if (name.contains("lumper") || name.contains("toll") || name.contains("scale")) {
            scores.add(InboundKind.EXPENSES, 5)
        }
    }

    private fun applyVetoes(
        scores: MutableMap<InboundKind, Int>,
        text: String,
        header: String,
        hay: String,
        input: SmartFileInput,
    ): Map<InboundKind, Int> {
        if (SmartFileMarkers.settlementHeaderOrName(header, input.fileName) ||
            SmartFileMarkers.settlement(hay)
        ) {
            scores[InboundKind.LOAD] = (scores[InboundKind.LOAD] ?: 0) - LOAD_VETO
            scores[InboundKind.RATE_CONFIRMATION] = (scores[InboundKind.RATE_CONFIRMATION] ?: 0) - LOAD_VETO
            scores.add(InboundKind.PAYCHECK, 12)
        }
        val mixedFuel = SmartFileMarkers.dieselAmount(hay) && SmartFileMarkers.defAmount(hay)
        if (mixedFuel || (
                SmartFileMarkers.diesel(hay) > 0 && SmartFileMarkers.def(hay) > 0 &&
                    SmartFileMarkers.dieselAmount(hay)
                )
        ) {
            scores.add(InboundKind.DIESEL, 10)
            scores[InboundKind.DEF] = (scores[InboundKind.DEF] ?: 0) - 4
        }
        if (SmartFileMarkers.pod(hay) && !SmartFileMarkers.rateOrLinehaul(text) &&
            !SmartFileMarkers.settlement(hay)
        ) {
            scores[InboundKind.LOAD] = (scores[InboundKind.LOAD] ?: 0) - LOAD_VETO
            scores[InboundKind.RATE_CONFIRMATION] = (scores[InboundKind.RATE_CONFIRMATION] ?: 0) - 6
            scores.add(InboundKind.OTHER, 10)
        }
        return scores
    }

    private fun pickWinner(scores: Map<InboundKind, Int>, input: SmartFileInput): InboundKind {
        if (input.previewFault != null && (scores.values.maxOrNull() ?: 0) < 6) {
            return InboundKind.OTHER
        }
        val ranked = scores.entries.sortedByDescending { it.value }
        val best = ranked.first()
        if (best.value <= 1) return InboundKind.OTHER
        if (best.key == InboundKind.RATE_CONFIRMATION &&
            (scores[InboundKind.LOAD] ?: 0) >= best.value - 1
        ) {
            return InboundKind.RATE_CONFIRMATION
        }
        if (best.key == InboundKind.LOAD && (scores[InboundKind.RATE_CONFIRMATION] ?: 0) >= 10) {
            return InboundKind.RATE_CONFIRMATION
        }
        return best.key
    }

    private fun confidenceOf(
        winner: InboundKind,
        scores: Map<InboundKind, Int>,
        input: SmartFileInput,
        text: String,
    ): SmartFileConfidence {
        if (input.previewFault != null && text.isBlank()) return SmartFileConfidence.LOW
        val best = scores[winner] ?: 0
        val second = scores.filterKeys { it != winner }.values.maxOrNull() ?: 0
        val gap = best - second
        if (winner == InboundKind.OTHER || winner == InboundKind.TRUCK) {
            return if (best >= 8) SmartFileConfidence.MEDIUM else SmartFileConfidence.LOW
        }
        if (best >= HIGH_SCORE && gap >= HIGH_GAP) return SmartFileConfidence.HIGH
        if (best >= MEDIUM_SCORE) return SmartFileConfidence.MEDIUM
        return SmartFileConfidence.LOW
    }

    private fun duplicateOf(
        input: SmartFileInput,
        text: String,
        index: ShareImportIndex?,
        existingTripId: (String) -> String?,
    ): SmartFileDuplicate? {
        if (index == null) return null
        val hash = input.fileHash.trim()
        if (hash.isNotBlank()) {
            index.findByHash(hash)?.let { return SmartFileDuplicate(it, "hash") }
        }
        val reading = ShareLoadClassifier.read(text, input.fileName)
        if (reading.loadNumber.isNotBlank()) {
            index.findByIdentity(reading.loadNumber, reading.broker)?.let {
                return SmartFileDuplicate(it, "identity")
            }
            existingTripId(reading.loadNumber)?.let { return SmartFileDuplicate(it, "trip") }
        }
        return null
    }

    private fun MutableMap<InboundKind, Int>.add(kind: InboundKind, delta: Int) {
        this[kind] = (this[kind] ?: 0) + delta
    }

    private const val LOAD_VETO = 10
    private const val HIGH_SCORE = 12
    private const val HIGH_GAP = 3
    private const val MEDIUM_SCORE = 6
}
