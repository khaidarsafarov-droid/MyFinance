package com.truckerload.domain.share

/** How sure the on-device classifier is about the inbound file. */
enum class SmartFileConfidence {
    HIGH,
    MEDIUM,
    LOW,
}

/** Journal the file belongs to after scoring. Maps 1:1 onto [ShareImportType]. */
enum class InboundKind {
    LOAD,
    RATE_CONFIRMATION,
    PAYCHECK,
    DIESEL,
    DEF,
    EXPENSES,
    MAINTENANCE,
    TRUCK,
    OTHER,
    ;

    fun toShareType(): ShareImportType = when (this) {
        LOAD -> ShareImportType.LOAD
        RATE_CONFIRMATION -> ShareImportType.RATE_CONFIRMATION
        PAYCHECK -> ShareImportType.PAYCHECK
        DIESEL -> ShareImportType.DIESEL
        DEF -> ShareImportType.DEF
        EXPENSES -> ShareImportType.EXPENSES
        MAINTENANCE -> ShareImportType.MAINTENANCE
        TRUCK -> ShareImportType.TRUCK
        OTHER -> ShareImportType.OTHER
    }

    companion object {
        fun fromShareType(type: ShareImportType): InboundKind = when (type) {
            ShareImportType.LOAD -> LOAD
            ShareImportType.RATE_CONFIRMATION -> RATE_CONFIRMATION
            ShareImportType.PAYCHECK -> PAYCHECK
            ShareImportType.DIESEL -> DIESEL
            ShareImportType.DEF -> DEF
            ShareImportType.EXPENSES -> EXPENSES
            ShareImportType.MAINTENANCE -> MAINTENANCE
            ShareImportType.TRUCK -> TRUCK
            ShareImportType.OTHER -> OTHER
        }
    }
}

/** Why a PDF cannot be rendered. Preview still offers Save to Other. */
enum class SmartFilePreviewFault {
    CORRUPT,
    PASSWORD,
}

data class SmartFileDuplicate(val existingId: String, val reason: String)

/**
 * Result of [SmartFileClassifier.classify]. Nothing here writes to the journal;
 * the driver still has to tap Save on the target form.
 */
data class SmartFileVerdict(
    val kind: InboundKind,
    val confidence: SmartFileConfidence,
    val scores: Map<InboundKind, Int> = emptyMap(),
    val duplicate: SmartFileDuplicate? = null,
    val previewFault: SmartFilePreviewFault? = null,
) {
    val shareType: ShareImportType get() = kind.toShareType()

    val showCategoryPill: Boolean
        get() = confidence == SmartFileConfidence.HIGH || confidence == SmartFileConfidence.MEDIUM

    val needsPicker: Boolean
        get() = confidence == SmartFileConfidence.LOW
}
