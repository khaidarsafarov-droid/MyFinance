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
                OIL_WORDS.any { it in text } || startsWord(text, TO_PREFIX) -> OIL
                TIRE_WORDS.any { it in text } -> TIRES
                INSPECTION_WORDS.any { it in text } -> INSPECTION
                REPAIR_WORDS.any { it in text } -> REPAIR
                else -> OTHER
            }
        }

        /** Russian "ТО" (техобслуживание): "то", "то-1", "то-2"… Only at a word start, never inside a word. */
        private const val TO_PREFIX = "то"

        /**
         * True when [word] occurs as a whole word: the char before is missing or not a letter/digit,
         * and the char after is missing or not a letter ("то", "то-1", "(то)", but not "авто-…" or "тормоз").
         */
        private fun startsWord(text: String, word: String): Boolean {
            var from = 0
            while (true) {
                val at = text.indexOf(word, from)
                if (at < 0) return false
                val before = text.getOrNull(at - 1)
                val after = text.getOrNull(at + word.length)
                val startOk = before == null || !before.isLetterOrDigit()
                val endOk = after == null || !after.isLetter()
                if (startOk && endOk) return true
                from = at + 1
            }
        }

        private val OIL_WORDS = listOf(
            "oil", "pm ", "pm-", "lube", "filter", "масл", "фильтр", "aceite", "lubric", "huile", "vidange",
        )
        private val TIRE_WORDS = listOf("tire", "tyre", "шин", "резин", "llanta", "neumát", "neumat", "pneu")
        private val INSPECTION_WORDS = listOf(
            "inspect", "dot", "техосмотр", "осмотр", "инспек", "inspección", "inspeccion", "contrôle", "controle",
        )
        private val REPAIR_WORDS = listOf("repair", "brake", "ремонт", "тормоз", "repar", "répar", "frein", "freno")
    }
}
