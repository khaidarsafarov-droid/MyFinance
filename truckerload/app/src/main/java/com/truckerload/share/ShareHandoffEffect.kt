package com.truckerload.share

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import com.truckerload.domain.share.ShareImportDestination
import java.io.File

@Composable
internal fun ShareHandoffEffect(destination: ShareImportDestination, onFiles: suspend (List<ShareKeptFile>) -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(destination) {
        val files = ShareOnceStore(context).takeHandoff(destination) ?: return@LaunchedEffect
        onFiles(files)
    }
}

internal fun ShareKeptFile.contentUri(context: Context): Uri? {
    val file = File(path)
    if (!file.isFile) return null
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
}
