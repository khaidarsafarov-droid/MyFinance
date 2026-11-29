@file:Suppress("ktlint")

package com.truckerload.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.truckerload.R
import com.truckerload.data.preferences.TelegramTokenStore
import com.truckerload.data.preferences.SettingsDataStore
import androidx.compose.ui.platform.LocalContext
import com.truckerload.data.preferences.ProfileIdentity
import com.truckerload.presentation.di.DriverIdentityViewModel
import com.truckerload.presentation.di.MaintenanceBadgeViewModel
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.navigation.Routes
import com.truckerload.presentation.theme.SoftUiColors
import com.truckerload.presentation.theme.SoftUiShapes
import com.truckerload.presentation.theme.UiDimens
import com.truckerload.utils.FeedbackManager

/**
 * Tablet navigation: compact icon rail on 7–10″ portrait, wide labeled sidebar
 * on large landscape windows. Holds every drawer destination so the overlay
 * drawer is not used in tablet mode.
 */
@Composable
fun TruckLogNavigationRail(
    currentRoute: String?,
    onNavigate: (String) -> Unit,
    onQuickAction: () -> Unit,
    onDrawerNavigate: (DrawerDestination) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    identity: DriverIdentityViewModel = hiltViewModel(),
    maintenanceBadge: MaintenanceBadgeViewModel = hiltViewModel(),
) {
    val socialProfile by identity.socialProfile.collectAsStateWithLifecycle()
    val userProfile by identity.profile.collectAsStateWithLifecycle()
    val defaultDriverName = stringResource(R.string.default_driver_name)
    val displayName = remember(socialProfile, userProfile, defaultDriverName) {
        socialProfile?.displayName
            ?.takeIf { it.isNotBlank() && it !in setOf(defaultDriverName, "Driver", "User") }
            ?: userProfile?.displayName
                ?.takeIf { it.isNotBlank() && it != userProfile?.email }
            ?: defaultDriverName
    }
    val photoUrl = ProfileIdentity.displayPhotoUrl(
        roomAvatar = socialProfile?.avatarUrl,
        providerPhotoUrl = userProfile?.photoUrl,
        customPhoto = userProfile?.customPhoto == true,
    )
    val onItemClick: (TabletRailSpec) -> Unit = { item ->
        activateTabletRailItem(
            item = item,
            onNavigate = onNavigate,
            onDrawerNavigate = onDrawerNavigate,
        )
    }

    val overdue by maintenanceBadge.overdueCount.collectAsStateWithLifecycle()
    val railColor = com.truckerload.presentation.theme.LocalBrandPalette.current.card
    Column(
        modifier = modifier
            .fillMaxHeight()
            .width(if (compact) UiDimens.CompactRailWidth else UiDimens.WideSidebarWidth)
            .background(railColor)
            .border(width = 1.dp, color = com.truckerload.presentation.theme.LocalBrandPalette.current.cardBorder)
            .padding(
                horizontal = if (compact) 8.dp else 16.dp,
                vertical = if (compact) 12.dp else 20.dp,
            ),
    ) {
        if (compact) {
            CompactTabletRailContent(
                currentRoute = currentRoute,
                overdueCount = overdue,
                onItemClick = onItemClick,
                onQuickAction = onQuickAction,
            )
        } else {
            WideTabletRailContent(
                photoUrl = photoUrl,
                displayName = displayName,
                currentRoute = currentRoute,
                overdueCount = overdue,
                onItemClick = onItemClick,
                onQuickAction = onQuickAction,
                onOpenSettings = { onDrawerNavigate(DrawerDestination.SETTINGS) },
            )
        }
    }
}

