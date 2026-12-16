package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.view.View
import android.view.Window
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Rect

/**
 * Applies tapjacking/overlay protection to sensitive screens (Lock screen, PIN setup,
 * Media details, Location display):
 * - Sets `view.filterTouchesWhenObscured = true` on the Compose host view.
 * - On Android 12+ (API 31+), calls `window.setHideOverlayWindows(true)` while active.
 */
fun Modifier.protectFromTapjacking(): Modifier = composed {
    val view = LocalView.current
    DisposableEffect(view) {
        val prevFilter = view.filterTouchesWhenObscured
        view.filterTouchesWhenObscured = true
        val window = findHostWindow(view)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && window != null) {
            runCatching { window.setHideOverlayWindows(true) }
        }
        onDispose {
            view.filterTouchesWhenObscured = prevFilter
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && window != null) {
                runCatching { window.setHideOverlayWindows(false) }
            }
        }
    }
    this
}

/**
 * Marks PIN/recovery input views `importantForAutofill = IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS`
 * and disables suggestions/autofill at the Android View hierarchy level.
 */
@Composable
fun DisableAutofillOnHostView() {
    val view = LocalView.current
    DisposableEffect(view) {
        val prev = view.importantForAutofill
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            view.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        }
        onDispose {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                view.importantForAutofill = prev
            }
        }
    }
}

private object EmptyTextToolbar : TextToolbar {
    override val status: TextToolbarStatus = TextToolbarStatus.Hidden
    override fun showMenu(
        rect: Rect,
        onCopyRequested: (() -> Unit)?,
        onPasteRequested: (() -> Unit)?,
        onCutRequested: (() -> Unit)?,
        onSelectAllRequested: (() -> Unit)?
    ) = Unit

    override fun hide() = Unit
}

@Composable
fun DisableSensitiveFieldFeatures(content: @Composable () -> Unit) {
    DisableAutofillOnHostView()
    CompositionLocalProvider(LocalTextToolbar provides EmptyTextToolbar) {
        content()
    }
}

fun sensitivePinKeyboardOptions(keyboardType: KeyboardType = KeyboardType.NumberPassword): KeyboardOptions =
    KeyboardOptions(
        keyboardType = keyboardType,
        autoCorrectEnabled = false
    )

private fun findHostWindow(view: View): Window? {
    var parent = view.parent
    while (parent != null) {
        if (parent is DialogWindowProvider) return parent.window
        parent = parent.parent
    }
    return findActivity(view.context)?.window
}

private tailrec fun findActivity(context: Context): Activity? = when (context) {
    is Activity -> context
    is ContextWrapper -> findActivity(context.baseContext)
    else -> null
}
