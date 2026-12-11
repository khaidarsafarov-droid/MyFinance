package com.truckerload.presentation.screens.social

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.truckerload.R
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.theme.BrandPalettes
import com.truckerload.presentation.theme.LocalBrandPalette
import com.truckerload.presentation.theme.UiDimens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
@Suppress("MaxLineLength")
fun ProfileAvatar(avatarUrl: String?, initials: String? = null, onHero: Boolean = false, modifier: Modifier = Modifier) {
    val brand = LocalBrandPalette.current
    val context = LocalContext.current
    val model by produceState<Any?>(initialValue = remoteAvatar(avatarUrl), avatarUrl) {
        value = withContext(Dispatchers.IO) { resolveAvatarModel(avatarUrl) }
    }
    val imageRequest = remember(model) {
        model?.let {
            ImageRequest.Builder(context)
                .data(it)
                .crossfade(true)
                .build()
        }
    }
    val hasInitials = !initials.isNullOrBlank()
    val disc = when {
        hasInitials -> BrandPalettes.Dark.goldTagBg
        onHero -> BrandPalettes.Dark.goldTagBg
        else -> brand.container
    }
    val mark = if (hasInitials) BrandPalettes.Dark.goldTagText else brand.primary

    Box(
        modifier = modifier
            .size(UiDimens.AvatarProfile)
            .clip(CircleShape)
            .background(disc),
        contentAlignment = Alignment.Center,
    ) {
        if (imageRequest != null) {
            SubcomposeAsyncImage(
                model = imageRequest,
                contentDescription = stringResource(R.string.profile_photo),
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                loading = {
                    CircularProgressIndicator(
                        modifier = Modifier.size(28.dp),
                        strokeWidth = 2.dp,
                        color = brand.primary,
                    )
                },
                error = { AvatarFallback(initials, mark, onHero) },
            )
        } else {
            AvatarFallback(initials, mark, onHero)
        }
    }
}

@Composable
private fun AvatarFallback(initials: String?, mark: Color, onHero: Boolean) {
    if (!initials.isNullOrBlank()) {
        Text(
            text = initials,
            color = mark,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
    } else {
        Icon(
            imageVector = AppIcons.Person,
            contentDescription = null,
            modifier = Modifier.size(32.dp),
            tint = if (onHero) BrandPalettes.Dark.goldOnHero else mark,
        )
    }
}

private fun remoteAvatar(avatarUrl: String?): String? = avatarUrl?.takeIf { isRemoteOrUri(it) }

private fun resolveAvatarModel(avatarUrl: String?): Any? {
    val url = avatarUrl?.takeIf { it.isNotBlank() } ?: return null
    return if (isRemoteOrUri(url)) url else File(url).takeIf { it.exists() }
}

private fun isRemoteOrUri(avatarUrl: String): Boolean = when {
    avatarUrl.startsWith("http://") -> true
    avatarUrl.startsWith("https://") -> true
    avatarUrl.startsWith("file://") -> true
    avatarUrl.startsWith("content://") -> true
    else -> false
}
