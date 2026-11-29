package com.truckerload.presentation.components

import java.util.Locale

/**
 * Localized US state names for the map. Compact dictionaries — not 200 string
 * resources — and never [Locale.getDisplayCountry], which names countries, not states.
 */
object UsStateDisplayNames {

    private val ENGLISH = mapOf(
        "AL" to "Alabama", "AK" to "Alaska", "AZ" to "Arizona",
        "AR" to "Arkansas", "CA" to "California", "CO" to "Colorado",
        "CT" to "Connecticut", "DE" to "Delaware", "DC" to "Washington, D.C.",
        "FL" to "Florida", "GA" to "Georgia", "HI" to "Hawaii",
        "ID" to "Idaho", "IL" to "Illinois", "IN" to "Indiana",
        "IA" to "Iowa", "KS" to "Kansas", "KY" to "Kentucky",
        "LA" to "Louisiana", "ME" to "Maine", "MD" to "Maryland",
        "MA" to "Massachusetts", "MI" to "Michigan", "MN" to "Minnesota",
        "MS" to "Mississippi", "MO" to "Missouri", "MT" to "Montana",
        "NE" to "Nebraska", "NV" to "Nevada", "NH" to "New Hampshire",
        "NJ" to "New Jersey", "NM" to "New Mexico", "NY" to "New York",
        "NC" to "North Carolina", "ND" to "North Dakota", "OH" to "Ohio",
        "OK" to "Oklahoma", "OR" to "Oregon", "PA" to "Pennsylvania",
        "RI" to "Rhode Island", "SC" to "South Carolina", "SD" to "South Dakota",
        "TN" to "Tennessee", "TX" to "Texas", "UT" to "Utah",
        "VT" to "Vermont", "VA" to "Virginia", "WA" to "Washington",
        "WV" to "West Virginia", "WI" to "Wisconsin", "WY" to "Wyoming",
        "PR" to "Puerto Rico",
    )

    private val RUSSIAN = mapOf(
        "WA" to "Вашингтон", "CA" to "Калифорния", "OR" to "Орегон",
        "ID" to "Айдахо", "MT" to "Монтана", "NV" to "Невада",
        "AZ" to "Аризона", "UT" to "Юта", "WY" to "Вайоминг",
        "NM" to "Нью-Мексико", "CO" to "Колорадо", "OK" to "Оклахома",
        "KS" to "Канзас", "NE" to "Небраска", "SD" to "Южная Дакота",
        "ND" to "Северная Дакота", "MN" to "Миннесота", "WI" to "Висконсин",
        "IA" to "Айова", "MO" to "Миссури", "TX" to "Техас",
        "AR" to "Арканзас", "LA" to "Луизиана", "MS" to "Миссисипи",
        "TN" to "Теннесси", "KY" to "Кентукки", "IL" to "Иллинойс",
        "IN" to "Индиана", "OH" to "Огайо", "MI" to "Мичиган",
        "PA" to "Пенсильвания", "NY" to "Нью-Йорк", "NJ" to "Нью-Джерси",
        "WV" to "Западная Виргиния", "MD" to "Мэриленд", "DE" to "Делавэр",
        "DC" to "Вашингтон (окр.)", "CT" to "Коннектикут", "RI" to "Род-Айленд",
        "MA" to "Массачусетс", "VT" to "Вермонт", "NH" to "Нью-Гэмпшир",
        "ME" to "Мэн", "AL" to "Алабама", "GA" to "Джорджия",
        "FL" to "Флорида", "SC" to "Южная Каролина", "NC" to "Северная Каролина",
        "VA" to "Виргиния", "AK" to "Аляска", "HI" to "Гавайи",
        "PR" to "Пуэрто-Рико",
    )

    /** Only names that differ from English. */
    private val SPANISH = mapOf(
        "DC" to "Washington D. C.", "HI" to "Hawái", "NM" to "Nuevo México",
        "NY" to "Nueva York", "NJ" to "Nueva Jersey", "NC" to "Carolina del Norte",
        "ND" to "Dakota del Norte", "SC" to "Carolina del Sur", "SD" to "Dakota del Sur",
        "WV" to "Virginia Occidental", "PR" to "Puerto Rico",
    )

    /** Only names that differ from English. */
    private val FRENCH = mapOf(
        "CA" to "Californie", "DC" to "Washington D.C.", "FL" to "Floride",
        "GA" to "Géorgie", "HI" to "Hawaï", "LA" to "Louisiane",
        "NM" to "Nouveau-Mexique", "NC" to "Caroline du Nord", "ND" to "Dakota du Nord",
        "PA" to "Pennsylvanie", "SC" to "Caroline du Sud", "SD" to "Dakota du Sud",
        "VA" to "Virginie", "WV" to "Virginie-Occidentale", "PR" to "Porto Rico",
    )

    fun get(code: String, locale: Locale = Locale.getDefault()): String {
        val key = code.uppercase(Locale.ROOT)
        val language = locale.language
        val name = when (language) {
            "ru" -> RUSSIAN[key]
            "es" -> SPANISH[key] ?: ENGLISH[key]
            "fr" -> FRENCH[key] ?: ENGLISH[key]
            else -> ENGLISH[key]
        }
        return name ?: key
    }
}
