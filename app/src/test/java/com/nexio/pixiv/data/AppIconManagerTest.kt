package com.nexio.pixiv.data

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.edit
import com.nexio.pixiv.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class AppIconManagerTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val pm get() = app.packageManager

    private fun component(style: AppIconStyle) = ComponentName(app.packageName, "com.nexio.pixiv." + style.alias)

    @Test
    @Suppress("DEPRECATION")
    fun freshInstallUsesSpringOnlyForLauncher() {
        AuthManager.init(app)
        AppSettings.init(app)
        assertEquals(AppIconStyle.SPRING, AppIconManager.current())
        assertEquals(R.mipmap.ic_launcher, app.applicationInfo.icon)
        for (style in AppIconStyle.entries) {
            val info = pm.getActivityInfo(component(style), PackageManager.MATCH_DISABLED_COMPONENTS)
            assertEquals(style == AppIconStyle.SPRING, info.enabled)
            if (info.enabled) assertEquals(R.mipmap.ic_launcher_alt_spring, info.icon)
        }
    }

    @Test
    fun upgradeFromTealBeforeStartupSwitchesOnceAndRespectsLaterChoices() {
        val prefs = app.getSharedPreferences(PrefsKeys.FILE_SETTINGS, Context.MODE_PRIVATE)
        prefs.edit { putInt(PrefsKeys.APP_ICON, 1) }
        val previousDefault = ComponentName(app.packageName, "com.nexio.pixiv.LauncherDefault")
        pm.setComponentEnabledSetting(previousDefault, PackageManager.COMPONENT_ENABLED_STATE_DISABLED, 0)
        pm.setComponentEnabledSetting(component(AppIconStyle.OLD), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, 0)

        AppIconManager.ensure(app)
        AuthManager.init(app)
        AppSettings.init(app)
        assertEquals(AppIconStyle.SPRING, AppIconManager.current())
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_ENABLED, pm.getComponentEnabledSetting(previousDefault))
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DISABLED, pm.getComponentEnabledSetting(component(AppIconStyle.OLD)))

        for (style in AppIconStyle.entries) {
            assertTrue(AppIconManager.apply(app, style))
            AppIconManager.ensure(app)
            AppSettings.init(app)
            assertEquals(style, AppIconManager.current())
            for (entry in AppIconStyle.entries) {
                val state = pm.getComponentEnabledSetting(component(entry))
                assertEquals(entry == style, state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
            }
        }
    }

    @Test
    fun startupWithoutUpdateBroadcastMigratesSavedPink() {
        val prefs = app.getSharedPreferences(PrefsKeys.FILE_SETTINGS, Context.MODE_PRIVATE)
        prefs.edit { putInt(PrefsKeys.APP_ICON, 0) }
        AuthManager.init(app)
        AppSettings.init(app)
        AppIconManager.ensure(app)
        assertEquals(AppIconStyle.SPRING, AppIconManager.current())
        assertEquals(AppIconStyle.SPRING.id, prefs.getInt(PrefsKeys.APP_ICON, -1))
    }
}
