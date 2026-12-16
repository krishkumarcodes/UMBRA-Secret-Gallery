package com.example.data.vault

import androidx.compose.runtime.Immutable
import com.example.data.db.AlbumWithStats
import com.example.data.db.MediaItem
import com.example.data.db.MediaType
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class SearchTypeFilter(val label: String) {
    PHOTO("Photo"),
    VIDEO("Video"),
    GIF("GIF")
}

enum class SearchDatePreset(val label: String) {
    ANY("Any date"),
    TODAY("Today"),
    THIS_WEEK("This week"),
    THIS_MONTH("This month"),
    THIS_YEAR("This year"),
    CUSTOM("Custom range")
}

enum class SearchOrientationFilter(val label: String) {
    PORTRAIT("Portrait"),
    LANDSCAPE("Landscape"),
    SQUARE("Square")
}

enum class SearchSizePreset(val label: String) {
    ANY("Any"),
    UNDER_1MB("< 1 MB"),
    BETWEEN_1_AND_10MB("1–10 MB"),
    OVER_10MB("> 10 MB")
}

enum class SearchDurationPreset(val label: String) {
    ANY("Any"),
    UNDER_30S("< 30s"),
    BETWEEN_30S_5M("30s–5m"),
    OVER_5M("> 5m")
}

@Immutable
data class SearchFilterState(
    val query: String = "",
    val types: Set<SearchTypeFilter> = emptySet(),
    val favoritesOnly: Boolean = false,
    val albumIds: Set<Long> = emptySet(),
    val tags: Set<String> = emptySet(),
    val datePreset: SearchDatePreset = SearchDatePreset.ANY,
    val customStartDateMs: Long? = null,
    val customEndDateMs: Long? = null,
    val orientations: Set<SearchOrientationFilter> = emptySet(),
    val sizePreset: SearchSizePreset = SearchSizePreset.ANY,
    val durationPreset: SearchDurationPreset = SearchDurationPreset.ANY,
    val sortKey: VaultSortKey = VaultSortKey.NEWEST
) {
    val activeFilterCount: Int
        get() {
            var count = 0
            if (types.isNotEmpty()) count++
            if (favoritesOnly) count++
            if (albumIds.isNotEmpty()) count++
            if (tags.isNotEmpty()) count++
            if (datePreset != SearchDatePreset.ANY) count++
            if (orientations.isNotEmpty()) count++
            if (sizePreset != SearchSizePreset.ANY) count++
            if (durationPreset != SearchDurationPreset.ANY) count++
            return count
        }

    val hasAnyCriteria: Boolean
        get() = query.isNotBlank() || activeFilterCount > 0

    fun resetFilters(): SearchFilterState = SearchFilterState(
        query = query,
        sortKey = sortKey
    )

    fun resetAll(): SearchFilterState = SearchFilterState(sortKey = sortKey)
}

object SearchFilterEngine {
    private val diacriticsRegex = Regex("\\p{InCombiningDiacriticalMarks}+")

