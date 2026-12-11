package com.truckerload.domain.maintenance

import java.util.Locale

/** Visit category. [key] is the stored and backup value (same on iOS). */
enum class MaintenanceCategory(val key: String) {
    OIL("oil"),
    TIRES("tires"),
    INSPECTION("inspection"),
    REPAIR("repair"),
    OTHER("other"),
    ;

    companion object {
        fun fromKey(raw: String?): MaintenanceCategory {
            val key = raw?.trim()?.lowercase(Locale.US).orEmpty()
            return entries.firstOrNull { it.key == key } ?: OTHER
        }

        /** Guesses the category from a reminder title (EN / RU / ES / FR keywords). */
        fun infer(title: String): MaintenanceCategory {
            val text = title.lowercase(Locale.ROOT)
            return when {
                OIL_WORDS.any { it in text } -> OIL
                TIRE_WORDS.any { it in text } -> TIRES
                INSPECTION_WORDS.any { it in text } -> INSPECTION
                REPAIR_WORDS.any { it in text } -> REPAIR
                else -> OTHER
            }
        }

        private val OIL_WORDS = listOf(
            "oil", "pm ", "pm-", "lube", "filter", "масл", "фильтр", "то-", "aceite", "lubric", "huile", "vidange",
        )
        private val TIRE_WORDS = listOf("tire", "tyre", "шин", "резин", "llanta", "neumát", "neumat", "pneu")
        private val INSPECTION_WORDS = listOf(
            "inspect", "dot", "техосмотр", "осмотр", "инспек", "inspección", "inspeccion", "contrôle", "controle",
        )
        private val REPAIR_WORDS = listOf("repair", "brake", "ремонт", "тормоз", "repar", "répar", "frein", "freno")
    }
}
