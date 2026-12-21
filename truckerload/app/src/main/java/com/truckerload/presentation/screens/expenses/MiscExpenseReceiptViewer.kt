package com.truckerload.presentation.screens.expenses

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.truckerload.R
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.motion.ReportOverlayDepth
import com.truckerload.presentation.motion.SwipeDownDismissBox
import com.truckerload.utils.ShareHelper
import java.io.File

/** Full-screen receipt with pinch-zoom and "Share photo" (free). */
@Composable
fun MiscExpenseReceiptViewer(path: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    ReportOverlayDepth()
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        SwipeDownDismissBox(onDismiss = onDismiss, enabled = scale <= MIN_SCALE) {
            Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = it))) {
                AsyncImage(
                    model = File(path),
                    contentDescription = stringResource(R.string.expense_view_receipt),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                scale = (scale * zoom).coerceIn(MIN_SCALE, MAX_SCALE)
                                offset = if (scale == MIN_SCALE) Offset.Zero else offset + pan
                            }
                        }
                        .graphicsLayer(
                            scaleX = scale,
                            scaleY = scale,
                            translationX = offset.x,
                            translationY = offset.y,
                        ),
                )
                Row(modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(8.dp)) {
                    IconButton(onClick = { ShareHelper(context).sharePhoto(File(path)) }) {
                        Icon(AppIcons.Share, stringResource(R.string.misc_expense_receipt_share), tint = Color.White)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(AppIcons.Close, stringResource(R.string.common_close), tint = Color.White)
                    }
                }
            }
        }
    }
}

private const val MIN_SCALE = 1f
private const val MAX_SCALE = 5f