@Composable
private fun ColumnScope.WideTabletRailContent(
    photoUrl: String?,
    displayName: String,
    currentRoute: String?,
    overdueCount: Int,
    onItemClick: (TabletRailSpec) -> Unit,
    onQuickAction: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    AppBrandLogo(size = 48.dp, cornerRadius = 12.dp)
    Spacer(Modifier.height(12.dp))
    Text(
        text = stringResource(R.string.home_brand_title),
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.onSurface,
    )
    Spacer(Modifier.height(20.dp))
    SidebarAvatar(photoUrl = photoUrl, name = displayName)
    Spacer(Modifier.height(10.dp))
    Text(
        text = stringResource(R.string.tablet_sidebar_greeting, displayName),
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
    Spacer(Modifier.height(20.dp))

    Column(
        modifier = Modifier
            .weight(1f)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        tabletRailPrimaryItems.forEach { dest ->
            val selected = isTabletRailItemSelected(currentRoute, dest)
            SoftSidebarItem(
                selected = selected,
                icon = railIcon(dest, selected),
                label = stringResource(dest.labelRes),
                badgeCount = if (dest.route == Routes.PROFILE) overdueCount else 0,
                onClick = { onItemClick(dest) },
            )
        }
        RailQuickAction(compact = false, onClick = onQuickAction)
        Spacer(Modifier.height(8.dp))
        RailMoreTools(
            currentRoute = currentRoute,
            compact = false,
            onItemClick = onItemClick,
        )
    }

    Spacer(Modifier.height(12.dp))
    BackupSidebarCard(onOpenSettings = onOpenSettings)
}

@Composable
private fun ColumnScope.CompactTabletRailContent(
    currentRoute: String?,
    overdueCount: Int,
    onItemClick: (TabletRailSpec) -> Unit,
    onQuickAction: () -> Unit,
) {
    Text(
        text = stringResource(R.string.home_brand_title),
        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
    )
    Column(
        modifier = Modifier
            .weight(1f)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        tabletRailPrimaryItems.forEach { dest ->
            val selected = isTabletRailItemSelected(currentRoute, dest)
            CompactRailItem(
                selected = selected,
                icon = railIcon(dest, selected),
                label = stringResource(dest.labelRes),
                badgeCount = if (dest.route == Routes.PROFILE) overdueCount else 0,
                onClick = { onItemClick(dest) },
            )
        }
        RailQuickAction(compact = true, onClick = onQuickAction)
        RailMoreTools(
            currentRoute = currentRoute,
            compact = true,
            onItemClick = onItemClick,
        )
    }
}

@Composable
private fun SoftSidebarSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 14.dp, top = 10.dp, bottom = 2.dp),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
@Suppress("MaxLineLength")
private fun CompactRailItem(selected: Boolean, icon: ImageVector, label: String, badgeCount: Int = 0, onClick: () -> Unit) {
    val bg = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
    val fg = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    val spoken = if (badgeCount > 0) {
        stringResource(R.string.nav_profile_due_badge, badgeCount)
    } else {
        label
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .semantics(mergeDescendants = true) {
                this.selected = selected
                role = Role.Tab
                contentDescription = spoken
            }
            .clickable(role = Role.Tab, onClick = onClick)
            .heightIn(min = UiDimens.TouchTarget)
            .padding(vertical = 6.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Box {
            Icon(
                icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(UiDimens.IconNav),
            )
            if (badgeCount > 0) {
                RailDueBadge(count = badgeCount)
            }
        }
        Text(
            text = label,
            color = fg,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
        )
    }
}

@Composable
private fun SidebarAvatar(photoUrl: String?, name: String) {
    Box(
        modifier = Modifier
            .size(64.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary),
        contentAlignment = Alignment.Center,
    ) {
        if (!photoUrl.isNullOrBlank()) {
            AsyncImage(
                model = photoUrl,
                contentDescription = null,
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(),
                contentScale = ContentScale.Crop,
            )
        } else {
            Text(
                text = name.firstOrNull()?.uppercaseChar()?.toString() ?: "T",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onPrimary,
            )
        }
    }
}

@Composable
@Suppress("MaxLineLength")
private fun SoftSidebarItem(selected: Boolean, icon: ImageVector, label: String, badgeCount: Int = 0, onClick: () -> Unit) {
    val bg = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
    val fg = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    val spoken = if (badgeCount > 0) {
        stringResource(R.string.nav_profile_due_badge, badgeCount)
    } else {
        label
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(bg)
            .semantics(mergeDescendants = true) {
                this.selected = selected
                role = Role.Tab
                contentDescription = spoken
            }
            .clickable(role = Role.Tab, onClick = onClick)
            .heightIn(min = UiDimens.TouchTarget)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box {
            Icon(
                icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(UiDimens.IconNav),
            )
            if (badgeCount > 0) {
                RailDueBadge(count = badgeCount)
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = fg,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun BackupSidebarCard(onOpenSettings: () -> Unit) {
    val context = LocalContext.current
    val telegramChatId by remember { SettingsDataStore(context) }
        .observeTelegramChatId()
        .collectAsStateWithLifecycle(null)
    val telegramHasToken = remember { TelegramTokenStore(context).hasToken() }
    val body = when {
        telegramHasToken && telegramChatId != null -> stringResource(R.string.tablet_sidebar_backup_body_synced)
        telegramHasToken -> stringResource(R.string.tablet_sidebar_backup_body_waiting)
        else -> stringResource(R.string.tablet_sidebar_backup_body_unlinked)
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(SoftUiShapes.Card)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                AppIcons.CloudUpload,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
            Text(
                text = stringResource(R.string.tablet_sidebar_backup_title),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.primary)
                .clickable(role = Role.Button, onClick = onOpenSettings)
                .heightIn(min = UiDimens.TouchTarget)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.tablet_sidebar_backup_cta),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onPrimary,
            )
        }
    }
}

@Composable
private fun RailQuickAction(compact: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    if (compact) {
        Box(
            modifier = Modifier
                .padding(vertical = 6.dp)
                .size(UiDimens.TouchTarget)
                .clip(CircleShape)
                .background(cs.primary)
                .clickable(role = Role.Button, onClick = {
                    FeedbackManager.onNavSelect()
                    onClick()
                }),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                AppIcons.Add,
                contentDescription = stringResource(R.string.quick_actions_title),
                tint = cs.onPrimary,
                modifier = Modifier.size(22.dp),
            )
        }
    } else {
        val quickLabel = stringResource(R.string.quick_actions_title)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(cs.primary)
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    contentDescription = quickLabel
                }
                .clickable(role = Role.Button, onClick = {
                    FeedbackManager.onNavSelect()
                    onClick()
                })
                .heightIn(min = UiDimens.TouchTarget)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                AppIcons.Add,
                contentDescription = null,
                tint = cs.onPrimary,
                modifier = Modifier.size(UiDimens.IconNav),
            )
            Text(
                text = quickLabel,
                color = cs.onPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            )
        }
    }
}

