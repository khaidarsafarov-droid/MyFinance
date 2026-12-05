package com.truckerload.share

import com.truckerload.domain.share.SharedImportKind

internal data class ShareChooserState(
    val path: String,
    val mime: String?,
    val displayName: String,
    val text: String,
    val preselect: SharedImportKind?,
)
