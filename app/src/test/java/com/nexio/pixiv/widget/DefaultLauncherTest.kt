package com.nexio.pixiv.widget

import android.app.Application
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageInfo
import android.content.pm.ResolveInfo
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class DefaultLauncherTest {
    private val app get() = RuntimeEnvironment.getApplication()

    private fun setHome(pkg: String) {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val handler = ResolveInfo().apply {
            isDefault = true
            activityInfo = ActivityInfo().apply {
                packageName = pkg
                name = "$pkg.Home"
            }
        }
        shadowOf(app.packageManager).setResolveInfosForIntent(home, listOf(handler))
    }

    @Test
    fun thirdPartyHomeUsesStandardWidgetsEvenWithMiuiInstalled() {
        shadowOf(app.packageManager).installPackage(PackageInfo().apply { packageName = "com.miui.home" })
        setHome("org.example.launcher")
        assertFalse(XiaomiWidgetPinning.isMiuiLauncher(app))
    }

    @Test
    fun miuiHomeUsesMiuiWidgets() {
        setHome("com.miui.home")
        assertTrue(XiaomiWidgetPinning.isMiuiLauncher(app))
    }
}
