package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import com.example.UmbraApplication
import com.example.data.db.MediaItem
import com.example.data.db.MediaType
import com.example.data.vault.VaultStorageManager
import com.example.data.vault.VaultThumbKey
import com.example.ui.theme.LocalUmbraTheme
import com.example.ui.theme.UmbraColors
import com.example.ui.theme.UmbraTextStyles
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

object FormatUtils {
    private val dayMonthFmt = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue() = SimpleDateFormat("dd MMM", Locale.getDefault())
    }
    private val yearFmt = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue() = SimpleDateFormat("yyyy", Locale.getDefault())
    }
    private val fullDateFmt = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue() = SimpleDateFormat("MMM dd, yyyy · HH:mm", Locale.getDefault())
    }
    private val mediumDateFmt = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue() = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())
    }
    private val shortDateCommaFmt = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue() = SimpleDateFormat("dd MMM, yyyy", Locale.getDefault())
    }
    private val monthDayFmt = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue() = SimpleDateFormat("MMM dd", Locale.getDefault())
    }
    private val timelineDayFmt = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue() = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
    }
    private val fastScrollDateFmt = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue() = SimpleDateFormat("dd MMM yy", Locale.getDefault())
    }
    private val weekdayFmt = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue() = SimpleDateFormat("EEEE", Locale.getDefault())
    }
    private val monthYearFmt = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue() = SimpleDateFormat("MMMM yyyy", Locale.getDefault())
    }

    fun formatBytes(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
        val gb = mb / 1024.0
        return String.format(Locale.US, "%.2f GB", gb)
    }

    fun formatDuration(ms: Long): String {
        if (ms <= 0L) return "0:00"
        val totalSec = TimeUnit.MILLISECONDS.toSeconds(ms)
        val hrs = totalSec / 3600
        val mins = (totalSec % 3600) / 60
        val secs = totalSec % 60
        return if (hrs > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hrs, mins, secs)
        } else {
            String.format(Locale.US, "%d:%02d", mins, secs)
        }
    }

    fun formatCount(count: Int): String = String.format(Locale.US, "%,d", count)

    fun formatDateDayMonth(ms: Long): Pair<String, String> {
        val d = Date(ms)
        return dayMonthFmt.get()!!.format(d) to yearFmt.get()!!.format(d)
    }

    fun formatFullDate(ms: Long): String = fullDateFmt.get()!!.format(Date(ms))

    fun formatMediumDate(ms: Long): String = mediumDateFmt.get()!!.format(Date(ms))

    fun formatShortDateComma(ms: Long): String = shortDateCommaFmt.get()!!.format(Date(ms))

    fun formatMonthDay(ms: Long): String = monthDayFmt.get()!!.format(Date(ms))

    fun formatTimelineDay(ms: Long): String = timelineDayFmt.get()!!.format(Date(ms))

    fun formatFastScrollDate(ms: Long): String = fastScrollDateFmt.get()!!.format(Date(ms))

    fun formatWeekday(ms: Long = System.currentTimeMillis()): String = weekdayFmt.get()!!.format(Date(ms))

    fun formatMonthYear(ms: Long): String = monthYearFmt.get()!!.format(Date(ms))

    fun trashDaysRemaining(trashedAtMs: Long?, nowMs: Long = System.currentTimeMillis()): Int {
        if (trashedAtMs == null) return 30
        val elapsedDays = TimeUnit.MILLISECONDS.toDays((nowMs - trashedAtMs).coerceAtLeast(0L)).toInt()
        return (30 - elapsedDays).coerceIn(0, 30)
    }
}

