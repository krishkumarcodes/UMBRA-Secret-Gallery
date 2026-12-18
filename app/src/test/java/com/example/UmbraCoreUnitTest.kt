package com.example

import com.example.data.db.AlbumWithStats
import com.example.data.db.MediaItem
import com.example.data.db.MediaType
import com.example.data.security.CryptoManager
import com.example.data.security.PinKeypadHelper
import com.example.data.security.ShieldScrambler
import com.example.data.vault.EditFilter
import com.example.data.vault.EditorColorMath
import com.example.data.vault.FilenameValidator
import com.example.data.vault.SearchDatePreset
import com.example.data.vault.SearchDurationPreset
import com.example.data.vault.SearchFilterEngine
import com.example.data.vault.SearchFilterState
import com.example.data.vault.SearchOrientationFilter
import com.example.data.vault.SearchSizePreset
import com.example.data.vault.SearchTypeFilter
import com.example.data.vault.TagRules
import com.example.data.vault.TrashPolicy
import com.example.data.vault.VaultSortComparators
import com.example.data.vault.VaultSortKey
import com.example.data.vault.VaultStorageManager
import com.example.data.vault.ViewerSnapshotState
import com.example.ui.PinLockoutPolicy
import com.example.ui.components.DragSelectMath
import com.example.ui.components.FormatUtils
import com.example.ui.components.GridGestureCommand
import com.example.ui.components.GridGesturePhase
import com.example.ui.components.GridGestureStateMachine
import com.example.ui.components.UmbraTab
import com.example.ui.navigation.AppRoute
import com.example.ui.navigation.BackAction
import com.example.ui.navigation.NavSmartAlbum
import com.example.ui.navigation.TabNavigationController
import com.example.ui.navigation.TabNavigationUiState
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Calendar
import java.util.Locale
import java.util.Random

class UmbraCoreUnitTest {

    private fun sampleItem(
        id: Long,
        dateTaken: Long = 1_700_000_000_000L,
        dateImported: Long = 1_700_000_000_000L,
        name: String = "photo_$id.jpg",
        size: Long = 1024L
    ): MediaItem = MediaItem(
        id = id,
        uuid = "uuid-$id",
        originalName = name,
        mime = "image/jpeg",
        type = MediaType.IMAGE,
        extension = "jpg",
        size = size,
        width = 1080,
        height = 1920,
        dateTaken = dateTaken,
        dateImported = dateImported
    )

    @Test
    fun pinKeypadHelper_generatesValidUniqueScrambledLayouts() {
        assertTrue(PinKeypadHelper.isValidLayout(PinKeypadHelper.FALLBACK_LAYOUT))
        assertFalse(PinKeypadHelper.isValidLayout("0123456789"))
        assertFalse(PinKeypadHelper.isValidLayout("1234567890"))
        assertFalse(PinKeypadHelper.isValidLayout("7894561230"))
        assertFalse(PinKeypadHelper.isValidLayout("1123456789"))
        assertFalse(PinKeypadHelper.isValidLayout("12345"))
        assertFalse(PinKeypadHelper.isValidLayout("abcdefghij"))

        repeat(50) {
            val layout = PinKeypadHelper.generateScrambledLayout()
            assertEquals(10, layout.length)
            assertEquals(10, layout.toSet().size)
            assertTrue(layout.all { it in '0'..'9' })
            assertNotEquals("0123456789", layout)
            assertTrue("Expected valid layout, got $layout", PinKeypadHelper.isValidLayout(layout))
        }
    }

    @Test
    fun pinLockoutPolicy_enforcesExponentialBackoff() {
        assertEquals(0L, PinLockoutPolicy.lockoutDurationMs(0))
        assertEquals(0L, PinLockoutPolicy.lockoutDurationMs(4))
        assertEquals(30_000L, PinLockoutPolicy.lockoutDurationMs(5))
        assertEquals(60_000L, PinLockoutPolicy.lockoutDurationMs(6))
        assertEquals(5 * 60_000L, PinLockoutPolicy.lockoutDurationMs(7))
        assertEquals(15 * 60_000L, PinLockoutPolicy.lockoutDurationMs(8))
        assertEquals(15 * 60_000L, PinLockoutPolicy.lockoutDurationMs(15))
    }

