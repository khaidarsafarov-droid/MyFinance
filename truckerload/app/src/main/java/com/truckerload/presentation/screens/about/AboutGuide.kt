package com.truckerload.presentation.screens.about

import com.truckerload.R
import java.util.Locale

/** One numbered "How to use" section. Wording is shared with iOS (docs: guide-text). */
internal data class AboutGuideSection(val titleRes: Int, val bodyRes: Int)

internal val AboutGuideSections = listOf(
    AboutGuideSection(R.string.about_guide_loads_title, R.string.about_guide_loads_body),
    AboutGuideSection(R.string.about_guide_home_title, R.string.about_guide_home_body),
    AboutGuideSection(R.string.about_guide_dispute_title, R.string.about_guide_dispute_body),
    AboutGuideSection(R.string.about_guide_goal_title, R.string.about_guide_goal_body),
    AboutGuideSection(R.string.about_guide_diesel_title, R.string.about_guide_diesel_body),
    AboutGuideSection(R.string.about_guide_paycheck_title, R.string.about_guide_paycheck_body),
    AboutGuideSection(R.string.about_guide_tax_title, R.string.about_guide_tax_body),
    AboutGuideSection(R.string.about_guide_reports_title, R.string.about_guide_reports_body),
    AboutGuideSection(R.string.about_guide_map_title, R.string.about_guide_map_body),
    AboutGuideSection(R.string.about_guide_docs_title, R.string.about_guide_docs_body),
    AboutGuideSection(R.string.about_guide_tools_title, R.string.about_guide_tools_body),
    AboutGuideSection(R.string.about_guide_widget_title, R.string.about_guide_widget_body),
    AboutGuideSection(R.string.about_guide_telegram_title, R.string.about_guide_telegram_body),
    AboutGuideSection(R.string.about_guide_backup_title, R.string.about_guide_backup_body),
    AboutGuideSection(R.string.about_guide_settings_title, R.string.about_guide_settings_body),
)

/** Search over the resolved guide texts. Every word of the query must appear in the title or body. */
internal object AboutGuideSearch {
    fun visibleIndexes(sections: List<Pair<String, String>>, query: String, locale: Locale): List<Int> {
        val words = query.trim().lowercase(locale).split(WHITESPACE).filter { it.isNotEmpty() }
        if (words.isEmpty()) return sections.indices.toList()
        return sections.indices.filter { index ->
            val (title, body) = sections[index]
            val haystack = "$title\n$body".lowercase(locale)
            words.all { haystack.contains(it) }
        }
    }

    /** With a query, matching sections open by themselves; without one, only the ones the driver opened. */
    fun isExpanded(index: Int, query: String, opened: Set<Int>): Boolean = query.isNotBlank() || index in opened

    private val WHITESPACE = Regex("\\s+")
}
