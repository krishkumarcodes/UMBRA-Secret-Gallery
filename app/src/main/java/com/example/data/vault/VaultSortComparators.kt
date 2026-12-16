package com.example.data.vault

import com.example.data.db.MediaItem

enum class VaultSortKey(val label: String) {
    NEWEST("Newest first"),
    OLDEST("Oldest first"),
    NAME("Name A–Z"),
    SIZE("Largest first"),
    DATE_IMPORTED("Recently imported"),
    TYPE("Type")
}

object VaultSortComparators {
    /**
     * Exact deterministic comparators matching UmbraDao SQL ORDER BY clauses.
     * Every branch terminates with an unambiguous `id` tie-breaker so equal dates/sizes/names
     * never produce inconsistent ordering across queries, grids, Search, or the viewer snapshot.
     */
    fun comparatorFor(sortKey: VaultSortKey): Comparator<MediaItem> = when (sortKey) {
        VaultSortKey.NEWEST -> compareByDescending<MediaItem> { it.dateTaken }.thenByDescending { it.id }
        VaultSortKey.OLDEST -> compareBy<MediaItem> { it.dateTaken }.thenBy { it.id }
        VaultSortKey.NAME -> compareBy<MediaItem> { it.originalName.lowercase() }.thenByDescending { it.id }
        VaultSortKey.SIZE -> compareByDescending<MediaItem> { it.size }.thenByDescending { it.id }
        VaultSortKey.DATE_IMPORTED -> compareByDescending<MediaItem> { it.dateImported }.thenByDescending { it.id }
        VaultSortKey.TYPE -> compareBy<MediaItem> { it.type }.thenByDescending { it.dateTaken }.thenByDescending { it.id }
    }

    fun sort(items: List<MediaItem>, sortKey: VaultSortKey): List<MediaItem> {
        if (items.size <= 1) return items
        return items.sortedWith(comparatorFor(sortKey))
    }

    fun isDateSorted(sortKey: VaultSortKey): Boolean =
        sortKey == VaultSortKey.NEWEST || sortKey == VaultSortKey.OLDEST || sortKey == VaultSortKey.DATE_IMPORTED

    fun detectDateSorted(items: List<MediaItem>): Boolean {
        if (items.size < 2) return true
        val descTaken = (0 until items.lastIndex).all { items[it].dateTaken >= items[it + 1].dateTaken }
        val ascTaken = (0 until items.lastIndex).all { items[it].dateTaken <= items[it + 1].dateTaken }
        val descImp = (0 until items.lastIndex).all { items[it].dateImported >= items[it + 1].dateImported }
        return descTaken || ascTaken || descImp
    }
}
