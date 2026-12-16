package com.example.data.vault

/**
 * Frozen immutable viewer snapshot (§1):
 * - Deduplicates ordered IDs while preserving the exact source list order.
 * - Never re-sorts or reloads from live DB queries while the viewer is open.
 * - Tracks explicit deletions/moves/restores and supports deterministic Undo re-insertion at the original index.
 */
data class ViewerSnapshotState(
    val orderedIds: List<Long>,
    val anchorIndex: Int,
    val isTrash: Boolean = false
) {
    val isEmpty: Boolean get() = orderedIds.isEmpty()
    val size: Int get() = orderedIds.size

    fun currentIdAt(page: Int): Long? = orderedIds.getOrNull(page)

    data class RemovalResult(
        val nextSnapshot: ViewerSnapshotState,
        val removedId: Long,
        val removedIndex: Int,
        val neighborId: Long?
    )

    fun removeId(targetId: Long): RemovalResult {
        val idx = orderedIds.indexOf(targetId)
        if (idx < 0) {
            val safeIdx = anchorIndex.coerceIn(0, (orderedIds.size - 1).coerceAtLeast(0))
            return RemovalResult(
                nextSnapshot = this,
                removedId = targetId,
                removedIndex = -1,
                neighborId = orderedIds.getOrNull(safeIdx)
            )
        }
        val remaining = ArrayList<Long>(orderedIds.size - 1).apply {
            for (i in orderedIds.indices) {
                if (i != idx) add(orderedIds[i])
            }
        }
        val nextIdx = if (remaining.isEmpty()) 0 else idx.coerceAtMost(remaining.lastIndex)
        return RemovalResult(
            nextSnapshot = copy(orderedIds = remaining, anchorIndex = nextIdx),
            removedId = targetId,
            removedIndex = idx,
            neighborId = remaining.getOrNull(nextIdx)
        )
    }

    fun reinsertAt(id: Long, originalIndex: Int): ViewerSnapshotState {
        if (id in orderedIds) return this
        val targetIdx = originalIndex.coerceIn(0, orderedIds.size)
        val updated = ArrayList<Long>(orderedIds.size + 1).apply {
            addAll(orderedIds)
            add(targetIdx, id)
        }
        return copy(orderedIds = updated, anchorIndex = targetIdx)
    }

    companion object {
        fun create(rawOrderedIds: List<Long>, initialId: Long, isTrash: Boolean = false): ViewerSnapshotState {
            val seen = HashSet<Long>(rawOrderedIds.size)
            val deduped = ArrayList<Long>(rawOrderedIds.size)
            for (id in rawOrderedIds) {
                if (seen.add(id)) deduped.add(id)
            }
            if (deduped.isEmpty()) {
                return ViewerSnapshotState(emptyList(), 0, isTrash)
            }
            val startIdx = deduped.indexOf(initialId).let { if (it >= 0) it else 0 }
            return ViewerSnapshotState(
                orderedIds = deduped,
                anchorIndex = startIdx,
                isTrash = isTrash
            )
        }
    }
}