    @Test
    fun dragSelectMath_handlesForwardReverseShrinkAndDeselect() {
        val ordered = listOf(10L, 20L, 30L, 40L, 50L)
        val indexMap = ordered.withIndex().associate { it.value to it.index }

        // Forward drag from anchor 20 to 40, preserving pre-drag {10}
        val forward = DragSelectMath.computeDragRangeSelection(
            orderedIds = ordered,
            idIndexMap = indexMap,
            anchorId = 20L,
            targetId = 40L,
            preDragIds = setOf(10L),
            isDeselectDrag = false
        )
        assertEquals(setOf(10L, 20L, 30L, 40L), forward)

        // Shrink back toward anchor 20 -> 30 drops 40 while retaining preDrag {10}
        val shrunk = DragSelectMath.computeDragRangeSelection(
            orderedIds = ordered,
            idIndexMap = indexMap,
            anchorId = 20L,
            targetId = 30L,
            preDragIds = setOf(10L),
            isDeselectDrag = false
        )
        assertEquals(setOf(10L, 20L, 30L), shrunk)

        // Reverse drag from anchor 40 back to 10
        val reversed = DragSelectMath.computeDragRangeSelection(
            orderedIds = ordered,
            idIndexMap = indexMap,
            anchorId = 40L,
            targetId = 10L,
            preDragIds = emptySet(),
            isDeselectDrag = false
        )
        assertEquals(setOf(10L, 20L, 30L, 40L), reversed)

        // Deselect drag across 20..30 removes only 20 and 30 from pre-drag selection
        val deselected = DragSelectMath.computeDragRangeSelection(
            orderedIds = ordered,
            idIndexMap = indexMap,
            anchorId = 20L,
            targetId = 30L,
            preDragIds = setOf(10L, 20L, 30L, 50L),
            isDeselectDrag = true
        )
        assertEquals(setOf(10L, 50L), deselected)

        // Missing ID returns null safely
        assertNull(
            DragSelectMath.computeDragRangeSelection(
                orderedIds = ordered,
                idIndexMap = indexMap,
                anchorId = 999L,
                targetId = 20L,
                preDragIds = emptySet(),
                isDeselectDrag = false
            )
        )
    }

    @Test
    fun thumbnailTierSelector_neverDownscalesBelowRequestedWithinMaxCap() {
        assertEquals(160, VaultStorageManager.pickTierPx(90))
        assertEquals(160, VaultStorageManager.pickTierPx(160))
        assertEquals(384, VaultStorageManager.pickTierPx(161))
        assertEquals(384, VaultStorageManager.pickTierPx(384))
        assertEquals(768, VaultStorageManager.pickTierPx(385))
        assertEquals(768, VaultStorageManager.pickTierPx(768))
        assertEquals(1536, VaultStorageManager.pickTierPx(769))
        assertEquals(1536, VaultStorageManager.pickTierPx(2400))
        // Respects maxTierPx ceiling (e.g., Peek mode cap 768px)
        assertEquals(768, VaultStorageManager.pickTierPx(1200, maxTierPx = 768))
    }

    @Test
    fun viewerSnapshotState_freezes500EqualDateOrder_handlesDeletesAndUndoAtExactIndex() {
        val equalTs = 1_750_000_000_000L
        val rawItems = (1L..500L).map { id ->
            sampleItem(id = id, dateTaken = equalTs, dateImported = equalTs, name = "shot_$id.jpg")
        }
        val sorted = VaultSortComparators.sort(rawItems, VaultSortKey.NEWEST)
        assertEquals((500L downTo 1L).toList(), sorted.map { it.id })

        val orderedIds = sorted.map { it.id }
        val startId = orderedIds[250]
        // Include duplicate ID to verify deduplication preserves first occurrence order
        val snap = ViewerSnapshotState.create(orderedIds + listOf(startId, 999L, 999L), initialId = startId)
        assertEquals(501, snap.size)
        assertEquals(250, snap.anchorIndex)
        assertEquals(startId, snap.currentIdAt(250))

        // Forward 20 then back 20 matches exact frozen snapshot IDs
        val forwardSeq = (1..20).map { offset -> snap.currentIdAt(250 + offset) }
        val backSeq = (19 downTo 0).map { offset -> snap.currentIdAt(250 + offset) }
        assertEquals((1..20).map { orderedIds[250 + it] }, forwardSeq)
        assertEquals((19 downTo 0).map { orderedIds[250 + it] }, backSeq)

        // Delete middle item: neighbor stays deterministic and Undo restores at exact index
        val middleId = snap.currentIdAt(250)!!
        val delMiddle = snap.removeId(middleId)
        assertEquals(250, delMiddle.removedIndex)
        assertEquals(500, delMiddle.nextSnapshot.size)
        assertEquals(orderedIds[251], delMiddle.neighborId)
        val restoredMiddle = delMiddle.nextSnapshot.reinsertAt(middleId, delMiddle.removedIndex)
        assertEquals(501, restoredMiddle.size)
        assertEquals(middleId, restoredMiddle.currentIdAt(250))

        // Delete last item: steps back cleanly to previous neighbor
        val lastId = snap.currentIdAt(snap.size - 1)!!
        val delLast = snap.removeId(lastId)
        assertEquals(snap.size - 1, delLast.removedIndex)
        assertEquals(snap.currentIdAt(snap.size - 2), delLast.neighborId)
        val restoredLast = delLast.nextSnapshot.reinsertAt(lastId, delLast.removedIndex)
        assertEquals(lastId, restoredLast.currentIdAt(restoredLast.size - 1))
    }

