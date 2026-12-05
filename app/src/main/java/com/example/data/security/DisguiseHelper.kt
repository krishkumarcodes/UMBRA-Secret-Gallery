package com.example.data.security

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.example.data.prefs.DisguiseMode

object DisguiseHelper {
    private const val ALIAS_UMBRA = "com.example.UmbraAlias"
    private const val ALIAS_CALC = "com.example.CalculatorAlias"
    private const val ALIAS_NOTES = "com.example.NotesAlias"

    fun applyDisguise(context: Context, mode: DisguiseMode) {
        val pm = context.packageManager
        val pkg = context.packageName

        val enableTarget = when (mode) {
            DisguiseMode.NONE -> ALIAS_UMBRA
            DisguiseMode.CALCULATOR -> ALIAS_CALC
            DisguiseMode.NOTES -> ALIAS_NOTES
        }

        val all = listOf(ALIAS_UMBRA, ALIAS_CALC, ALIAS_NOTES)
        // Enable target first so launcher never has zero enabled aliases
        pm.setComponentEnabledSetting(
            ComponentName(pkg, enableTarget),
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            PackageManager.DONT_KILL_APP
        )
        all.filter { it != enableTarget }.forEach { alias ->
            pm.setComponentEnabledSetting(
                ComponentName(pkg, alias),
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP
            )
        }
    }
}
