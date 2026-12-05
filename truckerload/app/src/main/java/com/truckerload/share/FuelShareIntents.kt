package com.truckerload.share

import android.content.Intent
import android.net.Uri
import androidx.core.content.IntentCompat
import com.truckerload.domain.share.FuelFileTypes
import com.truckerload.domain.share.ImportDestination
import com.truckerload.domain.share.SharedImportCatalog
import java.util.Locale

internal data class NamedTarget(val uri: Uri, val name: String?)

internal sealed class FuelShareDecision {
    data class ImportDiesel(val uri: Uri, val displayName: String) : FuelShareDecision()
    data class RejectedFile(val displayName: String) : FuelShareDecision()
    data object MissingFile : FuelShareDecision()
    data object NotFuel : FuelShareDecision()
}

/**
 * Reads ACTION_SEND, ACTION_SEND_MULTIPLE, and ACTION_VIEW for fuel spreadsheets.
 * Other files stay on the existing load share path.
 */
internal object FuelShareIntents {

    fun read(intent: Intent?, displayName: (Uri) -> String?): FuelShareDecision {
        if (intent == null || !isIncoming(intent.action)) return FuelShareDecision.NotFuel
        val targets = uris(intent).map { uri -> named(uri, displayName) }
        return decide(intent.type, targets)
    }

    fun decide(mime: String?, targets: List<NamedTarget>): FuelShareDecision {
        if (!couldBeFuel(mime, targets)) return FuelShareDecision.NotFuel
        return matched(mime, targets)
    }

    /** Valid spreadsheet URI → existing diesel workbook import. */
    fun route(decision: FuelShareDecision, mime: String?): ImportDestination? {
        val diesel = decision as? FuelShareDecision.ImportDiesel ?: return null
        return SharedImportCatalog.dieselSpreadsheet(mime, diesel.displayName)
    }

    fun intentKey(intent: Intent?): String {
        if (intent == null) return ""
        val ids = uris(intent).joinToString(",") { it.toString() }
        return listOf(intent.action, intent.type, intent.dataString, ids).joinToString("|")
    }

    private fun matched(mime: String?, targets: List<NamedTarget>): FuelShareDecision {
        if (targets.isEmpty()) return FuelShareDecision.MissingFile
        val match = targets.firstOrNull { looksLikeSheet(mime, it) }
        return if (match != null) {
            val label = FuelFileTypes.spreadsheetLabel(match.name, match.uri.toString())
            FuelShareDecision.ImportDiesel(match.uri, label.ifBlank { match.name.orEmpty() })
        } else {
            FuelShareDecision.RejectedFile(targets.first().name.orEmpty())
        }
    }

    private fun couldBeFuel(mime: String?, targets: List<NamedTarget>): Boolean {
        val type = FuelFileTypes.mime(mime)
        val known = FuelFileTypes.isSpreadsheetMime(mime) || type == FuelFileTypes.OCTET
        val nameless = type.isEmpty() && targets.any { looksLikeSheet(null, it) }
        return known || nameless
    }

    private fun looksLikeSheet(mime: String?, target: NamedTarget): Boolean {
        val byMime = FuelFileTypes.isSpreadsheet(mime, target.name)
        val byUri = FuelFileTypes.octetSpreadsheet(target.name, target.uri.toString())
        return byMime || byUri
    }

    private fun named(uri: Uri, displayName: (Uri) -> String?): NamedTarget {
        val queried = displayName(uri)?.trim()?.takeIf { it.isNotEmpty() }
        return NamedTarget(uri, queried ?: uri.lastPathSegment)
    }

    private fun isIncoming(action: String?): Boolean = action == Intent.ACTION_SEND ||
        action == Intent.ACTION_SEND_MULTIPLE ||
        action == Intent.ACTION_VIEW

    private fun uris(intent: Intent): List<Uri> {
        val fromView = if (intent.action == Intent.ACTION_VIEW) listOfNotNull(intent.data) else emptyList()
        return (fromView + streamExtra(intent) + clipUris(intent))
            .filter { uri ->
                val scheme = uri.scheme?.lowercase(Locale.US)
                scheme == "content" || scheme == "file"
            }
            .distinctBy { it.toString() }
    }

    private fun streamExtra(intent: Intent): List<Uri> = if (intent.action == Intent.ACTION_SEND_MULTIPLE) {
        IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
    } else {
        listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
    }

    private fun clipUris(intent: Intent): List<Uri> {
        val clip = intent.clipData ?: return emptyList()
        return buildList {
            for (index in 0 until clip.itemCount) {
                clip.getItemAt(index)?.uri?.let { add(it) }
            }
        }
    }
}
