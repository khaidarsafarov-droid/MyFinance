package com.truckerload.presentation.screens.about

import com.truckerload.R
import com.truckerload.presentation.navigation.Routes
import java.util.Locale

/** Same string as Routes.galleryPhotos(), kept literal so the guide list builds in plain JVM tests (no Uri). */
private const val GALLERY_PHOTOS_ROUTE = "gallery/photos"

/** The four guide groups (same order on iOS). */
internal enum class AboutGuideCategory(val titleRes: Int) {
    LOADS(R.string.about_guide_cat_loads),
    MONEY(R.string.about_guide_cat_money),
    DOCS(R.string.about_guide_cat_docs),
    SETUP(R.string.about_guide_cat_setup),
}

/**
 * One numbered "How to use" section. Wording is shared with iOS (docs: guide-text).
 * [route] is the screen the "Open" button jumps to; null when there is no single screen.
 */
@Suppress("MaxLineLength")
internal data class AboutGuideSection(val title: Int, val body: Int, val category: AboutGuideCategory, val route: String? = null)

internal val AboutGuideSections = listOf(
    AboutGuideSection(
        R.string.about_guide_loads_title,
        R.string.about_guide_loads_body,
        AboutGuideCategory.LOADS,
        route = Routes.ADD_LOAD,
    ),
    AboutGuideSection(
        R.string.about_guide_home_title,
        R.string.about_guide_home_body,
        AboutGuideCategory.LOADS,
    ),
    AboutGuideSection(
        R.string.about_guide_dispute_title,
        R.string.about_guide_dispute_body,
        AboutGuideCategory.LOADS,
    ),
    AboutGuideSection(
        R.string.about_guide_goal_title,
        R.string.about_guide_goal_body,
        AboutGuideCategory.MONEY,
    ),
    AboutGuideSection(
        R.string.about_guide_diesel_title,
        R.string.about_guide_diesel_body,
        AboutGuideCategory.MONEY,
        route = Routes.DIESEL,
    ),
    AboutGuideSection(
        R.string.about_guide_paycheck_title,
        R.string.about_guide_paycheck_body,
        AboutGuideCategory.MONEY,
        route = Routes.PAYCHECK,
    ),
    AboutGuideSection(
        R.string.about_guide_tax_title,
        R.string.about_guide_tax_body,
        AboutGuideCategory.MONEY,
        route = Routes.TAX_TRACKER,
    ),
    AboutGuideSection(
        R.string.about_guide_reports_title,
        R.string.about_guide_reports_body,
        AboutGuideCategory.MONEY,
        route = Routes.ANALYTICS,
    ),
    AboutGuideSection(
        R.string.about_guide_map_title,
        R.string.about_guide_map_body,
        AboutGuideCategory.DOCS,
        route = Routes.MAP,
    ),
    AboutGuideSection(
        R.string.about_guide_docs_title,
        R.string.about_guide_docs_body,
        AboutGuideCategory.DOCS,
        route = GALLERY_PHOTOS_ROUTE,
    ),
    AboutGuideSection(
        R.string.about_guide_tools_title,
        R.string.about_guide_tools_body,
        AboutGuideCategory.DOCS,
        route = Routes.MAINTENANCE,
    ),
    AboutGuideSection(
        R.string.about_guide_widget_title,
        R.string.about_guide_widget_body,
        AboutGuideCategory.SETUP,
    ),
    AboutGuideSection(
        R.string.about_guide_telegram_title,
        R.string.about_guide_telegram_body,
        AboutGuideCategory.SETUP,
        route = Routes.SETTINGS,
    ),
    AboutGuideSection(
        R.string.about_guide_backup_title,
        R.string.about_guide_backup_body,
        AboutGuideCategory.SETUP,
        route = Routes.SETTINGS,
    ),
    AboutGuideSection(
        R.string.about_guide_settings_title,
        R.string.about_guide_settings_body,
        AboutGuideCategory.SETUP,
        route = Routes.SETTINGS,
    ),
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

    /** Visible section indexes grouped by category, in guide order; empty groups are dropped. */
    fun grouped(visible: List<Int>): List<Pair<AboutGuideCategory, List<Int>>> {
        val sections = AboutGuideSections
        return AboutGuideCategory.entries.mapNotNull { category ->
            val inGroup = visible.filter { sections[it].category == category }
            if (inGroup.isEmpty()) null else category to inGroup
        }
    }

    private val WHITESPACE = Regex("\\s+")
}