    @Test
    fun tabNavigationController_handlesNestedRoutesOverlaysBackAndDebounce() {
        val snap = ViewerSnapshotState.create(listOf(1L, 2L, 3L), initialId = 1L)
        val nestedRoutes = listOf(
            AppRoute.AlbumDetail(42L),
            AppRoute.SmartAlbum(NavSmartAlbum.PHOTOS),
            AppRoute.Search,
            AppRoute.Trash,
            AppRoute.Cleanup,
            AppRoute.Viewer(snap, AppRoute.AlbumDetail(42L)),
            AppRoute.Compare(1L, 2L, AppRoute.Search)
        )

        // Tapping any of the 4 bottom tabs from any nested route or settings subpage clears overlays/selection and jumps to TabRoot
        nestedRoutes.forEach { route ->
            UmbraTab.entries.forEach { targetTab ->
                var cleared = false
                val start = TabNavigationUiState(
                    currentTab = UmbraTab.GALLERY,
                    route = route,
                    hasSettingsSubpage = true
                )
                val next = TabNavigationController.selectTab(start, targetTab, nowMs = 1_000L) {
                    cleared = true
                }
                assertTrue(cleared)
                assertEquals(targetTab, next.currentTab)
                assertEquals(AppRoute.TabRoot, next.route)
                assertFalse(next.hasSettingsSubpage)
                assertEquals(1, next.selectionResetNonce)
                assertEquals(1, next.vaultSubpageResetNonce)
            }
        }

        // Re-tapping active tab root bumps scrollToTopNonce
        val atRoot = TabNavigationUiState(currentTab = UmbraTab.ALBUMS, route = AppRoute.TabRoot)
        val retapped = TabNavigationController.selectTab(atRoot, UmbraTab.ALBUMS, nowMs = 2_000L)
        assertEquals(1, retapped.scrollToTopNonce)

        // Back precedence: overlay/selection -> nested route -> settings subpage -> Home -> ExitApp
        val viewerState = TabNavigationUiState(
            currentTab = UmbraTab.ALBUMS,
            route = AppRoute.Viewer(snap, AppRoute.AlbumDetail(7L))
        )
        assertEquals(
            BackAction.CloseOverlaysOrSelection,
            TabNavigationController.handleBack(viewerState, hasOverlayOrSelection = true)
        )
        val afterViewer = (TabNavigationController.handleBack(viewerState, hasOverlayOrSelection = false) as BackAction.Popped).nextState
        assertEquals(AppRoute.AlbumDetail(7L), afterViewer.route)
        val afterDetail = (TabNavigationController.handleBack(afterViewer, false) as BackAction.Popped).nextState
        assertEquals(AppRoute.TabRoot, afterDetail.route)
        val afterAlbumsRoot = (TabNavigationController.handleBack(afterDetail, false) as BackAction.Popped).nextState
        assertEquals(UmbraTab.HOME, afterAlbumsRoot.currentTab)
        assertEquals(BackAction.ExitApp, TabNavigationController.handleBack(afterAlbumsRoot, false))

        // Rapid duplicate push within debounce window is ignored
        val pushed1 = TabNavigationController.pushRoute(atRoot, AppRoute.Search, nowMs = 5_000L)
        assertEquals(AppRoute.Search, pushed1.route)
        val pushedViewer1 = TabNavigationController.pushRoute(pushed1, AppRoute.Viewer(snap, AppRoute.Search), nowMs = 5_050L)
        val pushedViewerDup = TabNavigationController.pushRoute(
            pushedViewer1,
            AppRoute.Viewer(ViewerSnapshotState.create(listOf(9L), 9L), AppRoute.Search),
            nowMs = 5_080L
        )
        assertEquals(pushedViewer1.route, pushedViewerDup.route)
    }

