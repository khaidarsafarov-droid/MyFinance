package com.truckerload.presentation.screens.gallery

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.content.FileProvider
import com.truckerload.R
import com.truckerload.utils.ShareHelper
import java.io.File

/** Shares one file or a multi-selection. [ShareHelper] grants read access through FileProvider. */
fun shareGalleryFiles(context: Context, kind: GalleryKind, paths: List<String>): Boolean {
    val files = paths.map { File(it) }.filter { it.isFile }
    if (files.isEmpty()) return false
    val helper = ShareHelper(context)
    return runCatching {
        when (kind) {
            GalleryKind.PHOTOS -> if (files.size == 1) helper.sharePhoto(files.first()) else helper.sharePhotos(files)
            GalleryKind.SCANS -> if (files.size == 1) helper.sharePdf(files.first()) else helper.sharePdfs(files)
        }
    }.isSuccess
}

/** Opens a PDF in an external app. Used as a fallback beside the in-app page viewer. */
fun openGalleryPdf(context: Context, path: String) {
    val file = File(path)
    if (!file.isFile) {
        Toast.makeText(context, context.getString(R.string.photo_file_missing), Toast.LENGTH_SHORT).show()
        return
    }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val view = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, "application/pdf")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    try {
        context.startActivity(Intent.createChooser(view, context.getString(R.string.gallery_open_pdf)))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, context.getString(R.string.photo_file_missing), Toast.LENGTH_SHORT).show()
    }
}
