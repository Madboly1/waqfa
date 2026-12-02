package com.madboly.waqfa

import android.content.Context
import android.graphics.Color
import android.text.style.BackgroundColorSpan
import android.view.View
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Runs the app's real Quran text code on the JVM.
 * Note: the JVM harness has no real font metrics, so text geometry (which pixel belongs to which ayah) cannot be
 * checked here - that needs a device. What is checked here is the text itself, the ayah offsets and the band logic.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MushafMappingTest {

    private fun ctx(): Context = ApplicationProvider.getApplicationContext()
    private fun flow(page: Int = 47) = Verses.flowNew(ctx(), page, 6, 19f, 1.7f, Color.BLACK, emptySet())

    private fun laidOut(f: Verses.Flow): Verses.Flow {
        f.tv.measure(View.MeasureSpec.makeMeasureSpec(660, View.MeasureSpec.EXACTLY),
                     View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        f.tv.layout(0, 0, f.tv.measuredWidth, f.tv.measuredHeight)
        return f
    }

    @Test
    fun textIsActuallyProduced() {
        val f = flow()
        assertTrue("the page text must not be empty", f.sb.length > 5000)
        assertTrue("ayat must be anchored", f.anchors.size > 5)
        assertTrue("the first ayah must start after the page heading", f.anchors[0][0] > 0)
    }

    @Test
    fun offsetsMapToTheRightAyah() {
        val f = flow()
        for (a in f.anchors) {
            val idx = a[1]
            assertEquals("start of ayah $idx", idx, Verses.ayaAt(f, a[0]))
            assertEquals("middle of ayah $idx", idx, Verses.ayaAt(f, (a[0] + a[2]) / 2))
            assertEquals("last character of ayah $idx", idx, Verses.ayaAt(f, a[2] - 1))
        }
        // a point inside the page heading belongs to no ayah
        assertEquals(-1, Verses.ayaAt(f, 0))
    }

    @Test
    fun ayahRangesAreExactAndDoNotOverlap() {
        val f = flow()
        for (k in f.anchors.indices) {
            val a = f.anchors[k]
            val r = Verses.ayaRange(f, a[1])
            assertNotNull("range for ayah ${a[1]}", r)
            assertEquals(a[0], r!![0])
            assertEquals(a[2], r[1])
            if (k + 1 < f.anchors.size) assertTrue("range must not overlap the next ayah", r[1] <= f.anchors[k + 1][0])
        }
        assertEquals("unknown ayah has no range", null, Verses.ayaRange(f, -5))
    }

    @Test
    fun pageAndSurahLookupsAreRight() {
        val c = ctx()
        // Ayat al-Kursi is 2:255, on page 42; page 42 starts at 2:253
        val i255 = Verses.load(c).indexOfFirst { it.sura == 2 && it.aya == 255 }
        assertTrue(i255 > 0)
        assertEquals(42, Verses.pageOf(c, i255))
        assertEquals(2, Verses.suraOf(c, i255))
        assertEquals(255, Verses.ayaOf(c, i255))
        assertEquals(2, Verses.suraOf(c, Verses.startOf(c, 42)))
        assertEquals(253, Verses.ayaOf(c, Verses.startOf(c, 42)))
        // every page starts on a page boundary and the last page ends on 6236
        for (p in 1..604) assertEquals(p, Verses.pageOf(c, Verses.startOf(c, p)))
        assertEquals(6236, Verses.count(c))
    }

    @Test
    fun liveBandMovesAndOnlyOneExists() {
        val f = laidOut(flow())
        val a = f.anchors[2][1]
        val b = f.anchors[5][1]
        Verses.setLive(f, a)
        assertNotNull(f.liveSpan)
        assertEquals(a, f.liveAt)
        assertEquals(Verses.ayaRange(f, a)!![0], f.sb.getSpanStart(f.liveSpan))
        assertEquals(Verses.ayaRange(f, a)!![1], f.sb.getSpanEnd(f.liveSpan))
        Verses.setLive(f, b)
        assertEquals(b, f.liveAt)
        val all = f.sb.getSpans(0, f.sb.length, BackgroundColorSpan::class.java)
        assertEquals("only one live band may exist", 1, all.size)
        assertEquals(Verses.ayaRange(f, b)!![0], f.sb.getSpanStart(all[0]))
        // asking for the same ayah twice must not stack spans
        Verses.setLive(f, b)
        assertEquals(1, f.sb.getSpans(0, f.sb.length, BackgroundColorSpan::class.java).size)
    }

    @Test
    fun savedMarkLooksDifferentFromTheLiveBand() {
        val f = laidOut(flow())
        val idx = f.anchors[3][1]
        Verses.setLive(f, idx)
        val liveColour = f.liveSpan!!.backgroundColor
        Verses.markSpan(f, f.anchors[7][1], true)
        val spans = f.sb.getSpans(0, f.sb.length, BackgroundColorSpan::class.java)
        assertEquals(2, spans.size)
        val saved = spans.first { it !== f.liveSpan }
        assertTrue("a saved mark must look different from the live band", saved.backgroundColor != liveColour)
        // removing it leaves only the live band
        Verses.markSpan(f, f.anchors[7][1], false)
        assertEquals(1, f.sb.getSpans(0, f.sb.length, BackgroundColorSpan::class.java).size)
    }

    @Test
    fun pointsOutsideTheTextMarkNothing() {
        val f = laidOut(flow())
        val lay = f.tv.layout
        assertEquals(-1, Verses.ayaAtPoint(f, f.tv.totalPaddingLeft + 4f, f.tv.totalPaddingTop + 1f))
        assertEquals(-1, Verses.ayaAtPoint(f, f.tv.totalPaddingLeft + 4f, f.tv.totalPaddingTop + lay.height + 50f))
        assertEquals(-1, Verses.ayaAtPoint(f, f.tv.totalPaddingLeft - 10f, f.tv.totalPaddingTop + 100f))
        assertEquals(-1, Verses.ayaAtPoint(f, -5f, -5f))
    }
}
