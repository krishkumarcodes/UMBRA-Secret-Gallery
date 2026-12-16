package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.rememberAsyncImagePainter
import com.example.data.db.AlbumWithStats
import com.example.data.db.MediaItem
import com.example.data.db.MediaType
import com.example.data.vault.ImportProgressState
import com.example.data.vault.VaultThumbKey
import com.example.ui.components.AppChip
import com.example.ui.components.AppSurface
import com.example.ui.components.AppSurfaceTone
import com.example.ui.components.FormatUtils
import com.example.ui.components.OverlayBottomSheet
import com.example.ui.components.OverlayDialog
import com.example.ui.components.OverlayFullscreen
import com.example.ui.components.PhIcon
import com.example.ui.components.UmbraIcons
import com.example.ui.components.UmbraSwitch
import com.example.ui.theme.LocalUmbraTheme
import com.example.ui.theme.SoraFontFamily
import com.example.ui.theme.UmbraColors
import com.example.ui.theme.UmbraTextStyles

@Composable
fun ImportSourceDialog(
    albums: List<AlbumWithStats>,
    defaultAlbumId: Long,
    stripLocation: Boolean,
    onToggleStripLocation: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onPickPhotosVideos: (destAlbumId: Long?, newAlbumName: String?) -> Unit,
    onPickFolder: () -> Unit,
    onPickFiles: (destAlbumId: Long?, newAlbumName: String?) -> Unit,
    onCaptureCamera: (destAlbumId: Long?, newAlbumName: String?, isVideo: Boolean) -> Unit,
    onImportFromClipboard: (destAlbumId: Long?, newAlbumName: String?) -> Unit
) {
    val theme = LocalUmbraTheme.current
    var selectedAlbumId by remember(defaultAlbumId) {
        mutableStateOf<Long?>(if (defaultAlbumId > 0) defaultAlbumId else null)
    }
    var createNewAlbum by remember { mutableStateOf(false) }
    var newAlbumName by remember { mutableStateOf("") }
    var showCameraTypeDialog by remember { mutableStateOf(false) }

    OverlayBottomSheet(
        key = "import_source_sheet",
        onDismiss = onDismiss
    ) {
        Text(
            text = "Import to UMBRA",
            style = UmbraTextStyles.TitleL,
            color = theme.textPrimary
        )
        Text(
            text = "Choose where media goes, then pick a source.",
            style = UmbraTextStyles.BodyM,
            color = theme.textSecondary
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = "Destination",
            style = UmbraTextStyles.Caption,
            color = theme.textSecondary
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                AppChip(
                    label = "Unsorted",
                    selected = !createNewAlbum && selectedAlbumId == null,
                    onClick = { createNewAlbum = false; selectedAlbumId = null }
                )
            }
            item {
                AppChip(
                    label = "New album",
                    selected = createNewAlbum,
                    onClick = { createNewAlbum = true }
                )
            }
            items(albums, key = { it.id }) { alb ->
                AppChip(
                    label = alb.name,
                    selected = !createNewAlbum && selectedAlbumId == alb.id,
                    onClick = { createNewAlbum = false; selectedAlbumId = alb.id }
                )
            }
        }

        if (createNewAlbum) {
            OutlinedTextField(
                value = newAlbumName,
                onValueChange = { newAlbumName = it },
                label = { Text("New album name") },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = theme.textPrimary,
                    unfocusedTextColor = theme.textPrimary,
                    focusedBorderColor = theme.accent,
                    unfocusedBorderColor = theme.hairline,
                    focusedLabelColor = theme.textSecondary,
                    unfocusedLabelColor = theme.textSecondary
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }

        val targetAlbumId = if (createNewAlbum) null else selectedAlbumId
        val targetNewName = if (createNewAlbum && newAlbumName.isNotBlank()) newAlbumName.trim() else null

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clip(RoundedCornerShape(16.dp))
                .clickable { onToggleStripLocation(!stripLocation) },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Remove location data (GPS)",
                style = UmbraTextStyles.BodyL,
                color = theme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp)
            )
            UmbraSwitch(
                checked = stripLocation,
                onCheckedChange = onToggleStripLocation
            )
        }

        Text(
            text = "Source",
            style = UmbraTextStyles.Caption,
            color = theme.textSecondary
        )

        AppSurface(
            shape = RoundedCornerShape(24.dp),
            tone = AppSurfaceTone.RAISED,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                ImportActionRow(
                    iconRes = UmbraIcons.Images,
                    title = "Photos & videos",
                    subtitle = "Pick from your gallery",
                    onClick = { onPickPhotosVideos(targetAlbumId, targetNewName) }
                )
                HorizontalDivider(thickness = 1.dp, color = theme.hairline)
                ImportActionRow(
                    iconRes = UmbraIcons.FolderOpen,
                    title = "Import folder as album",
                    subtitle = "Folder becomes a new album",
                    onClick = onPickFolder
                )
                HorizontalDivider(thickness = 1.dp, color = theme.hairline)
                ImportActionRow(
                    iconRes = UmbraIcons.File,
                    title = "Browse any file",
                    subtitle = "RAW, MKV, AVI and more",
                    onClick = { onPickFiles(targetAlbumId, targetNewName) }
                )
                HorizontalDivider(thickness = 1.dp, color = theme.hairline)
                ImportActionRow(
                    iconRes = UmbraIcons.Camera,
                    title = "Take photo or video",
                    subtitle = "Saved straight into UMBRA",
                    onClick = { showCameraTypeDialog = true }
                )
                HorizontalDivider(thickness = 1.dp, color = theme.hairline)
                ImportActionRow(
                    iconRes = UmbraIcons.Clipboard,
                    title = "From clipboard or share",
                    subtitle = "Paste or share from any app",
                    onClick = { onImportFromClipboard(targetAlbumId, targetNewName) }
                )
            }
        }
    }

    if (showCameraTypeDialog) {
        val targetAlbumId = if (createNewAlbum) null else selectedAlbumId
        val targetNewName = if (createNewAlbum && newAlbumName.isNotBlank()) newAlbumName.trim() else null
        OverlayDialog(
            key = "import_camera_mode_dialog",
            onDismiss = { showCameraTypeDialog = false }
        ) {
            Text(
                text = "Capture directly to UMBRA",
                style = UmbraTextStyles.TitleM,
                color = theme.textPrimary
            )
            Text(
                text = "Uses your system camera app and saves privately into UMBRA without adding a gallery copy.",
                style = UmbraTextStyles.BodyM,
                color = theme.textSecondary
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AppSurface(
                    shape = RoundedCornerShape(16.dp),
                    tone = AppSurfaceTone.RAISED,
                    onClick = {
                        showCameraTypeDialog = false
                        onCaptureCamera(targetAlbumId, targetNewName, false)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        PhIcon(UmbraIcons.Camera, null, tint = theme.textPrimary, modifier = Modifier.size(22.dp))
                        Text("Take photo", style = UmbraTextStyles.BodyLSemiBold, color = theme.textPrimary)
                    }
                }
                AppSurface(
                    shape = RoundedCornerShape(16.dp),
                    tone = AppSurfaceTone.RAISED,
                    onClick = {
                        showCameraTypeDialog = false
                        onCaptureCamera(targetAlbumId, targetNewName, true)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        PhIcon(UmbraIcons.VideoCamera, null, tint = theme.textPrimary, modifier = Modifier.size(22.dp))
                        Text("Record video", style = UmbraTextStyles.BodyLSemiBold, color = theme.textPrimary)
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { showCameraTypeDialog = false }) {
                    Text("Cancel", color = theme.textSecondary)
                }
            }
        }
    }
}

