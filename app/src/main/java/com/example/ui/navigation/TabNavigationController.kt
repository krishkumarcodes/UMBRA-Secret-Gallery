package com.example.ui.navigation

import android.os.Bundle
import androidx.compose.runtime.saveable.Saver
import com.example.data.vault.ViewerSnapshotState
import com.example.ui.components.UmbraTab

enum class NavSmartAlbum {
    ALL, FAVORITES, VIDEOS, PHOTOS, RECENT, GIFS, LARGE, TRASH
}

sealed interface AppRoute {
    data object TabRoot : AppRoute
    data class AlbumDetail(val albumId: Long) : AppRoute
    data class SmartAlbum(val type: NavSmartAlbum) : AppRoute
    data object Search : AppRoute
    data object Trash : AppRoute
    data object Cleanup : AppRoute
    data class Viewer(
        val snapshot: ViewerSnapshotState,
        val returnRoute: AppRoute = TabRoot
    ) : AppRoute
    data class Compare(
        val itemAId: Long,
        val itemBId: Long,
        val returnRoute: AppRoute = TabRoot
    ) : AppRoute
}

data class TabNavigationUiState(
    val currentTab: UmbraTab = UmbraTab.HOME,
    val route: AppRoute = AppRoute.TabRoot,
    val hasSettingsSubpage: Boolean = false,
    val scrollToTopNonce: Int = 0,
    val selectionResetNonce: Int = 0,
    val vaultSubpageResetNonce: Int = 0,
    val lastTransitionAtMs: Long = 0L
) {
    val isAtTabRoot: Boolean
        get() = route == AppRoute.TabRoot && !hasSettingsSubpage

    val showsBottomNav: Boolean
        get() = route !is AppRoute.Viewer && route !is AppRoute.Compare

    fun isBottomNavVisible(
        scrolledVisible: Boolean,
        hasBlockingOverlay: Boolean,
        selectionModeActive: Boolean
    ): Boolean = showsBottomNav && scrolledVisible && !hasBlockingOverlay && !selectionModeActive
}

sealed interface BackAction {
    data object CloseOverlaysOrSelection : BackAction
    data class Popped(val nextState: TabNavigationUiState) : BackAction
    data object ExitApp : BackAction
}

object TabNavigationController {
    const val TRANSITION_DEBOUNCE_MS = 160L

    fun selectTab(
        state: TabNavigationUiState,
        targetTab: UmbraTab,
        nowMs: Long = System.currentTimeMillis(),
        onClearOverlays: () -> Unit = {}
    ): TabNavigationUiState {
        // Always close overlays/snackbars & exit selection mode immediately before switching
        onClearOverlays()

        if (targetTab == state.currentTab) {
            return if (state.route != AppRoute.TabRoot || state.hasSettingsSubpage) {
                state.copy(
                    route = AppRoute.TabRoot,
                    hasSettingsSubpage = false,
                    selectionResetNonce = state.selectionResetNonce + 1,
                    vaultSubpageResetNonce = state.vaultSubpageResetNonce + 1,
                    lastTransitionAtMs = nowMs
                )
            } else {
                state.copy(
                    scrollToTopNonce = state.scrollToTopNonce + 1,
                    selectionResetNonce = state.selectionResetNonce + 1
                )
            }
        }

        // Switching tabs pops every nested screen, clears settings subpage, and clears selection
        return state.copy(
            currentTab = targetTab,
            route = AppRoute.TabRoot,
            hasSettingsSubpage = false,
            selectionResetNonce = state.selectionResetNonce + 1,
            vaultSubpageResetNonce = state.vaultSubpageResetNonce + 1,
            lastTransitionAtMs = nowMs
        )
    }

    fun pushRoute(
        state: TabNavigationUiState,
        route: AppRoute,
        nowMs: Long = System.currentTimeMillis(),
        force: Boolean = false
    ): TabNavigationUiState {
        if (!force && (nowMs - state.lastTransitionAtMs) < TRANSITION_DEBOUNCE_MS && state.route == route) {
            return state
        }
        // Prevent double-opening Viewer or Compare on rapid taps
        if (!force && route is AppRoute.Viewer && state.route is AppRoute.Viewer) {
            return state
        }
        if (!force && route is AppRoute.Compare && state.route is AppRoute.Compare) {
            return state
        }
        return state.copy(
            route = route,
            lastTransitionAtMs = nowMs
        )
    }