    @Test
    fun gridGestureStateMachine_coversTapScrollPeekDragAndEdgeGuards() {
        // Edge & fast-scroller guards reject down touches
        assertEquals(
            GridGesturePhase.IDLE,
            GridGestureStateMachine.onDown(10f, 100f, 1L, 1080f, leftGuardPx = 16f, rightGuardPx = 28f, selectionMode = false).phase
        )
        assertEquals(
            GridGesturePhase.IDLE,
            GridGestureStateMachine.onDown(1060f, 100f, 1L, 1080f, leftGuardPx = 16f, rightGuardPx = 28f, selectionMode = false).phase
        )

        // Tap (<280ms, no move >10dp) -> OPEN_ITEM
        val down = GridGestureStateMachine.onDown(200f, 200f, 1L, 1080f, 16f, 28f, selectionMode = false)
        assertEquals(GridGesturePhase.PENDING_HOLD, down.phase)
        val (_, tapCmd) = GridGestureStateMachine.onUp(down)
        assertEquals(GridGestureCommand.OPEN_ITEM, tapCmd)

        // Move >10dp before 280ms -> cancels hold cleanly for scroll
        val (scrolled, scrollCmd) = GridGestureStateMachine.onMove(down, 200f, 215f, pointerCount = 1, scrollSlopPx = 10f, peekToDragPx = 14f)
        assertEquals(GridGesturePhase.SCROLL_OR_CANCELLED, scrolled.phase)
        assertEquals(GridGestureCommand.NONE, scrollCmd)
        val (_, afterScrollHold) = GridGestureStateMachine.onHoldTimeout(scrolled)
        assertEquals(GridGestureCommand.NONE, afterScrollHold)

        // Hold 280ms + release -> SHOW_PEEK then DISMISS_PEEK (no selection)
        val (peeking, peekCmd) = GridGestureStateMachine.onHoldTimeout(down)
        assertEquals(GridGesturePhase.PEEKING, peeking.phase)
        assertEquals(GridGestureCommand.SHOW_PEEK, peekCmd)
        val (_, dismissCmd) = GridGestureStateMachine.onUp(peeking)
        assertEquals(GridGestureCommand.DISMISS_PEEK, dismissCmd)

        // Hold 280ms + move >14dp -> FADE_PEEK_AND_START_DRAG_SELECT -> subsequent moves UPDATE_DRAG_SELECT
        val (dragStart, fadeCmd) = GridGestureStateMachine.onMove(peeking, 220f, 205f, pointerCount = 1, scrollSlopPx = 10f, peekToDragPx = 14f)
        assertEquals(GridGesturePhase.DRAG_SELECTING, dragStart.phase)
        assertEquals(GridGestureCommand.FADE_PEEK_AND_START_DRAG_SELECT, fadeCmd)
        val (dragMove, updateCmd) = GridGestureStateMachine.onMove(dragStart, 350f, 300f, pointerCount = 1, scrollSlopPx = 10f, peekToDragPx = 14f)
        assertEquals(GridGesturePhase.DRAG_SELECTING, dragMove.phase)
        assertEquals(GridGestureCommand.UPDATE_DRAG_SELECT, updateCmd)

        // Already in selection mode: hold 280ms -> START_DRAG_SELECT directly (no peek)
        val selDown = GridGestureStateMachine.onDown(200f, 200f, 5L, 1080f, 16f, 28f, selectionMode = true)
        val (selDrag, selCmd) = GridGestureStateMachine.onHoldTimeout(selDown)
        assertEquals(GridGesturePhase.DRAG_SELECTING, selDrag.phase)
        assertEquals(GridGestureCommand.START_DRAG_SELECT, selCmd)
    }

