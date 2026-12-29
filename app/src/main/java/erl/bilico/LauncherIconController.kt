package erl.bilico

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

internal object LauncherIconController {
    fun sync(context: Context, dark: Boolean) {
        val packageManager = context.packageManager
        val activityPackage = MainActivity::class.java.packageName
        val dayAlias = ComponentName(
            context.packageName,
            "$activityPackage.LauncherIconDay",
        )
        val nightAlias = ComponentName(
            context.packageName,
            "$activityPackage.LauncherIconNight",
        )
        val dayEnabled = isEnabled(packageManager, dayAlias, manifestDefault = true)
        val nightEnabled = isEnabled(packageManager, nightAlias, manifestDefault = false)

        if (dayEnabled == !dark && nightEnabled == dark) return

        val componentToEnable = if (dark) nightAlias else dayAlias
        val componentToDisable = if (dark) dayAlias else nightAlias
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.setComponentEnabledSettings(
                listOf(
                    PackageManager.ComponentEnabledSetting(
                        componentToEnable,
                        PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                        PackageManager.DONT_KILL_APP,
                    ),
                    PackageManager.ComponentEnabledSetting(
                        componentToDisable,
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                        PackageManager.DONT_KILL_APP,
                    ),
                ),
            )
        } else {
            packageManager.setComponentEnabledSetting(
                componentToEnable,
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP,
            )
            packageManager.setComponentEnabledSetting(
                componentToDisable,
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP,
            )
        }
    }

    private fun isEnabled(
        packageManager: PackageManager,
        component: ComponentName,
        manifestDefault: Boolean,
    ): Boolean = when (packageManager.getComponentEnabledSetting(component)) {
        PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
        PackageManager.COMPONENT_ENABLED_STATE_DISABLED -> false
        PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> manifestDefault
        else -> false
    }
}
