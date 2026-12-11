package com.truckerload.domain.share

/**
 * DEF has no column on a diesel row. The location is prefixed the same way
 * Telegram already stores a DEF receipt, and the same way the iOS share sheet does.
 * A vendor already present in [location] is not written twice.
 */
object ShareFuelLocation {

    fun text(marksDef: Boolean, location: String?, vendor: String?): String {
        val place = location?.trim().orEmpty()
        val seller = sellerBeside(place, vendor)
        if (marksDef && place.startsWith(DEF_MARK)) {
            return if (seller.isEmpty()) place else "$place · $seller"
        }
        val mark = if (marksDef) DEF_MARK else ""
        return listOf(mark, place, seller).filter { it.isNotEmpty() }.distinct().joinToString(SEPARATOR)
    }

    private fun sellerBeside(place: String, vendor: String?): String {
        val seller = vendor?.trim().orEmpty()
        if (seller.isEmpty() || place.contains(seller, ignoreCase = true)) return ""
        return seller
    }

    private const val DEF_MARK = "DEF"
    private const val SEPARATOR = " · "
}
