package com.example.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.db.MediaItem
import com.example.data.db.MediaType
import com.example.data.db.StorageMode
import com.example.data.prefs.VaultSettings
import com.example.data.vault.MediaDetailedMetadata
import com.example.data.vault.TagRules
import com.example.ui.components.AppSurface
import com.example.ui.components.FormatUtils
import com.example.ui.components.LocalOverlayController
import com.example.ui.components.LocalUmbraHaptics
import com.example.ui.components.MediaThumbnailBox
import com.example.ui.components.OverlayBottomSheet
import com.example.ui.components.PhIcon
import com.example.ui.components.UmbraIcons
import com.example.ui.components.protectFromTapjacking
import com.example.ui.theme.LocalUmbraTheme
import com.example.ui.theme.UmbraColors
import com.example.ui.theme.UmbraTextStyles
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MediaDetailsSheet(
    item: MediaItem,
    albumName: String,
    settings: VaultSettings,
    thumbVersion: Int,
    onInspect: (MediaItem, String, (MediaDetailedMetadata) -> Unit) -> Unit,
    onRemoveLocationData: (MediaItem, (MediaItem?) -> Unit) -> Unit,
    onOpenTagsSheet: () -> Unit,
    onDismiss: () -> Unit
) {
    val theme = LocalUmbraTheme.current
    val overlay = LocalOverlayController.current
    var details by remember(item.id, item.size, item.gpsLat, item.gpsLon, item.tags) {
        mutableStateOf<MediaDetailedMetadata?>(null)
    }
    var strippingGps by remember { mutableStateOf(false) }

    LaunchedEffect(item.id, item.size, item.gpsLat, item.gpsLon) {
        onInspect(item, albumName) { result ->
            details = result
        }
    }

    val typePillLabel = remember(item.extension, item.type) {
        val ext = item.extension.ifBlank { item.type }.uppercase(Locale.US)
        val kind = when (item.type) {
            MediaType.VIDEO -> "Video"
            MediaType.IMAGE -> "Image"
            else -> "File"
        }
        "$ext · $kind"
    }

    OverlayBottomSheet(
        key = "media_details_${item.id}",
        onDismiss = onDismiss,
        footer = {
            AppSurface(
                shape = CircleShape,
                colorOverride = theme.accent,
                borderColorOverride = theme.accent,
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text(
                    text = "Done",
                    style = UmbraTextStyles.BodyLSemiBold,
                    color = theme.onAccent,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
        }
    ) {
        // Header: 56dp squircle thumb, Title M filename, small type pill (tapjacking-protected sheet)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .protectFromTapjacking(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            MediaThumbnailBox(
                item = item,
                cornerRadius = 14.dp,
                showBadges = false,
                thumbVersion = thumbVersion,
                modifier = Modifier.size(56.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = item.originalName,
                    style = UmbraTextStyles.TitleM,
                    color = theme.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(theme.surfaceRaised)
                        .border(1.dp, theme.hairline, CircleShape)
                        .padding(horizontal = 10.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = typePillLabel,
                        style = UmbraTextStyles.Caption,
                        color = theme.textSecondary
                    )
                }
            }
        }

        val d = details
        val sizeText = "${FormatUtils.formatBytes(item.size)} (${String.format(Locale.US, "%,d", item.size)} bytes)"
        val dateLabel = if (d?.hasCaptureDate == true) "Date taken" else "Date modified"
        val dateValue = FormatUtils.formatFullDate(d?.dateTakenMs ?: item.dateTaken)

        DetailsSectionHeader("File")
        DetailsCopyRow("Name", item.originalName)
        DetailsCopyRow("Format", item.mime)
        DetailsCopyRow("Size", sizeText, useSora = true)
        DetailsCopyRow(dateLabel, dateValue, useSora = true)
        DetailsCopyRow("Date imported", FormatUtils.formatFullDate(item.dateImported), useSora = true)
        DetailsCopyRow("Album", albumName)
        val storageLabel = when {
            item.encrypted || item.storageMode == StorageMode.AES -> "Encrypted (AES-256-GCM)"
            item.storageMode == StorageMode.SHIELD -> "Shield storage (Obfuscated)"
            else -> "Standard private storage"
        }
        DetailsCopyRow("Storage", storageLabel)
        DetailsCopyRow("ID", d?.shortId ?: item.uuid.take(8).uppercase(Locale.US), useSora = true, showDivider = false)

        if (item.type == MediaType.IMAGE && (d?.width ?: item.width) > 0 && (d?.height ?: item.height) > 0) {
            val w = d?.width ?: item.width
            val h = d?.height ?: item.height
            val mp = (w.toDouble() * h.toDouble()) / 1_000_000.0
            DetailsSectionHeader("Image")
            DetailsCopyRow("Resolution", "$w × $h px", useSora = true)
            DetailsCopyRow("Megapixels", String.format(Locale.US, "%.1f MP", mp), useSora = true, showDivider = d?.orientationLabel != null || d?.colorSpace != null || d?.bitDepth != null)
            d?.orientationLabel?.let { DetailsCopyRow("Orientation", it, showDivider = d.colorSpace != null || d.bitDepth != null) }
            d?.colorSpace?.let { DetailsCopyRow("Color space", it, showDivider = d.bitDepth != null) }
            d?.bitDepth?.let { DetailsCopyRow("Bit depth", it, showDivider = false) }
        }

        if (item.type == MediaType.IMAGE && d != null) {
            val cameraRows = buildList<Pair<String, String>> {
                d.make?.let { add("Make" to it) }
                d.model?.let { add("Model" to it) }
                d.lens?.let { add("Lens" to it) }
                d.aperture?.let { add("Aperture" to it) }
                d.shutterSpeed?.let { add("Shutter speed" to it) }
                d.iso?.let { add("ISO" to it) }
                d.focalLength?.let { add("Focal length" to it) }
                d.focalLength35mm?.let { add("35mm equiv." to it) }
                d.flash?.let { add("Flash" to it) }
                d.whiteBalance?.let { add("White balance" to it) }
                d.exposureMode?.let { add("Exposure" to it) }
                d.software?.let { add("Software" to it) }
            }
            if (cameraRows.isNotEmpty()) {
                DetailsSectionHeader("Camera (EXIF)")
                cameraRows.forEachIndexed { idx, (lbl, v) ->
                    DetailsCopyRow(lbl, v, useSora = lbl in setOf("Aperture", "Shutter speed", "ISO", "Focal length", "35mm equiv."), showDivider = idx < cameraRows.lastIndex)
                }
            }
        }

        if (!settings.stripLocationOnImport && d?.latitude != null && d.longitude != null) {
            DetailsSectionHeader("Location")
            val coords = String.format(Locale.US, "%.5f, %.5f", d.latitude, d.longitude)
            DetailsCopyRow("Coordinates", coords, useSora = true, showDivider = d.altitudeMeters != null)
            d.altitudeMeters?.let { alt ->
                DetailsCopyRow("Altitude", String.format(Locale.US, "%.1f m", alt), useSora = true, showDivider = false)
            }
            if (item.type == MediaType.IMAGE) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Text(
                        text = if (strippingGps) "Removing location data…" else "Remove location data",
                        style = UmbraTextStyles.BodyM,
                        fontWeight = FontWeight.Medium,
                        color = UmbraColors.Destructive,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .clickable(enabled = !strippingGps) {
                                strippingGps = true
                                onRemoveLocationData(item) { updated ->
                                    strippingGps = false
                                    if (updated != null) {
                                        overlay.showSnackbar("Location data removed")
                                    } else {
                                        overlay.showSnackbar("Could not modify location metadata for this file")
                                    }
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }

        if (item.type == MediaType.VIDEO) {
            val w = d?.width ?: item.width
            val h = d?.height ?: item.height
            val dur = d?.durationMs ?: item.duration
            val videoRows = buildList<Pair<String, String>> {
                if (dur > 0L) add("Duration" to FormatUtils.formatDuration(dur))
                if (w > 0 && h > 0) add("Resolution" to "$w × $h px")
                d?.frameRate?.let { add("Frame rate" to it) }
                d?.videoCodec?.let { add("Video codec" to it) }
                d?.bitrateBps?.takeIf { it > 0L }?.let { bps ->
                    val mbps = bps / 1_000_000.0
                    val text = if (mbps >= 1.0) String.format(Locale.US, "%.1f Mbps", mbps) else "${bps / 1000} kbps"
                    add("Bitrate" to text)
                }
                d?.audioCodec?.let { add("Audio codec" to it) }
                d?.sampleRateHz?.takeIf { it > 0 }?.let { sr ->
                    add("Sample rate" to String.format(Locale.US, "%,d Hz", sr))
                }
                d?.videoRotationDeg?.let { add("Rotation" to "$it°") }
            }
            if (videoRows.isNotEmpty()) {
                DetailsSectionHeader("Video")
                videoRows.forEachIndexed { idx, (lbl, v) ->
                    DetailsCopyRow(lbl, v, useSora = lbl in setOf("Duration", "Resolution", "Frame rate", "Bitrate", "Sample rate", "Rotation"), showDivider = idx < videoRows.lastIndex)
                }
            }
        }

        // Tags section with Edit trigger
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Tags",
                style = UmbraTextStyles.Caption,
                fontWeight = FontWeight.SemiBold,
                color = theme.textSecondary
            )
            Text(
                text = "Edit",
                style = UmbraTextStyles.BodyM,
                fontWeight = FontWeight.SemiBold,
                color = theme.accent,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .clickable {
                        onDismiss()
                        onOpenTagsSheet()
                    }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
        val tagList = remember(item.tags) { TagRules.parseTags(item.tags) }
        if (tagList.isEmpty()) {
            Text(
                text = "No tags",
                style = UmbraTextStyles.BodyM,
                color = theme.textTertiary
            )
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                tagList.forEach { tag ->
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(theme.surfaceRaised)
                            .border(1.dp, theme.hairline, CircleShape)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        if (TagRules.isSmartTag(tag)) {
                            PhIcon(
                                resId = UmbraIcons.Sparkle,
                                contentDescription = "Smart tag",
                                tint = theme.textSecondary,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                        Text(
                            text = tag,
                            style = UmbraTextStyles.BodyM,
                            color = theme.textPrimary
                        )
                    }
                }
            }
        }

        DetailsSectionHeader("Vault")
        DetailsCopyRow("Status", "Stored privately inside UMBRA", showDivider = false)
    }
}

@Composable
private fun DetailsSectionHeader(title: String) {
    val theme = LocalUmbraTheme.current
    Text(
        text = title,
        style = UmbraTextStyles.Caption,
        fontWeight = FontWeight.SemiBold,
        color = theme.textSecondary,
        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DetailsCopyRow(
    label: String,
    value: String,
    useSora: Boolean = false,
    showDivider: Boolean = true
) {
    val theme = LocalUmbraTheme.current
    val clipboard = LocalClipboardManager.current
    val haptics = LocalUmbraHaptics.current
    val overlay = LocalOverlayController.current

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .combinedClickable(
                    onClick = {},
                    onLongClick = {
                        haptics.bump()
                        clipboard.setText(AnnotatedString(value))
                        overlay.showSnackbar("Copied $label")
                    }
                )
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Text(
                text = label,
                style = UmbraTextStyles.BodyM,
                color = theme.textSecondary,
                modifier = Modifier.padding(end = 16.dp)
            )
            Text(
                text = value,
                style = if (useSora) UmbraTextStyles.NumeralsBodyM else UmbraTextStyles.BodyM,
                fontWeight = FontWeight.Medium,
                color = theme.textPrimary,
                textAlign = TextAlign.End,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
        if (showDivider) {
            HorizontalDivider(color = theme.hairline, thickness = 0.5.dp)
        }
    }
}
