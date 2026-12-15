@file:Suppress("ktlint")

package com.truckerload.data.remote

import org.json.JSONArray
import org.json.JSONObject

/**
 * Telegram Bot API helpers: command Menu (blue Menu button) and leftover
 * reply-keyboard labels. The persistent bottom grid is not used anymore.
 */
object TelegramBotFeatures {

    private const val BTN_HELP = "📋 Help"
    private const val BTN_STATUS = "📊 Status"
    private const val BTN_LOAD = "📦 Load"
    private const val BTN_PAY = "💰 Paycheck"
    private const val BTN_IMPORT = "📥 Import"
    private const val BTN_RESTORE = "🔄 Restore"

    // Legacy Russian labels — still accepted so a leftover keyboard keeps working
    // until the next bot reply hides it.
    private const val LEGACY_BTN_HELP = "📋 Помощь"
    private const val LEGACY_BTN_STATUS = "📊 Статус"
    private const val LEGACY_BTN_LOAD = "📦 Лоуд"
    private const val LEGACY_BTN_PAY = "💰 Зарплата"
    private const val LEGACY_BTN_IMPORT = "📥 Импорт"
    private const val LEGACY_BTN_RESTORE = "🔄 Восстановить"

    private const val MAX_RESTORE_WORDS = 5

    /** Hide the old persistent reply keyboard so chat space is free. */
    fun removeReplyKeyboard(): JSONObject = JSONObject().apply {
        put("remove_keyboard", true)
    }

    fun defaultCommandsJson(): String = commandsArray().toString()

    fun commandsArray(languageCode: String = ""): JSONArray = JSONArray().apply {
        val lang = languageCode.lowercase().substringBefore('-')
        MENU_COMMANDS.forEach { cmd ->
            put(command(cmd.name, desc(lang, cmd.en, cmd.ru, cmd.es, cmd.fr)))
        }
    }

    private val MENU_COMMANDS = listOf(
        Cmd("start", "Start", "Начать", "Empezar", "Démarrer"),
        Cmd("help", "How to use the bot", "Как пользоваться ботом", "Cómo usar el bot", "Comment utiliser le bot"),
        Cmd(
            "status",
            "Data count in the app",
            "Сколько данных в приложении",
            "Datos en la app",
            "Données dans l'appli",
        ),
        Cmd("stats", "Week totals", "Итоги за неделю", "Totales de la semana", "Totaux de la semaine"),
        @Suppress("MaxLineLength")
        Cmd("undo", "Remove the last saved load", "Удалить последний груз", "Quitar la última carga", "Supprimer le dernier chargement"),
        Cmd("dedup", "Remove duplicates", "Удалить дубликаты", "Quitar duplicados", "Supprimer les doublons"),
        @Suppress("MaxLineLength")
        Cmd("export", "Export loads as CSV", "Экспорт грузов в CSV", "Exportar cargas a CSV", "Exporter les chargements en CSV"),
        Cmd("import", "Bulk import loads", "Массовый импорт грузов", "Importar cargas", "Importer des charges"),
        Cmd(
            "cancel",
            "Cancel import or a pending question",
            "Отменить импорт или вопрос",
            "Cancelar importación o pregunta",
            "Annuler l'import ou une question",
        ),
    )

    private data class Cmd(
        val name: String,
        val en: String,
        val ru: String,
        val es: String,
        val fr: String,
    )

    private fun desc(lang: String, en: String, ru: String, es: String, fr: String): String = when (lang) {
        "ru" -> ru
        "es" -> es
        "fr" -> fr
        else -> en
    }

    private fun command(name: String, description: String): JSONObject =
        JSONObject().apply {
            put("command", name)
            put("description", description)
        }

    fun isMenuButtonText(text: String): Boolean = when (text.trim()) {
        BTN_HELP, BTN_STATUS, BTN_LOAD, BTN_PAY, BTN_IMPORT, BTN_RESTORE,
        LEGACY_BTN_HELP, LEGACY_BTN_STATUS, LEGACY_BTN_LOAD, LEGACY_BTN_PAY,
        LEGACY_BTN_IMPORT, LEGACY_BTN_RESTORE,
        -> true
        else -> false
    }

    fun menuButtonToCommand(text: String): String? = when (text.trim()) {
        BTN_HELP, LEGACY_BTN_HELP -> "/help"
        BTN_STATUS, LEGACY_BTN_STATUS -> "/stats"
        BTN_LOAD, LEGACY_BTN_LOAD -> "/help_load"
        BTN_PAY, LEGACY_BTN_PAY -> "/help_pay"
        BTN_IMPORT, LEGACY_BTN_IMPORT -> "/import"
        BTN_RESTORE, LEGACY_BTN_RESTORE -> "/restore"
        else -> null
    }

    /** Menu slash aliases: /load and /paycheck open the same help as the old buttons. */
    fun aliasCommand(text: String): String {
        val t = text.trim()
        return when {
            isSlash(t, "/load") -> "/help_load"
            isSlash(t, "/paycheck") -> "/help_pay"
            else -> t
        }
    }

    fun isRestoreRequest(text: String): Boolean {
        val trimmed = text.trim()
        if (isRestoreCommand(trimmed)) return true
        if (trimmed.contains('\n')) return false
        val normalized = trimmed.lowercase()
            .replace('ё', 'е')
            .replace(Regex("[^a-zа-я0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (normalized.isBlank()) return false
        val words = normalized.split(" ")
        if (words.size > MAX_RESTORE_WORDS) return false
        return words.any { word ->
            word == "restore" ||
                word.startsWith("восстанов") ||
                word.startsWith("востонав")
        }
    }

    private fun isRestoreCommand(text: String): Boolean =
        isSlash(text, "/restore") || isSlash(text, "/восстановить")

    private fun isSlash(text: String, command: String): Boolean {
        val t = text.trim()
        return t.equals(command, ignoreCase = true) ||
            t.startsWith("$command@", ignoreCase = true) ||
            t.startsWith("$command ", ignoreCase = true)
    }
}