@Composable
private fun ImportActionRow(
    @DrawableRes iconRes: Int,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val theme = LocalUmbraTheme.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(72.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AppSurface(
            shape = CircleShape,
            tone = AppSurfaceTone.SURFACE,
            modifier = Modifier.size(44.dp)
        ) {
            PhIcon(
                resId = iconRes,
                contentDescription = title,
                tint = theme.textPrimary,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(22.dp)
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = UmbraTextStyles.BodyLSemiBold,
                color = theme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = UmbraTextStyles.BodyM,
                color = theme.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        PhIcon(
            resId = UmbraIcons.CaretRight,
            contentDescription = null,
            tint = theme.textTertiary,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
fun ImportProgressOverlay(
    state: ImportProgressState,
    onCancel: () -> Unit,
    onRunInBackground: () -> Unit,
    onRemoveOriginals: (List<Uri>) -> Unit,
    onKeepOriginals: () -> Unit
) {
    if (!state.isImporting && !state.isFinished) return
    val theme = LocalUmbraTheme.current

    if (state.isImporting) {
        OverlayFullscreen(
            key = "import_progress_fullscreen",
            onDismiss = onRunInBackground
        ) {
            BackHandler(onBack = onRunInBackground)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.88f))
                    .navigationBarsPadding()
                    .displayCutoutPadding()
                    .padding(20.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 520.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = "Importing into ${state.targetAlbumName}",
                        style = UmbraTextStyles.Caption,
                        color = Color(0xFFA3A3AD)
                    )

                    val progress = if (state.total > 0) state.current.toFloat() / state.total.toFloat() else 0f
                    Box(modifier = Modifier.size(172.dp), contentAlignment = Alignment.Center) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val stroke = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round)
                            drawArc(
                                color = Color.White.copy(alpha = 0.14f),
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                style = stroke
                            )
                            drawArc(
                                color = Color.White,
                                startAngle = -90f,
                                sweepAngle = 360f * progress,
                                useCenter = false,
                                style = stroke
                            )
                        }
                        if (state.currentThumbUuid != null) {
                            val previewItem = remember(state.currentThumbUuid, state.currentFileName) {
                                MediaItem(
                                    uuid = state.currentThumbUuid,
                                    originalName = state.currentFileName,
                                    mime = "image/jpeg",
                                    type = MediaType.IMAGE,
                                    extension = "jpg",
                                    size = 0L,
                                    width = 0,
                                    height = 0,
                                    dateTaken = 0L,
                                    dateImported = 0L
                                )
                            }
                            Image(
                                painter = rememberAsyncImagePainter(
                                    model = VaultThumbKey(item = previewItem, targetTierPx = 384)
                                ),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(116.dp)
                                    .clip(CircleShape)
                            )
                        } else {
                            Text(
                                text = "${(progress * 100).toInt()}%",
                                style = UmbraTextStyles.TitleL.copy(
                                    fontFamily = SoraFontFamily,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = Color.White
                            )
                        }
                    }

                    Text(
                        text = "Importing ${state.current} of ${state.total}",
                        style = UmbraTextStyles.TitleM.copy(
                            fontFamily = SoraFontFamily,
                            fontFeatureSettings = "tnum"
                        ),
                        color = Color.White
                    )
                    Text(
                        text = state.currentFileName,
                        style = UmbraTextStyles.BodyM,
                        color = Color.White.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${FormatUtils.formatBytes(state.bytesPerSecond)}/s",
                        style = UmbraTextStyles.NumeralsTabularM,
                        color = Color(0xFFA3A3AD)
                    )

                    state.lowStorageWarning?.let { warn ->
                        Text(
                            text = warn,
                            style = UmbraTextStyles.Caption,
                            color = theme.destructive,
                            textAlign = TextAlign.Center
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        AppSurface(
                            shape = CircleShape,
                            colorOverride = Color(0xFF1B1B20),
                            borderColorOverride = Color.White.copy(alpha = 0.14f),
                            onClick = onCancel
                        ) {
                            Text(
                                text = "Cancel",
                                style = UmbraTextStyles.BodyM,
                                color = theme.destructive,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                            )
                        }
                        AppSurface(
                            shape = CircleShape,
                            colorOverride = Color(0xFFF5F5F7),
                            borderColorOverride = Color(0xFFF5F5F7),
                            onClick = onRunInBackground
                        ) {
                            Text(
                                text = "Run in background",
                                style = UmbraTextStyles.BodyM,
                                color = Color(0xFF0A0A0C),
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                            )
                        }
                    }
                }
            }
        }
    } else if (state.isFinished) {
        OverlayDialog(
            key = "import_finished_dialog",
            onDismiss = onKeepOriginals
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                AppSurface(
                    shape = CircleShape,
                    tone = AppSurfaceTone.RAISED,
                    modifier = Modifier.size(48.dp)
                ) {
                    PhIcon(
                        resId = UmbraIcons.CheckCircle,
                        contentDescription = null,
                        tint = theme.success,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(24.dp)
                    )
                }
                Text(
                    text = "${state.importedCount} imported to ${state.targetAlbumName}",
                    style = UmbraTextStyles.TitleM,
                    color = theme.textPrimary,
                    textAlign = TextAlign.Center
                )
                if (state.duplicatesSkipped > 0 || state.failedCount > 0) {
                    Text(
                        text = buildString {
                            if (state.duplicatesSkipped > 0) append("${state.duplicatesSkipped} duplicate(s) skipped")
                            if (state.duplicatesSkipped > 0 && state.failedCount > 0) append(" · ")
                            if (state.failedCount > 0) append("${state.failedCount} failed")
                        },
                        style = UmbraTextStyles.Caption,
                        color = theme.textSecondary,
                        textAlign = TextAlign.Center
                    )
                }

                if (state.sourceUrisForDeletion.isNotEmpty()) {
                    Text(
                        text = "Remove originals from your phone gallery so they stay hidden inside UMBRA?",
                        style = UmbraTextStyles.BodyM,
                        color = theme.textSecondary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .clip(CircleShape)
                            .background(UmbraColors.CtaPastelGradient)
                            .clickable { onRemoveOriginals(state.sourceUrisForDeletion) }
                            .testTag("remove_originals_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Remove originals",
                            style = UmbraTextStyles.BodyLSemiBold,
                            color = Color(0xFF0A0A0C)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        TextButton(onClick = onKeepOriginals) {
                            Text("Keep originals", color = theme.textSecondary)
                        }
                        TextButton(onClick = onKeepOriginals) {
                            Text("Decide later", color = theme.textSecondary)
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.height(4.dp))
                    AppSurface(
                        shape = CircleShape,
                        colorOverride = theme.accent,
                        borderColorOverride = theme.accent,
                        onClick = onKeepOriginals,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Done",
                            style = UmbraTextStyles.BodyLSemiBold,
                            color = theme.onAccent,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(vertical = 14.dp)
                        )
                    }
                }
            }
        }
    }
}