@Composable
fun MediaThumbnailBox(
    item: MediaItem,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 16.dp,
    isSelected: Boolean = false,
    selectionMode: Boolean = false,
    showBadges: Boolean = true,
    daysLeftBadge: Int? = null,
    thumbVersion: Int = 0
) {
    val theme = LocalUmbraTheme.current
    val context = LocalContext.current
    val density = LocalDensity.current
    val storage = remember(context) {
        (context.applicationContext as UmbraApplication).container.storageManager
    }
    val shape = RoundedCornerShape(cornerRadius)

    val tileScale by animateFloatAsState(
        targetValue = if (isSelected) 0.94f else 1f,
        animationSpec = tween(durationMillis = if (theme.reduceMotion) 0 else 120, easing = FastOutSlowInEasing),
        label = "tile_scale_select"
    )

    BoxWithConstraints(
        modifier = modifier
            .semantics {
                if (selectionMode) {
                    stateDescription = if (isSelected) "Selected" else "Not selected"
                }
            }
            .graphicsLayer {
                scaleX = tileScale
                scaleY = tileScale
            }
            .clip(shape)
            .background(theme.surfaceRaised, shape)
    ) {
        val wPx = if (constraints.hasBoundedWidth) constraints.maxWidth else with(density) { 160.dp.roundToPx() }
        val hPx = if (constraints.hasBoundedHeight) constraints.maxHeight else wPx
        val requiredPx = maxOf(wPx, hPx).coerceAtLeast(160)
        val targetTierPx = storage.pickTierPx(requiredPx)
        val targetPainter = rememberAsyncImagePainter(
            model = VaultThumbKey(item = item, targetTierPx = targetTierPx, version = thumbVersion)
        )
        // If stepping up to a larger tier, immediately render already-cached smaller tier (160px) while sharp tier loads
        val lowerFallbackTier = if (targetTierPx > 160 && !storage.hasExistingTierThumb(item, targetTierPx)) 160 else null
        val fallbackPainter = lowerFallbackTier?.let {
            rememberAsyncImagePainter(
                model = VaultThumbKey(item = item, targetTierPx = it, version = thumbVersion)
            )
        }

        val targetState = targetPainter.state
        val loadError = targetState is AsyncImagePainter.State.Error
        val isLoading = targetState is AsyncImagePainter.State.Loading

        if (item.type == MediaType.OTHER || loadError) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(theme.surfaceRaised),
                contentAlignment = Alignment.Center
            ) {
                PhIcon(
                    resId = if (loadError && item.type != MediaType.OTHER) UmbraIcons.BrokenImage else UmbraIcons.File,
                    contentDescription = item.originalName,
                    tint = theme.textSecondary,
                    modifier = Modifier.size(26.dp)
                )
            }
        } else {
            // Static surfaceRaised placeholder (zero infinite shimmer per Section 9.1)
            if (isLoading && (fallbackPainter == null || fallbackPainter.state !is AsyncImagePainter.State.Success)) {
                Box(modifier = Modifier.fillMaxSize().background(theme.surfaceRaised))
            }
            if (fallbackPainter != null && targetState !is AsyncImagePainter.State.Success) {
                Image(
                    painter = fallbackPainter,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Image(
                painter = targetPainter,
                contentDescription = item.originalName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        // Top-left format indicator (shifted to TopEnd while selecting so top-left check stays clear)
        if (showBadges) {
            val extLower = item.extension.lowercase()
            val formatBadge = when {
                extLower == "gif" -> "GIF"
                extLower in VaultStorageManager.RAW_EXTENSIONS -> "RAW"
                extLower == "heic" || extLower == "heif" -> "HEIC"
                else -> null
            }
            if (formatBadge != null) {
                GlassSurface(
                    shape = CircleShape,
                    overPhoto = true,
                    modifier = Modifier
                        .align(if (selectionMode) Alignment.TopEnd else Alignment.TopStart)
                        .padding(6.dp)
                ) {
                    Text(
                        text = formatBadge,
                        color = Color.White,
                        style = UmbraTextStyles.Caption,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
        }

        // Favorite small white heart top-right
        if (showBadges && item.isFavorite && !selectionMode) {
            GlassSurface(
                shape = CircleShape,
                overPhoto = true,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(22.dp)
            ) {
                PhIcon(
                    resId = UmbraIcons.HeartFill,
                    contentDescription = "Favorite",
                    tint = Color.White,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(12.dp)
                )
            }
        }

        // Trash countdown pill bottom-left ("12d left", Sora numeral font, red when <=3d)
        if (daysLeftBadge != null) {
            val isUrgent = daysLeftBadge <= 3
            GlassSurface(
                shape = CircleShape,
                tintOverride = if (isUrgent) UmbraColors.Destructive.copy(alpha = 0.90f) else null,
                borderColorOverride = if (isUrgent) UmbraColors.Destructive else null,
                overPhoto = true,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp)
            ) {
                Text(
                    text = "${daysLeftBadge}d left",
                    color = Color.White,
                    style = UmbraTextStyles.NumeralsBadge,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                )
            }
        } else if (showBadges && item.type == MediaType.VIDEO) {
            // Video duration pill bottom-left: 12dp rounded, surface @ 80% opacity, tiny play + Sora tabular
            GlassSurface(
                shape = RoundedCornerShape(12.dp),
                tintOverride = theme.surface.copy(alpha = 0.80f),
                borderColorOverride = theme.hairline,
                overPhoto = false,
                showTopHighlight = false,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PhIcon(
                        resId = UmbraIcons.Play,
                        contentDescription = "Video",
                        tint = theme.textPrimary,
                        modifier = Modifier.size(10.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = FormatUtils.formatDuration(item.duration),
                        color = theme.textPrimary,
                        style = UmbraTextStyles.NumeralsBadge
                    )
                }
            }
        }

        // Selection overlay: 2dp white inner border + 24dp check circle top-left (120ms pop-in)
        val checkScale by animateFloatAsState(
            targetValue = if (isSelected) 1f else 0.72f,
            animationSpec = tween(durationMillis = if (theme.reduceMotion) 0 else 120, easing = FastOutSlowInEasing),
            label = "tile_select_pop"
        )
        if (selectionMode) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(if (isSelected) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.22f))
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(7.dp)
                    .size(24.dp)
                    .graphicsLayer {
                        val s = if (isSelected) checkScale else 1f
                        scaleX = s
                        scaleY = s
                    }
                    .clip(CircleShape)
                    .background(if (isSelected) Color.White else Color.Black.copy(alpha = 0.35f))
                    .border(
                        width = 1.5.dp,
                        color = if (isSelected) Color.White else Color.White.copy(alpha = 0.75f),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (isSelected) {
                    PhIcon(
                        resId = UmbraIcons.Check,
                        contentDescription = "Selected",
                        tint = Color(0xFF0A0A0C),
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }

        // Inner hairline border (1dp white 6% unselected; 2dp crisp white when selected)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .border(
                    width = if (isSelected) 2.dp else 1.dp,
                    color = if (isSelected) Color.White else if (theme.isDark) Color.White.copy(alpha = 0.06f) else theme.hairline,
                    shape = shape
                )
        )
    }
}
