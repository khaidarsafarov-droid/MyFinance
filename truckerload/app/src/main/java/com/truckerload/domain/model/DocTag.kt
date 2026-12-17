package com.truckerload.domain.model

/**
 * Optional document type a driver puts on a load photo or scan (2#7): BOL, rate confirmation,
 * lumper receipt, scale ticket, other receipt. Stored as the enum name in photos.docTag / scans.docTag;
 * null means "not tagged". Shared names with iOS.
 */
enum class DocTag {
    BOL,
    RATE_CON,
    LUMPER,
    SCALE,
    RECEIPT,
    OTHER,
    ;

    companion object {
        /** Null for blank or unknown values, so an old or foreign backup never invents a tag. */
        fun fromStored(value: String?): DocTag? {
            val key = value?.trim()?.uppercase()?.replace('-', '_') ?: return null
            return entries.firstOrNull { it.name == key }
        }

        /** Value to store: the known tag name, or null. */
        fun normalize(value: String?): String? = fromStored(value)?.name
    }
}
