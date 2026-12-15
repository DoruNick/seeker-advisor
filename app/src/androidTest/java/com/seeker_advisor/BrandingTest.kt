package com.seeker_advisor

import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.AdaptiveIconDrawable
import android.os.Build
import android.util.TypedValue
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test

class BrandingTest {
    @Test fun launcherAndSplashInBothThemes() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        for ((mode, background) in listOf(
            Configuration.UI_MODE_NIGHT_NO to "#F1F3FA",
            Configuration.UI_MODE_NIGHT_YES to "#0D111B"
        )) {
            val context = app.createConfigurationContext(Configuration().apply { uiMode = mode })
            assertEquals(Color.parseColor(background), context.getColor(R.color.launch_surface))
            for (resource in listOf(R.mipmap.ic_launcher, R.mipmap.ic_launcher_round)) {
                val icon = context.getDrawable(resource) as AdaptiveIconDrawable
                val bitmap = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888)
                icon.setBounds(0, 0, 192, 192)
                icon.draw(Canvas(bitmap))
                assertEquals(255, Color.alpha(bitmap.getPixel(96, 96)))
                assertNotEquals(Color.parseColor("#031014"), bitmap.getPixel(96, 96))
                bitmap.recycle()
            }
            val theme = context.resources.newTheme()
            theme.applyStyle(R.style.Theme_SeekerAdvisor_Launch, true)
            val attr = if (Build.VERSION.SDK_INT >= 31) android.R.attr.windowSplashScreenAnimatedIcon
                else android.R.attr.windowBackground
            val value = TypedValue()
            assertTrue(theme.resolveAttribute(attr, value, true))
            assertEquals(if (Build.VERSION.SDK_INT >= 31) R.drawable.splash_safe else R.drawable.launch_screen,
                value.resourceId)
            assertNotNull(context.getDrawable(value.resourceId))
        }
    }
}