    @Test
    fun searchFilterEngine_appliesAccentInsensitiveTokensOrWithinAndAcrossAndDeterministicSort() {
        val now = 1_750_000_000_000L
        val dayMs = 24L * 60L * 60L * 1000L
        val albumTrips = AlbumWithStats(
            id = 10L, name = "Trips", description = "", coverMediaId = null,
            backgroundType = "", backgroundRef = "", blur = 0f, dim = 0f, colorTag = 0,
            pinned = false, sortOrder = 0, locked = false, pinHash = "", pinSalt = "",
            createdAt = now, itemCount = 2, totalSize = 0L, latestDate = now
        )
        val cafePortrait = sampleItem(
            id = 1L, dateTaken = now - 2 * dayMs, dateImported = now, name = "Café_Sunset.jpg", size = 2_000_000L
        ).copy(albumId = 10L, tags = "sunset,travel", isFavorite = true, width = 1080, height = 1920)
        val gifClip = sampleItem(
            id = 2L, dateTaken = now - 2 * dayMs, dateImported = now, name = "loop_sunset.gif", size = 500_000L
        ).copy(extension = "gif", mime = "image/gif", albumId = 10L, tags = "sunset", width = 1080, height = 1080)
        val longVideo = sampleItem(
            id = 3L, dateTaken = now - 20 * dayMs, dateImported = now, name = "mountain_hike.mp4", size = 15_000_000L
        ).copy(type = MediaType.VIDEO, extension = "mp4", mime = "video/mp4", duration = 120_000L, width = 1920, height = 1080)

        val all = listOf(cafePortrait, gifClip, longVideo)
        val albums = listOf(albumTrips)

        // Diacritic/case-insensitive multi-token AND match across name + album + tag
        val qMatch = SearchFilterEngine.filter(
            all, albums, SearchFilterState(query = "cafe sunset trips"), nowMs = now
        )
        assertEquals(listOf(1L), qMatch.map { it.id })

        // OR within multi-select types (PHOTO or GIF), AND across favoritesOnly
        val typeOr = SearchFilterEngine.filter(
            all, albums,
            SearchFilterState(types = setOf(SearchTypeFilter.PHOTO, SearchTypeFilter.GIF)),
            nowMs = now
        )
        assertEquals(listOf(2L, 1L), typeOr.map { it.id }) // tie-breaker dateTaken -> id DESC

        val andFav = SearchFilterEngine.filter(
            all, albums,
            SearchFilterState(types = setOf(SearchTypeFilter.PHOTO, SearchTypeFilter.GIF), favoritesOnly = true),
            nowMs = now
        )
        assertEquals(listOf(1L), andFav.map { it.id })

        // Orientation + Size + Duration + Custom Date range
        assertEquals(
            listOf(3L),
            SearchFilterEngine.filter(
                all, albums,
                SearchFilterState(
                    orientations = setOf(SearchOrientationFilter.LANDSCAPE),
                    sizePreset = SearchSizePreset.OVER_10MB,
                    durationPreset = SearchDurationPreset.BETWEEN_30S_5M
                ),
                nowMs = now
            ).map { it.id }
        )
        assertEquals(
            listOf(2L, 1L),
            SearchFilterEngine.filter(
                all, albums,
                SearchFilterState(
                    datePreset = SearchDatePreset.CUSTOM,
                    customStartDateMs = now - 5 * dayMs,
                    customEndDateMs = now
                ),
                nowMs = now
            ).map { it.id }
        )
    }

    @Test
    fun trashPolicy_andFormatUtils_compute30DayCutoffAccurately() {
        val now = 1_750_000_000_000L
        val cutoff = TrashPolicy.cutoffTimestampMs(now)
        assertEquals(now - TrashPolicy.RETENTION_MS, cutoff)

        val twentyNineDaysAgo = now - (29L * 24L * 60L * 60L * 1000L)
        val thirtyOneDaysAgo = now - (31L * 24L * 60L * 60L * 1000L)

        assertFalse(TrashPolicy.isExpired(twentyNineDaysAgo, now))
        assertTrue(TrashPolicy.isExpired(thirtyOneDaysAgo, now))
        assertFalse(TrashPolicy.isExpired(null, now))

        assertEquals(30, FormatUtils.trashDaysRemaining(null, now))
        assertEquals(1, FormatUtils.trashDaysRemaining(twentyNineDaysAgo, now))
        assertEquals(0, FormatUtils.trashDaysRemaining(thirtyOneDaysAgo, now))
    }