    private val monthYearFmt = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue() = SimpleDateFormat("MMM yyyy", Locale.US)
    }
    private val fullMonthYearFmt = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue() = SimpleDateFormat("MMMM yyyy", Locale.US)
    }
    private val isoDateFmt = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue() = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    }

    fun normalize(raw: String): String {
        if (raw.isBlank()) return ""
        val decomposed = Normalizer.normalize(raw, Normalizer.Form.NFD)
        return diacriticsRegex.replace(decomposed, "").lowercase(Locale.US).trim()
    }

    fun tokenizeQuery(rawQuery: String): List<String> {
        val norm = normalize(rawQuery)
        if (norm.isEmpty()) return emptyList()
        return norm.split(Regex("\\s+")).filter { it.isNotEmpty() }
    }

    fun filter(
        allMedia: List<MediaItem>,
        albums: List<AlbumWithStats>,
        state: SearchFilterState,
        nowMs: Long = System.currentTimeMillis()
    ): List<MediaItem> {
        val tokens = tokenizeQuery(state.query)
        val albumNamesById = albums.associate { it.id to normalize(it.name) }
        val dateBounds = resolveDateBounds(
            preset = state.datePreset,
            customStartMs = state.customStartDateMs,
            customEndMs = state.customEndDateMs,
            nowMs = nowMs
        )

        val matched = allMedia.filter { item ->
            matchesItem(
                item = item,
                tokens = tokens,
                albumNamesById = albumNamesById,
                state = state,
                dateBounds = dateBounds
            )
        }
        return VaultSortComparators.sort(matched, state.sortKey)
    }

    fun matchesItem(
        item: MediaItem,
        tokens: List<String>,
        albumNamesById: Map<Long, String>,
        state: SearchFilterState,
        dateBounds: Pair<Long, Long>?
    ): Boolean {
        // 1. Text query: space-separated AND tokens, case/accent-insensitive
        if (tokens.isNotEmpty()) {
            val searchable = buildSearchableText(item, albumNamesById[item.albumId])
            for (token in tokens) {
                if (!searchable.contains(token)) return false
            }
        }

        // 2. Type group (OR within group)
        if (state.types.isNotEmpty()) {
            val matchesType = state.types.any { t ->
                when (t) {
                    SearchTypeFilter.GIF -> item.extension.equals("gif", ignoreCase = true)
                    SearchTypeFilter.VIDEO -> item.type == MediaType.VIDEO
                    SearchTypeFilter.PHOTO -> item.type == MediaType.IMAGE && !item.extension.equals("gif", ignoreCase = true)
                }
            }
            if (!matchesType) return false
        }

        // 3. Favorites only
        if (state.favoritesOnly && !item.isFavorite) return false

        // 4. Albums group (OR within group)
        if (state.albumIds.isNotEmpty()) {
            val albId = item.albumId ?: return false
            if (albId !in state.albumIds) return false
        }

        // 5. Tags group (OR within group)
        if (state.tags.isNotEmpty()) {
            val itemTags = TagRules.parseTags(item.tags).map { normalize(it) }.toSet()
            val anyTag = state.tags.any { normalize(it) in itemTags }
            if (!anyTag) return false
        }

        // 6. Date range
        if (dateBounds != null) {
            val ts = item.dateTaken.takeIf { it > 0L } ?: item.dateImported
            if (ts < dateBounds.first || ts > dateBounds.second) return false
        }

        // 7. Orientation group (OR within group)
        if (state.orientations.isNotEmpty()) {
            val orientation = orientationOf(item) ?: return false
            if (orientation !in state.orientations) return false
        }

        // 8. Size preset
        when (state.sizePreset) {
            SearchSizePreset.ANY -> Unit
            SearchSizePreset.UNDER_1MB -> if (item.size >= 1_048_576L) return false
            SearchSizePreset.BETWEEN_1_AND_10MB -> if (item.size < 1_048_576L || item.size > 10_485_760L) return false
            SearchSizePreset.OVER_10MB -> if (item.size <= 10_485_760L) return false
        }

        // 9. Duration preset (video duration; non-videos excluded when duration filter active)
        when (state.durationPreset) {
            SearchDurationPreset.ANY -> Unit
            SearchDurationPreset.UNDER_30S -> if (item.type != MediaType.VIDEO || item.duration >= 30_000L) return false
            SearchDurationPreset.BETWEEN_30S_5M -> if (item.type != MediaType.VIDEO || item.duration < 30_000L || item.duration > 300_000L) return false
            SearchDurationPreset.OVER_5M -> if (item.type != MediaType.VIDEO || item.duration <= 300_000L) return false
        }

        return true
    }

    private fun buildSearchableText(item: MediaItem, normalizedAlbumName: String?): String {
        val ts = item.dateTaken.takeIf { it > 0L } ?: item.dateImported
        val dateObj = Date(ts)
        val typeWord = when {
            item.extension.equals("gif", ignoreCase = true) -> "gif photo image"
            item.type == MediaType.VIDEO -> "video"
            else -> "photo image"
        }
        val raw = buildString {
            append(item.originalName).append(' ')
            if (!normalizedAlbumName.isNullOrBlank()) append(normalizedAlbumName).append(' ')
            if (item.tags.isNotBlank()) append(item.tags.replace(',', ' ')).append(' ')
            append(monthYearFmt.get()!!.format(dateObj)).append(' ')
            append(fullMonthYearFmt.get()!!.format(dateObj)).append(' ')
            append(isoDateFmt.get()!!.format(dateObj)).append(' ')
            append(typeWord)
        }
        return normalize(raw)
    }

    fun orientationOf(item: MediaItem): SearchOrientationFilter? {
        if (item.width <= 0 || item.height <= 0) return null
        val ratio = item.width.toFloat() / item.height.toFloat()
        return when {
            kotlin.math.abs(ratio - 1f) <= 0.08f -> SearchOrientationFilter.SQUARE
            item.height > item.width -> SearchOrientationFilter.PORTRAIT
            else -> SearchOrientationFilter.LANDSCAPE
        }
    }

    fun resolveDateBounds(
        preset: SearchDatePreset,
        customStartMs: Long?,
        customEndMs: Long?,
        nowMs: Long = System.currentTimeMillis()
    ): Pair<Long, Long>? {
        if (preset == SearchDatePreset.ANY) return null
        val cal = Calendar.getInstance(Locale.getDefault()).apply { timeInMillis = nowMs }
        return when (preset) {
            SearchDatePreset.ANY -> null
            SearchDatePreset.TODAY -> {
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                cal.timeInMillis to nowMs
            }
            SearchDatePreset.THIS_WEEK -> {
                (nowMs - 7L * 24L * 60L * 60L * 1000L) to nowMs
            }
            SearchDatePreset.THIS_MONTH -> {
                cal.set(Calendar.DAY_OF_MONTH, 1)
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                cal.timeInMillis to nowMs
            }
            SearchDatePreset.THIS_YEAR -> {
                cal.set(Calendar.DAY_OF_YEAR, 1)
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                cal.timeInMillis to nowMs
            }
            SearchDatePreset.CUSTOM -> {
                if (customStartMs == null && customEndMs == null) null
                else {
                    val s = customStartMs ?: 0L
                    val e = customEndMs ?: Long.MAX_VALUE
                    minOf(s, e) to maxOf(s, e)
                }
            }
        }
    }
}
