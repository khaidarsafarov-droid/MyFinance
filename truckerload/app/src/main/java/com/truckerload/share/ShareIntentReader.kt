package com.truckerload.share

import android.content.Intent
import android.net.Uri
import androidx.core.content.IntentCompat
import com.truckerload.domain.share.SharePayloadPolicy
import com.truckerload.domain.share.ShareTextBundle

internal data class ShareInbound(val text: String, val streams: List<Uri>, val mimeType: String?, val action: String)

/**
 * Reads ACTION_SEND, ACTION_SEND_MULTIPLE, and ACTION_VIEW without trusting a single extra.
 * Senders put the URI in EXTRA_STREAM, in ClipData, or in the VIEW data.
 */
internal object ShareIntentReader {

    fun read(intent: Intent?): ShareInbound? {
        if (intent == null) return null
        val action = intent.action ?: return null
        if (action != Intent.ACTION_SEND &&
            action != Intent.ACTION_SEND_MULTIPLE &&
            action != Intent.ACTION_VIEW
        ) {
            return null
        }
        val clipText = clipText(intent)
        val text = if (action == Intent.ACTION_VIEW) {
            ""
        } else {
            ShareTextBundle.combine(
                subject = intent.getStringExtra(Intent.EXTRA_SUBJECT),
                extraText = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString(),
                clipText = clipText,
            )
        }
        val streams = uris(intent, action)
        if (action == Intent.ACTION_VIEW && streams.isEmpty()) return null
        if (action != Intent.ACTION_VIEW && streams.isEmpty() && text.isBlank()) return null
        return ShareInbound(
            text = text,
            streams = streams,
            mimeType = intent.type,
            action = action,
        )
    }

    /** Stable for the same incoming intent across rotation, onNewIntent, and process death. */
    fun deliveryKey(intent: Intent?): String? {
        val inbound = read(intent) ?: return null
        val raw = buildString {
            append(inbound.action)
            append('|')
            append(inbound.mimeType.orEmpty())
            append('|')
            append(intent?.dataString.orEmpty())
            inbound.streams.forEach { uri ->
                append('|')
                append(uri)
            }
            append('|')
            append(inbound.text)
        }
        return SharePayloadPolicy.sha256(raw.toByteArray(Charsets.UTF_8))
    }

    private fun uris(intent: Intent, action: String): List<Uri> {
        val fromExtra = when (action) {
            Intent.ACTION_SEND ->
                listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))

            Intent.ACTION_SEND_MULTIPLE ->
                IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()

            else -> listOfNotNull(intent.data)
        }
        val clip = intent.clipData
        val fromClip = if (clip == null) {
            emptyList()
        } else {
            buildList {
                for (index in 0 until clip.itemCount) {
                    clip.getItemAt(index)?.uri?.let { add(it) }
                }
            }
        }
        return (fromExtra + fromClip)
            .filter { uri ->
                val scheme = uri.scheme
                scheme.equals("content", ignoreCase = true) || scheme.equals("file", ignoreCase = true)
            }
            .distinctBy { it.toString() }
            .take(SharePayloadPolicy.MAX_FILES)
    }

    private fun clipText(intent: Intent): String? {
        val clip = intent.clipData ?: return null
        for (index in 0 until clip.itemCount) {
            val text = clip.getItemAt(index)?.text?.toString()?.trim().orEmpty()
            if (text.isNotBlank()) return text
        }
        return null
    }
}