    fun handleBack(
        state: TabNavigationUiState,
        hasOverlayOrSelection: Boolean
    ): BackAction {
        if (hasOverlayOrSelection) {
            return BackAction.CloseOverlaysOrSelection
        }
        return when (val r = state.route) {
            is AppRoute.Viewer -> BackAction.Popped(
                state.copy(route = r.returnRoute)
            )
            is AppRoute.Compare -> BackAction.Popped(
                state.copy(route = r.returnRoute)
            )
            is AppRoute.AlbumDetail,
            is AppRoute.SmartAlbum,
            AppRoute.Search,
            AppRoute.Trash,
            AppRoute.Cleanup -> BackAction.Popped(
                state.copy(route = AppRoute.TabRoot)
            )
            AppRoute.TabRoot -> when {
                state.hasSettingsSubpage -> BackAction.Popped(
                    state.copy(
                        hasSettingsSubpage = false,
                        vaultSubpageResetNonce = state.vaultSubpageResetNonce + 1
                    )
                )
                state.currentTab != UmbraTab.HOME -> BackAction.Popped(
                    state.copy(
                        currentTab = UmbraTab.HOME,
                        route = AppRoute.TabRoot,
                        hasSettingsSubpage = false,
                        selectionResetNonce = state.selectionResetNonce + 1
                    )
                )
                else -> BackAction.ExitApp
            }
        }
    }
}

private fun saveBaseRouteToBundle(route: AppRoute, prefix: String, bundle: Bundle) {
    when (route) {
        AppRoute.TabRoot -> bundle.putString("${prefix}_kind", "tab_root")
        is AppRoute.AlbumDetail -> {
            bundle.putString("${prefix}_kind", "album_detail")
            bundle.putLong("${prefix}_albumId", route.albumId)
        }
        is AppRoute.SmartAlbum -> {
            bundle.putString("${prefix}_kind", "smart_album")
            bundle.putString("${prefix}_smartType", route.type.name)
        }
        AppRoute.Search -> bundle.putString("${prefix}_kind", "search")
        AppRoute.Trash -> bundle.putString("${prefix}_kind", "trash")
        AppRoute.Cleanup -> bundle.putString("${prefix}_kind", "cleanup")
        is AppRoute.Viewer -> {
            bundle.putString("${prefix}_kind", "viewer")
            bundle.putLongArray("${prefix}_ids", route.snapshot.orderedIds.toLongArray())
            bundle.putInt("${prefix}_anchor", route.snapshot.anchorIndex)
            bundle.putBoolean("${prefix}_trash", route.snapshot.isTrash)
            saveBaseRouteToBundle(route.returnRoute, "${prefix}_ret", bundle)
        }
        is AppRoute.Compare -> {
            bundle.putString("${prefix}_kind", "compare")
            bundle.putLong("${prefix}_itemA", route.itemAId)
            bundle.putLong("${prefix}_itemB", route.itemBId)
            saveBaseRouteToBundle(route.returnRoute, "${prefix}_ret", bundle)
        }
    }
}

private fun restoreRouteFromBundle(bundle: Bundle, prefix: String): AppRoute {
    return when (bundle.getString("${prefix}_kind")) {
        "album_detail" -> AppRoute.AlbumDetail(bundle.getLong("${prefix}_albumId", -1L))
        "smart_album" -> {
            val type = runCatching {
                NavSmartAlbum.valueOf(bundle.getString("${prefix}_smartType") ?: NavSmartAlbum.ALL.name)
            }.getOrDefault(NavSmartAlbum.ALL)
            AppRoute.SmartAlbum(type)
        }
        "search" -> AppRoute.Search
        "trash" -> AppRoute.Trash
        "cleanup" -> AppRoute.Cleanup
        "viewer" -> {
            val ids = bundle.getLongArray("${prefix}_ids")?.toList() ?: emptyList()
            val anchor = bundle.getInt("${prefix}_anchor", 0)
            val isTrash = bundle.getBoolean("${prefix}_trash", false)
            val ret = restoreRouteFromBundle(bundle, "${prefix}_ret")
            val snap = ViewerSnapshotState(
                orderedIds = ids,
                anchorIndex = anchor.coerceIn(0, (ids.size - 1).coerceAtLeast(0)),
                isTrash = isTrash
            )
            if (snap.isEmpty) ret else AppRoute.Viewer(snap, ret)
        }
        "compare" -> {
            val a = bundle.getLong("${prefix}_itemA", -1L)
            val b = bundle.getLong("${prefix}_itemB", -1L)
            val ret = restoreRouteFromBundle(bundle, "${prefix}_ret")
            if (a <= 0L || b <= 0L) ret else AppRoute.Compare(a, b, ret)
        }
        else -> AppRoute.TabRoot
    }
}

val TabNavigationUiStateSaver: Saver<TabNavigationUiState, Bundle> = Saver(
    save = { state ->
        Bundle().apply {
            putString("currentTab", state.currentTab.name)
            putBoolean("hasSettingsSubpage", state.hasSettingsSubpage)
            saveBaseRouteToBundle(state.route, "route", this)
        }
    },
    restore = { bundle ->
        val tab = runCatching {
            UmbraTab.valueOf(bundle.getString("currentTab") ?: UmbraTab.HOME.name)
        }.getOrDefault(UmbraTab.HOME)
        TabNavigationUiState(
            currentTab = tab,
            route = restoreRouteFromBundle(bundle, "route"),
            hasSettingsSubpage = bundle.getBoolean("hasSettingsSubpage", false)
        )
    }
)