    @Test
    fun cryptoManager_backupStream_roundTripsAndRejectsWrongPasswordTruncatedAndTampered() {
        // 320 KB payload exercises multi-chunk UMB2 framing (256 KB chunk size)
        val plain = ByteArray(320 * 1024)
        Random(42L).nextBytes(plain)

        val encOut = ByteArrayOutputStream()
        CryptoManager.encryptBackupStream(ByteArrayInputStream(plain), encOut, "umbra-secret-2026")
        val encryptedBytes = encOut.toByteArray()
        assertTrue(encryptedBytes.size > plain.size)

        // Happy path round-trip
        val decOut = ByteArrayOutputStream()
        CryptoManager.decryptBackupStream(ByteArrayInputStream(encryptedBytes), decOut, "umbra-secret-2026")
        assertArrayEquals(plain, decOut.toByteArray())

        // Wrong password must fail
        var wrongPassFailed = false
        try {
            CryptoManager.decryptBackupStream(ByteArrayInputStream(encryptedBytes), ByteArrayOutputStream(), "wrong-password")
        } catch (_: Exception) {
            wrongPassFailed = true
        }
        assertTrue("Wrong password must fail decryption", wrongPassFailed)

        // Truncated backup missing EOF SHA-256 trailer must fail
        val truncated = encryptedBytes.copyOf(encryptedBytes.size - 24)
        var truncatedFailed = false
        try {
            CryptoManager.decryptBackupStream(ByteArrayInputStream(truncated), ByteArrayOutputStream(), "umbra-secret-2026")
        } catch (_: Exception) {
            truncatedFailed = true
        }
        assertTrue("Truncated backup must fail EOF verification", truncatedFailed)

        // Tampered ciphertext byte must fail GCM tag verification
        val tampered = encryptedBytes.copyOf()
        val flipIdx = tampered.size / 2
        tampered[flipIdx] = (tampered[flipIdx].toInt() xor 0x5A).toByte()
        var tamperedFailed = false
        try {
            CryptoManager.decryptBackupStream(ByteArrayInputStream(tampered), ByteArrayOutputStream(), "umbra-secret-2026")
        } catch (_: Exception) {
            tamperedFailed = true
        }
        assertTrue("Tampered backup stream must fail authentication", tamperedFailed)
    }

