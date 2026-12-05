package com.example.ui.components

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf

/**
 * Centralized UMBRA haptic feedback helper.
 * Honors [enabled] (VaultSettings.hapticsEnabled) across every surface, dial tick, switch,
 * peek preview, edge bump, and confirmation.
 */
@Stable
class UmbraHaptics(
    private val view: View?,
    val enabled: Boolean
) {
    fun tick() {
        if (!enabled || view == null) return
        view.performHapticFeedback(
            HapticFeedbackConstants.CLOCK_TICK,
            HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING
        )
    }

    fun confirm() {
        if (!enabled || view == null) return
        val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.CONTEXT_CLICK
        }
        view.performHapticFeedback(constant, HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING)
    }

    fun error() {
        if (!enabled || view == null) return
        val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.REJECT
        } else {
            HapticFeedbackConstants.LONG_PRESS
        }
        view.performHapticFeedback(constant, HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING)
    }

    fun bump() {
        if (!enabled || view == null) return
        view.performHapticFeedback(
            HapticFeedbackConstants.CONTEXT_CLICK,
            HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING
        )
    }
}

val LocalUmbraHaptics = compositionLocalOf { UmbraHaptics(view = null, enabled = true) }