@Composable
private fun RailMoreTools(currentRoute: String?, compact: Boolean, onItemClick: (TabletRailSpec) -> Unit) {
    val toolSelected = tabletRailToolItems.any { isTabletRailItemSelected(currentRoute, it) }
    var open by remember { mutableStateOf(toolSelected) }
    LaunchedEffect(toolSelected) {
        if (toolSelected) open = true
    }
    if (compact) {
        CompactRailItem(
            selected = open,
            icon = if (open) AppIcons.ExpandLess else AppIcons.ExpandMore,
            label = stringResource(R.string.nav_more),
            onClick = { open = !open },
        )
    } else {
        SoftSidebarItem(
            selected = open,
            icon = if (open) AppIcons.ExpandLess else AppIcons.ExpandMore,
            label = stringResource(R.string.nav_more),
            onClick = { open = !open },
        )
    }
    if (!open) return
    tabletRailToolItems.forEach { dest ->
        val selected = isTabletRailItemSelected(currentRoute, dest)
        if (!compact) {
            dest.sectionLabelRes?.let { SoftSidebarSectionLabel(stringResource(it)) }
            SoftSidebarItem(
                selected = selected,
                icon = railIcon(dest, selected),
                label = stringResource(dest.labelRes),
                onClick = { onItemClick(dest) },
            )
        } else {
            CompactRailItem(
                selected = selected,
                icon = railIcon(dest, selected),
                label = stringResource(dest.labelRes),
                onClick = { onItemClick(dest) },
            )
        }
    }
}

@Composable
private fun BoxScope.RailDueBadge(count: Int) {
    val label = if (count > 9) "9+" else count.toString()
    Text(
        text = label,
        color = MaterialTheme.colorScheme.onError,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .align(Alignment.TopEnd)
            .offset(x = 8.dp, y = (-6).dp)
            .heightIn(min = 16.dp)
            .background(MaterialTheme.colorScheme.error, CircleShape)
            .padding(horizontal = 4.dp),
    )
}

private fun railIcon(item: TabletRailSpec, selected: Boolean): ImageVector {
    if (item.isLogout) return AppIcons.Logout
    item.drawer?.let { return drawerIcon(it, selected) }
    return when (item.route) {
        Routes.HOME -> if (selected) AppIcons.LocalShipping else AppIcons.LocalShippingOutlined
        Routes.STATS -> if (selected) AppIcons.Flag else AppIcons.FlagOutlined
        Routes.PROFILE -> if (selected) AppIcons.Person else AppIcons.PersonOutlined
        else -> AppIcons.Assignment
    }
}

@Suppress("MaxLineLength")
private fun activateTabletRailItem(item: TabletRailSpec, onNavigate: (String) -> Unit, onDrawerNavigate: (DrawerDestination) -> Unit) {
    when {
        item.route != null -> onNavigate(item.route)
        item.drawer != null -> onDrawerNavigate(item.drawer)
    }
}
