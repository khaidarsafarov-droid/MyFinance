package com.truckerload.domain.parser

/**
 * Russian spellings of common US freight cities (`Чикаго`, `Даллас`, `Лос-Анджелес`) mapped to
 * `City, ST`. Only names in this closed list are rewritten, so Russian label words
 * (Погрузка, Выгрузка, Ставка, Миль) can never become a city. Used on dispatcher chat text only.
 */
internal object CyrillicCities {
    private const val ENTRIES = "Чикаго=Chicago,IL|Даллас=Dallas,TX|Хьюстон=Houston,TX|Остин=Austin,TX|" +
        "Сан-Антонио=San Antonio,TX|Ларедо=Laredo,TX|Эль-Пасо=El Paso,TX|Атланта=Atlanta,GA|" +
        "Саванна=Savannah,GA|Майами=Miami,FL|Орландо=Orlando,FL|Тампа=Tampa,FL|Джексонвилл=Jacksonville,FL|" +
        "Нашвилл=Nashville,TN|Мемфис=Memphis,TN|Лос-Анджелес=Los Angeles,CA|Сан-Диего=San Diego,CA|" +
        "Сан-Франциско=San Francisco,CA|Сакраменто=Sacramento,CA|Денвер=Denver,CO|Финикс=Phoenix,AZ|" +
        "Лас-Вегас=Las Vegas,NV|Сиэтл=Seattle,WA|Детройт=Detroit,MI|Кливленд=Cleveland,OH|" +
        "Колумбус=Columbus,OH|Цинциннати=Cincinnati,OH|Индианаполис=Indianapolis,IN|Луисвилл=Louisville,KY|" +
        "Шарлотт=Charlotte,NC|Нью-Йорк=New York,NY|Бостон=Boston,MA|Филадельфия=Philadelphia,PA|" +
        "Питтсбург=Pittsburgh,PA|Балтимор=Baltimore,MD|Ньюарк=Newark,NJ|Канзас-Сити=Kansas City,MO|" +
        "Сент-Луис=St. Louis,MO|Миннеаполис=Minneapolis,MN|Милуоки=Milwaukee,WI|Омаха=Omaha,NE|" +
        "Оклахома-Сити=Oklahoma City,OK|Бирмингем=Birmingham,AL|Новый Орлеан=New Orleans,LA|" +
        "Солт-Лейк-Сити=Salt Lake City,UT|Бойсе=Boise,ID"

    private val cities: Map<String, Pair<String, String>> = ENTRIES.split('|').associate { entry ->
        val (ru, en) = entry.split('=')
        val (city, state) = en.split(',')
        ru.lowercase().replace(Regex("[-\\s]+"), " ") to (city to state)
    }

    private val pattern = Regex(
        cities.keys.sortedByDescending { it.length }
            .joinToString("|", prefix = "(?<![\\p{L}\\p{N}])(?:", postfix = ")(?![\\p{L}\\p{N}])") {
                it.split(' ').joinToString("[-\\s]+") { part -> Regex.escape(part) }
            },
        RegexOption.IGNORE_CASE,
    )
    private val stateFollows = Regex("^,?\\s?[A-Z]{2}(?![A-Za-z])")

    /** [raw] with each known Russian city replaced by its English name (and its usual state when none follows). */
    fun toLatin(raw: String): String {
        if (raw.none { it in 'А'..'я' || it == 'ё' || it == 'Ё' }) return raw
        return pattern.replace(raw) { m ->
            val (city, state) = cities.getValue(m.value.lowercase().replace(Regex("[-\\s]+"), " "))
            if (stateFollows.containsMatchIn(raw.substring(m.range.last + 1))) city else "$city, $state"
        }
    }
}
