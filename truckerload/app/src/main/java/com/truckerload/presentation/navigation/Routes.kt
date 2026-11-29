@file:Suppress("ktlint")

package com.truckerload.presentation.navigation

import android.net.Uri

/**
 * Central navigation contract for Compose destinations and deep-link route builders.
 * Constants define route patterns; helper functions URL-encode path segments before navigation.
 */
object Routes {
    const val HOME = "home"
    const val STATS = "stats"
    const val ANALYTICS = "analytics"
    const val PROFILE = "profile"
    const val PROFILE_SETUP = "profile_setup"
    const val MAP = "map"
    const val LOAD_DETAIL = "load_detail/{loadId}"
    const val ADD_LOAD = "add_load"
    const val EDIT_LOAD = "edit_load/{loadId}?focusFinish={focusFinish}&focusMiles={focusMiles}"
    const val PAYCHECK = "paycheck"
    const val ADD_PAYCHECK = "add_paycheck"
    const val ADD_DIESEL = "add_diesel"
    const val ADD_DIESEL_WITH_ID = "add_diesel?dieselId={dieselId}"
    const val DIESEL = "diesel"
    const val MISC_EXPENSES = "misc_expenses"
    const val MAINTENANCE = "maintenance"
    const val TAX_TRACKER = "tax_tracker"
    const val SETTINGS = "settings"
    const val PRIVACY_SETTINGS = "privacy_settings"
    const val LANGUAGE_SETTINGS = "language_settings"
    const val DISTANCE_UNITS = "distance_units"
    const val ABOUT = "about"
    /** Existing PaywallScreen. The day-7 survey banner can open this after the driver asks for more. */
    const val PAYWALL = "paywall"
    const val IMPROVE = "improve"
    const val CAMERA = "camera"
    const val CAMERA_FOR_LOAD = "camera_load/{loadId}/{tripId}/{loadDate}"
    const val SCANNER = "scanner"
    const val SCANNER_FOR_LOAD = "scanner_load/{loadId}/{tripId}/{loadDate}"
    /** Widget camera/scan: pick one of the last loads, then open attached capture. */
    const val ATTACH_PICK = "attach_pick/{mode}"
    const val SCAN_GALLERY = "scan_gallery"
    const val PHOTO_GALLERY = "photo_gallery"
    const val GALLERY = "gallery/{tab}"
    const val GALLERY_LOAD = "gallery_load/{kind}/{loadKey}"
    const val GALLERY_VIEWER = "gallery_viewer/{kind}/{loadKey}/{startId}"
    const val PHOTO_DETAIL = "photo_detail/{photoId}"
    const val SCAN_DETAIL = "scan_detail/{scanId}"

    fun loadDetail(loadId: String) = "load_detail/${encodePathSegment(loadId)}"
    fun editLoad(loadId: String, focusFinish: Boolean = false, focusMiles: Boolean = false) =
        "edit_load/${encodePathSegment(loadId)}?focusFinish=$focusFinish&focusMiles=$focusMiles"
    fun photoDetail(photoId: String) = "photo_detail/${encodePathSegment(photoId)}"
    fun scanDetail(scanId: String) = "scan_detail/${encodePathSegment(scanId)}"
    fun gallery(tab: String) = "gallery/${encodePathSegment(tab)}"
    fun galleryPhotos() = gallery("photos")
    fun galleryScans() = gallery("scans")
    fun galleryLoad(kind: String, loadKey: String) =
        "gallery_load/${encodePathSegment(kind)}/${encodePathSegment(loadKey)}"
    fun galleryViewer(kind: String, loadKey: String, startId: String) =
        "gallery_viewer/${encodePathSegment(kind)}/${encodePathSegment(loadKey)}/${encodePathSegment(startId)}"
    fun cameraForLoad(loadId: String, tripId: String, loadDate: String): String {
        return "camera_load/${encodePathSegment(loadId)}/${encodePathSegment(tripId)}/${encodePathSegment(loadDate)}"
    }

    fun scannerForLoad(loadId: String, tripId: String, loadDate: String): String {
        return "scanner_load/${encodePathSegment(loadId)}/${encodePathSegment(tripId)}/${encodePathSegment(loadDate)}"
    }

    fun attachPick(mode: String): String = "attach_pick/${encodePathSegment(mode)}"

    fun editDiesel(dieselId: Int): String = "add_diesel?dieselId=$dieselId"

    private fun encodePathSegment(value: String): String =
        Uri.encode(value.ifBlank { "_" }) ?: "_"
}