    @Test
    fun shieldScrambler_roundTripsZeroSmallExactBoundaryLargeAndCrossBoundaryOffsets() {
        val seedBytes = ShieldScrambler.generateSeed()
        assertEquals(ShieldScrambler.SEED_BYTES, seedBytes.size)
        val seedLong = ShieldScrambler.seedFromBytes(seedBytes)
        val region = ShieldScrambler.DEFAULT_SHIELD_REGION

        // 0-byte payload
        val zero = ByteArray(0)
        ShieldScrambler.xorInPlace(seedLong, region, 0L, zero)
        assertEquals(0, zero.size)

        // Small < 64KB payload (19 bytes) + unaligned sub-slice scramble/unscramble
        val smallOrig = ByteArray(19) { (it * 13 + 7).toByte() }
        val smallBuf = smallOrig.copyOf()
        ShieldScrambler.xorInPlace(seedLong, region, 0L, smallBuf, 0, smallBuf.size)
        assertFalse(smallOrig.contentEquals(smallBuf))
        // Unscramble in two unaligned chunks (0..6, 7..18)
        ShieldScrambler.xorInPlace(seedLong, region, 0L, smallBuf, 0, 7)
        ShieldScrambler.xorInPlace(seedLong, region, 7L, smallBuf, 7, 12)
        assertArrayEquals(smallOrig, smallBuf)

        // Exact 64KB boundary
        val exactOrig = ByteArray(region)
        Random(101L).nextBytes(exactOrig)
        val exactBuf = exactOrig.copyOf()
        ShieldScrambler.xorInPlace(seedLong, region, 0L, exactBuf)
        assertFalse(exactOrig.contentEquals(exactBuf))
        ShieldScrambler.xorInPlace(seedLong, region, 0L, exactBuf)
        assertArrayEquals(exactOrig, exactBuf)

        // > 64KB (150,000 bytes): header <= 64KB scrambled, tail > 64KB completely untouched!
        val largeOrig = ByteArray(150_000)
        Random(2026L).nextBytes(largeOrig)
        // Put recognizable JPEG SOI+APP0 signature at byte 0
        largeOrig[0] = 0xFF.toByte()
        largeOrig[1] = 0xD8.toByte()
        largeOrig[2] = 0xFF.toByte()
        largeOrig[3] = 0xE0.toByte()
        val largeBuf = largeOrig.copyOf()
        ShieldScrambler.xorInPlace(seedLong, region, 0L, largeBuf)
        // Tail past 65,536 must be byte-for-byte identical
        assertArrayEquals(
            largeOrig.copyOfRange(region, largeOrig.size),
            largeBuf.copyOfRange(region, largeBuf.size)
        )
        // Cross-boundary random read starting at 65,529 for 20 bytes restores accurately
        val crossSlice = largeBuf.copyOfRange(65_529, 65_549)
        ShieldScrambler.xorInPlace(seedLong, region, 65_529L, crossSlice, 0, crossSlice.size)
        assertArrayEquals(largeOrig.copyOfRange(65_529, 65_549), crossSlice)

        // Determinism and opaque naming checks
        val againBuf = largeOrig.copyOf()
        ShieldScrambler.xorInPlace(seedLong, region, 0L, againBuf)
        assertArrayEquals(largeBuf, againBuf)

        val thumbHex1 = ShieldScrambler.opaqueThumbHexName("uuid-a", 768)
        val thumbHex2 = ShieldScrambler.opaqueThumbHexName("uuid-a", 768)
        assertEquals(32, thumbHex1.length)
        assertEquals(thumbHex1, thumbHex2)
        assertFalse(thumbHex1.contains("."))

        // Head+Tail SHA-256 verification
        val ht1 = ShieldScrambler.sha256HeadTail64K(largeOrig.size.toLong()) { off, dest, len ->
            val avail = minOf(len, largeOrig.size - off.toInt())
            System.arraycopy(largeOrig, off.toInt(), dest, 0, avail)
            avail
        }
        assertEquals(32, ht1.size)
    }

    @Test
    fun filenameValidator_preservesExtensionAndRejectsIllegalNames() {
        val sample = MediaItem(
            id = 1L,
            uuid = "u1",
            originalName = "sunset_photo.JPG",
            mime = "image/jpeg",
            type = MediaType.IMAGE,
            extension = "jpg",
            size = 1024L,
            width = 1080,
            height = 1920,
            dateTaken = 1_000L,
            dateImported = 1_000L,
            hash = "abc"
        )
        val (base, ext) = FilenameValidator.splitBaseAndExtension(sample)
        assertEquals("sunset_photo", base)
        assertEquals("JPG", ext)
        assertEquals("evening.JPG", FilenameValidator.buildValidatedName("  evening ", ext))
        assertNull(FilenameValidator.buildValidatedName("bad/name", ext))
        assertNull(FilenameValidator.buildValidatedName("..", ext))
    }

    @Test
    fun tagRules_normalizesAndDeduplicates() {
        val cleaned = TagRules.normalizeTagList(listOf("  Vacation ", "vacation", "a,b", "", "Nature"))
        assertEquals(listOf("vacation", "ab", "nature"), cleaned)
    }

    @Test
    fun editorColorMath_identityAndIntensityInterpolation() {
        val identity = EditorColorMath.buildColorMatrixArray(0f, 0f, 0f, EditFilter.NONE, 1f)
        assertEquals(20, identity.size)
        assertEquals(1f, identity[0], 0.001f)
        assertEquals(1f, identity[6], 0.001f)
        assertEquals(1f, identity[12], 0.001f)
        assertEquals(1f, identity[18], 0.001f)

        val zeroIntensity = EditorColorMath.buildColorMatrixArray(0f, 0f, 0f, EditFilter.NOIR, 0f)
        for (i in 0 until 20) {
            assertEquals(identity[i], zeroIntensity[i], 0.001f)
        }

        val fullNoir = EditorColorMath.buildColorMatrixArray(0f, 0f, 0f, EditFilter.NOIR, 1f)
        assertTrue(fullNoir[1] > 0.2f)
    }
}
