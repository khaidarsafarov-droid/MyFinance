package com.truckerload.sync.telegram

/** Shop / PM invoices are added in the Maintenance screen, not by the bot. */
object MaintenanceReceiptHint {
    private val TOKENS = listOf(
        "oil change",
        "preventive maintenance",
        "pm service",
        "pm inspection",
        "shop invoice",
        "work order",
        "lube service",
        "техобслуж",
        "техосмотр",
        "замена масла",
        "сервисный чек",
        "чек то",
        "factura de taller",
        "cambio de aceite",
        "facture d'entretien",
        "vidange",
    )

    fun matches(text: String, fileName: String?): Boolean {
        val haystack = "${'$'}{fileName.orEmpty()} ${'$'}text".lowercase()
        if (haystack.isBlank()) return false
        return TOKENS.any { it in haystack }
    }
}
