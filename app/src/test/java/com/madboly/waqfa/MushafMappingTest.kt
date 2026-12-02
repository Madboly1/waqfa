package com.madboly.waqfa

import android.content.Context
import android.graphics.Color
import android.text.Spannable
import android.text.Spanned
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
import org.robolectric.annotation.GraphicsMode

/**
 * Runs the app's real Quran code on the JVM with real text layout (native graphics).
 * The rule these tests lock in: TextView keeps its own copy of the text it is given, so a span added to the
 * builder after setText never reaches the screen. Everything is asserted against f.tv.text, not f.sb.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MushafMappingTest {

    private fun ctx(): Context = ApplicationProvider.getApplicationContext()

    private fun flow(page: Int = 47): Verses.Flow {
        val f = Verses.flowNew(ctx(), page, 6, 19f, 1.7f, Color.BLACK, emptySet())
        f.sc.measure(View.MeasureSpec.makeMeasureSpec(660, View.MeasureSpec.EXACTLY),
                     View.MeasureSpec.makeMeasureSpec(1200, View.MeasureSpec.EXACTLY))
        f.sc.layout(0, 0, 660, 1200)
        return f
    }

    private fun drawnSpans(f: Verses.Flow): Array<BackgroundColorSpan> =
        (f.tv.text as Spanned).getSpans(0, f.tv.text.length, BackgroundColorSpan::class.java)

    @Test
    fun theTextViewReallyHoldsItsOwnCopyOfTheText() {
        val f = flow()
        assertTrue("text must be laid out", f.tv.layout != null && f.tv.layout.height > 1000)
        assertTrue("text must not be empty", f.sb.length > 5000)
        assertTrue("the view must draw a spannable", f.tv.text is Spannable)
        assertTrue("the view holds its own object, not the builder we build with", (f.tv.text as Any) !== (f.sb as Any))
    }

    @Test
    fun theLiveBandIsDrawnByTheView() {
        val f = flow()
        val idx = f.anchors[4][1]
        Verses.setLive(f, idx)
        val spans = drawnSpans(f)
        assertEquals("exactly one band must be in the text the view draws", 1, spans.size)
        assertEquals(Verses.ayaRange(f, idx)!![0], (f.tv.text as Spanned).getSpanStart(spans[0]))
        assertEquals(Verses.ayaRange(f, idx)!![1], (f.tv.text as Spanned).getSpanEnd(spans[0]))
    }

    @Test
    fun theBandMovesAndLeavesOneBandBehind() {
        val f = flow()
        Verses.setLive(f, f.anchors[2][1])
        Verses.setLive(f, f.anchors[6][1])
        val spans = drawnSpans(f)
        assertEquals(1, spans.size)
        assertEquals(Verses.ayaRange(f, f.anchors[6][1])!![0], (f.tv.text as Spanned).getSpanStart(spans[0]))
        Verses.setLive(f, f.anchors[6][1])
        assertEquals(1, drawnSpans(f).size)
    }

    @Test
    fun scrollingMovesTheBandInTheTextTheViewDraws() {
        val f = flow()
        val startIdx = Verses.startOf(ctx(), 47)
        Verses.setLive(f, startIdx)
        assertEquals("the band must be visible before any scrolling", 1, drawnSpans(f).size)
        var seen = -1
        f.sc.setOnScrollChangeListener { v, _, _, _, _ ->
            val t = Verses.ayaAtScrollTop(f, v.scrollY)
            if (t >= 0) { Verses.setLive(f, t); seen = t }
        }
        f.sc.scrollTo(0, 2000)
        assertTrue("scrolling must move the band forward, got $seen", seen > startIdx)
        val spans = drawnSpans(f)
        assertEquals("after scrolling exactly one band must be drawn", 1, spans.size)
        assertEquals(Verses.ayaRange(f, seen)!![0], (f.tv.text as Spanned).getSpanStart(spans[0]))
        val lay = f.tv.layout
        val topLine = lay.getLineForVertical((f.sc.scrollY - f.tv.totalPaddingTop).coerceAtLeast(0))
        val topIdx = Verses.ayaAt(f, lay.getLineStart(topLine))
        assertTrue("band $seen must sit on the top visible ayah $topIdx", Math.abs(seen - topIdx) <= 1)
    }

    @Test
    fun theBandSurvivesTheTextGrowing() {
        val f = flow()
        val idx = f.anchors[3][1]
        Verses.setLive(f, idx)
        val before = f.next
        Verses.appendPages(ctx(), f, 6, emptySet())
        assertTrue("text must have grown", f.next > before)
        Verses.rebind(f, idx)
        val spans = drawnSpans(f)
        assertEquals("the band must be back after the text grew", 1, spans.size)
        assertEquals(Verses.ayaRange(f, idx)!![0], (f.tv.text as Spanned).getSpanStart(spans[0]))
    }

    @Test
    fun theSavedMarkIsDrawnAndLooksDifferent() {
        val f = flow()
        Verses.setLive(f, f.anchors[3][1])
        val liveColour = drawnSpans(f)[0].backgroundColor
        Verses.markSpan(f, f.anchors[7][1], true)
        val spans = drawnSpans(f)
        assertEquals(2, spans.size)
        val saved = spans.first { it.backgroundColor != liveColour }
        assertNotNull(saved)
        assertEquals(Verses.ayaRange(f, f.anchors[7][1])!![0], (f.tv.text as Spanned).getSpanStart(saved))
        Verses.markSpan(f, f.anchors[7][1], false)
        assertEquals(1, drawnSpans(f).size)
    }

    @Test
    fun offsetsMapToTheRightAyah() {
        val f = flow()
        for (a in f.anchors) {
            assertEquals("start of ayah ${a[1]}", a[1], Verses.ayaAt(f, a[0]))
            assertEquals("middle of ayah ${a[1]}", a[1], Verses.ayaAt(f, (a[0] + a[2]) / 2))
            assertEquals("last char of ayah ${a[1]}", a[1], Verses.ayaAt(f, a[2] - 1))
        }
        assertEquals("the page heading belongs to no ayah", -1, Verses.ayaAt(f, 0))
    }

    @Test
    fun pageAndSurahLookupsAreRight() {
        val c = ctx()
        val i255 = Verses.load(c).indexOfFirst { it.sura == 2 && it.aya == 255 }
        assertEquals(42, Verses.pageOf(c, i255))
        assertEquals(2, Verses.suraOf(c, i255))
        assertEquals(255, Verses.ayaOf(c, i255))
        assertEquals(253, Verses.ayaOf(c, Verses.startOf(c, 42)))
        for (p in 1..604) assertEquals(p, Verses.pageOf(c, Verses.startOf(c, p)))
        assertEquals(6236, Verses.count(c))
    }

    @Test
    fun pointsOutsideTheTextMarkNothing() {
        val f = flow()
        val lay = f.tv.layout
        assertEquals(-1, Verses.ayaAtPoint(f, f.tv.totalPaddingLeft + 4f, f.tv.totalPaddingTop + 1f))
        assertEquals(-1, Verses.ayaAtPoint(f, f.tv.totalPaddingLeft + 4f, f.tv.totalPaddingTop + lay.height + 50f))
        assertEquals(-1, Verses.ayaAtPoint(f, f.tv.totalPaddingLeft - 10f, f.tv.totalPaddingTop + 100f))
        assertEquals(-1, Verses.ayaAtPoint(f, -5f, -5f))
    }
}
