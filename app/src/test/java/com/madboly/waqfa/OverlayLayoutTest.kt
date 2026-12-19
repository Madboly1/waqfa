package com.madboly.waqfa

import android.content.Context
import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowSettings
import org.robolectric.shadows.ShadowWindowManagerImpl
import org.robolectric.annotation.Config

/**
 * Lays out the real floating window and checks the thing he complained about: after the dhikr the
 * "خلّصت الذكر" button must be inside the window and reachable, at the smallest window size, with a
 * long dhikr, and with a big system font.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class OverlayLayoutTest {

    private val longDhikr = "لا إله إلا الله وحده لا شريك له، له الملك وله الحمد وهو على كل شيء قدير"

    private fun buildWindow(dhikr: String, wDp: Int, hDp: Int, fontScale: Float): View {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        ShadowSettings.setCanDrawOverlays(true)
        if (fontScale != 1f) {
            val c = android.content.res.Configuration(ctx.resources.configuration)
            c.fontScale = fontScale
            ctx.resources.updateConfiguration(c, ctx.resources.displayMetrics)
        }
        val store = Store(ctx)
        store.afterMode = "dhikr"
        store.dhikrText = dhikr
        store.dhikrTarget = 33
        store.dhikrCount = 32
        store.overlayW = wDp
        store.overlayH = hDp
        val svc = Robolectric.buildService(WaqfaService::class.java).create().get()
        svc.onStartCommand(Intent(ctx, WaqfaService::class.java).putExtra("test", true), 0, 1)
        val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as android.view.WindowManager
        val views = Shadow.extract<ShadowWindowManagerImpl>(wm).views
        assertTrue("the window was not added", views.isNotEmpty())
        val root = views.last()
        val dm = ctx.resources.displayMetrics
        val w = (wDp * dm.density).toInt()
        val h = (hDp * dm.density).toInt()
        root.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
        )
        root.layout(0, 0, w, h)
        return root
    }

    private fun findText(v: View, text: String): TextView? {
        if (v is TextView && v.text?.toString() == text) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) findText(v.getChildAt(i), text)?.let { return it }
        return null
    }

    private fun assertButtonReachable(dhikr: String, wDp: Int, hDp: Int, fontScale: Float) {
        val root = buildWindow(dhikr, wDp, hDp, fontScale)
        val of = findText(root, "من 33")
        assertNotNull("the counter is missing", of)
        val circle = of!!.parent.parent as View
        circle.performClick()
        val done = findText(root, "خلّصت الذكر")
        assertNotNull("the done button is missing", done)
        done!!
        assertTrue("the done button has no height", done.height > 0)
        assertTrue("the done button is not on screen", done.isShown)
        val loc = IntArray(2)
        done.getLocationInWindow(loc)
        val top = loc[1]
        val bottom = top + done.height
        assertEquals("the done button is not enabled after the target was reached", true, done.isEnabled)
        assertTrue("the done button starts above the window: $top", top >= 0)
        assertTrue("the done button runs past the window bottom ($bottom > ${root.height})", bottom <= root.height)
        assertTrue("the done button has no width", done.width > 0)
    }

    @Test fun shortDhikrDefaultSize() = assertButtonReachable("سبحان الله وبحمده", 328, 480, 1f)

    @Test fun longDhikrDefaultSize() = assertButtonReachable(longDhikr, 328, 480, 1f)

    @Test fun longDhikrSmallestWindow() = assertButtonReachable(longDhikr, 260, 360, 1f)

    @Test fun longDhikrSmallestWindowBigFont() = assertButtonReachable(longDhikr, 260, 360, 1.6f)

    @Test fun longDhikrSmallestWindowHugeFont() = assertButtonReachable(longDhikr, 260, 360, 2f)
}
