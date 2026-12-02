package com.madboly.waqfa

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.Spannable
import android.text.SpannableString
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.view.View
import android.widget.ScrollView
import android.widget.TextView

/** Verse-by-verse mode. Text: Tanzil Quran text (Uthmani), unmodified, shown in the Amiri Quran font. */
object Verses {
    class V(val sura: Int, val aya: Int, val text: String)

    @Volatile private var all: List<V>? = null
    @Volatile private var starts: IntArray? = null
    @Volatile private var face: Typeface? = null

    /** warms the caches off the main thread so the first open does not wait */
    fun preload(ctx: Context) { val c = ctx.applicationContext; Thread { try { load(c); pageStarts(c) } catch (_: Throwable) {} }.start() }

    fun load(ctx: Context): List<V> {
        all?.let { return it }
        return loadLocked(ctx)
    }

    @Synchronized private fun loadLocked(ctx: Context): List<V> {
        all?.let { return it }
        val out = ArrayList<V>(6240)
        var failed = false
        try {
            ctx.applicationContext.assets.open("quran-uthmani.txt").bufferedReader(Charsets.UTF_8).useLines { seq ->
                for (l in seq) {
                    if (l.isBlank() || l.startsWith("#")) continue
                    val p = l.split('|', limit = 3); if (p.size < 3) continue
                    out.add(V(p[0].toInt(), p[1].toInt(), p[2]))
                }
            }
        } catch (_: Throwable) { failed = true }
        // only a complete read is cached; after an error the next call tries again
        if (!failed && out.isNotEmpty()) all = out
        return out
    }

    private fun pageStarts(ctx: Context): IntArray {
        starts?.let { return it }
        val a = try { ctx.applicationContext.assets.open("page_starts.txt").bufferedReader().readText().split("\n").mapNotNull { it.trim().toIntOrNull() }.toIntArray() } catch (_: Throwable) { return IntArray(0) }
        if (a.isNotEmpty()) starts = a
        return a
    }

    fun startOf(ctx: Context, page: Int): Int { val s = pageStarts(ctx); return if (s.isEmpty()) 0 else s[(page - 1).coerceIn(0, s.size - 1)] }
    fun pageOf(ctx: Context, idx: Int): Int { val s = pageStarts(ctx); var r = 1; for (i in s.indices) if (s[i] <= idx) r = i + 1; return r }

    fun cur(st: Store): Int { val n = load(st.appCtx).size.coerceAtLeast(1); val v = if (st.vidx < 0) startOf(st.appCtx, st.page) else st.vidx; return v.coerceIn(0, n - 1) }

    fun advance(st: Store) {
        val n = load(st.appCtx).size.coerceAtLeast(1)
        val next = cur(st) + st.vcount.coerceAtLeast(1)
        val idx = if (next >= n) 0 else next
        st.vidx = idx; st.page = pageOf(st.appCtx, idx)
    }

    fun label(st: Store): String { val a = load(st.appCtx); val v = a.getOrNull(cur(st)) ?: return ""; return "سورة " + Wird.surah(v.sura) + " · آية " + ar(v.aya) }

    private fun ar(n: Int): String { val d = "٠١٢٣٤٥٦٧٨٩"; return n.toString().map { d[it - '0'] }.joinToString("") }

    private fun typeface(ctx: Context): Typeface = face ?: (try { Typeface.createFromAsset(ctx.applicationContext.assets, "AmiriQuran.ttf") } catch (_: Throwable) { Typeface.DEFAULT }).also { face = it }

    /** returns the scrolling verse view and the subtitle text */
    fun view(ctx: Context, st: Store): Pair<View, String> = viewAt(ctx, cur(st), st.vcount.coerceAtLeast(1))

    /** ayat of one Mushaf page, as a scrolling verse view */
    fun pageView(ctx: Context, page: Int, size: Float = 25f): Pair<View, String> {
        val s0 = startOf(ctx, page); val e0 = if (page >= 604) load(ctx).size else startOf(ctx, page + 1)
        return viewAt(ctx, s0, (e0 - s0).coerceAtLeast(1), size)
    }

    fun viewAt(ctx: Context, start: Int, n: Int, size: Float = 25f): Pair<View, String> {
        val a = load(ctx)
        val sb = SpannableStringBuilder()
        var first = ""; var lastSura = -1
        var i = start; var shown = 0
        while (i < a.size && shown < n) {
            val v = a[i]
            if (v.sura != lastSura) {
                if (sb.isNotEmpty()) sb.append("\n\n")
                val h = "سورة " + Wird.surah(v.sura) + "\n"; val s0 = sb.length; sb.append(h)
                sb.setSpan(ForegroundColorSpan(Color.parseColor("#0F5C4A")), s0, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                sb.setSpan(StyleSpan(Typeface.BOLD), s0, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                if (first.isEmpty()) first = Wird.surah(v.sura)
                lastSura = v.sura
            }
            sb.append(v.text).append(' ')
            val m0 = sb.length; sb.append("\uFD3F" + ar(v.aya) + "\uFD3E ")
            sb.setSpan(ForegroundColorSpan(Color.parseColor("#0F5C4A")), m0, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            sb.setSpan(RelativeSizeSpan(0.8f), m0, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            i++; shown++
        }
        val d = ctx.resources.displayMetrics.density
        val tv = TextView(ctx)
        tv.text = sb; tv.typeface = typeface(ctx); tv.textSize = size; tv.setTextColor(Color.parseColor("#1d1d1d"))
        tv.setLineSpacing(0f, 1.7f); tv.layoutDirection = View.LAYOUT_DIRECTION_RTL; tv.textDirection = View.TEXT_DIRECTION_RTL
        tv.setPadding((20 * d).toInt(), (16 * d).toInt(), (20 * d).toInt(), (20 * d).toInt())
        val sc = ScrollView(ctx); sc.addView(tv)
        val sub = ar(shown) + " آيات · سورة " + first
        return Pair(sc, sub)
    }

    fun suraOf(ctx: Context, idx: Int): Int = load(ctx).getOrNull(idx)?.sura ?: 1
    fun ayaOf(ctx: Context, idx: Int): Int = load(ctx).getOrNull(idx)?.aya ?: 1
    fun count(ctx: Context): Int = load(ctx).size
    fun arNum(n: Int): String = ar(n)

    /** one continuous scrolling text that can grow page after page */
    class Flow(val sc: ScrollView, val tv: TextView, val sb: SpannableStringBuilder, var next: Int, val anchors: MutableList<IntArray>) {
        var liveAt: Int = -1
        var liveSpan: BackgroundColorSpan? = null
        /**
         * The text object the TextView is actually displaying. TextView keeps its own copy of what you hand it,
         * so spans added to [sb] after setText never reach the screen - every span must go on this object instead.
         */
        var sp: Spannable? = null

        fun bind() {
            // SPANNABLE makes the view keep a mutable copy it will actually redraw when spans change
            tv.setText(sb, TextView.BufferType.SPANNABLE)
            sp = tv.text as? Spannable ?: SpannableString(sb)
        }

        /** the spannable the view is drawing; falls back to the builder before the first bind */
        fun drawn(): Spannable = sp ?: sb
    }

    private val LIVE = Color.parseColor("#F3E7B8")   // gold band: where he is right now
    private val SAVED = Color.parseColor("#DCE9E1")  // soft green: a mark he saved

    /** moves the live "you are here" band onto one ayah, in place (no rebuild, no scroll change) */
    fun setLive(f: Flow, idx: Int) {
        if (f.liveAt == idx && f.liveSpan != null) return
        val d = f.drawn()
        f.liveSpan?.let { d.removeSpan(it) }
        f.liveSpan = null
        f.liveAt = idx
        val r = ayaRange(f, idx) ?: run { f.tv.invalidate(); return }
        val sp = BackgroundColorSpan(LIVE)
        d.setSpan(sp, r[0], r[1], Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        f.liveSpan = sp
        f.tv.invalidate()
    }

    fun flowNew(ctx: Context, fromPage: Int, pages: Int, size: Float, spacing: Float, color: Int, marks: Set<Int>): Flow {
        val tv = TextView(ctx)
        val f = Flow(ScrollView(ctx), tv, SpannableStringBuilder(), startOf(ctx, fromPage.coerceIn(1, 604)), ArrayList())
        style(ctx, tv, size, spacing, color)
        f.sc.addView(tv)
        appendPages(ctx, f, pages, marks)
        f.bind()
        return f
    }

    fun appendPages(ctx: Context, f: Flow, pages: Int, marks: Set<Int>) {
        val a = load(ctx); val n = a.size
        var i = f.next
        if (i >= n) return
        val targetPage = pageOf(ctx, i) + pages - 1
        var lastSura = -1
        var lastPage = -1
        if (i > 0) { lastPage = pageOf(ctx, i - 1); lastSura = a.getOrNull(i - 1)?.sura ?: -1 }
        while (i < n && pageOf(ctx, i) <= targetPage) {
            val v = a[i]
            val pg = pageOf(ctx, i)
            if (pg != lastPage) {
                if (f.sb.isNotEmpty()) f.sb.append("\n")
                val t = "صفحة " + ar(pg)
                val s0 = f.sb.length; f.sb.append(t).append("\n")
                f.sb.setSpan(ForegroundColorSpan(Color.parseColor("#9A9A9A")), s0, f.sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                f.sb.setSpan(RelativeSizeSpan(0.6f), s0, f.sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                lastPage = pg; lastSura = -1
            }
            if (v.sura != lastSura) {
                if (f.sb.isNotEmpty()) f.sb.append("\n")
                val t = "سورة " + Wird.surah(v.sura) + "\n"
                val s0 = f.sb.length; f.sb.append(t)
                f.sb.setSpan(ForegroundColorSpan(Color.parseColor("#0F5C4A")), s0, f.sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                f.sb.setSpan(StyleSpan(Typeface.BOLD), s0, f.sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                lastSura = v.sura
            }
            val a0 = f.sb.length
            f.sb.append(v.text).append(' ')
            val m0 = f.sb.length; f.sb.append("\uFD3F" + ar(v.aya) + "\uFD3E ")
            f.sb.setSpan(ForegroundColorSpan(Color.parseColor("#0F5C4A")), m0, f.sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            f.sb.setSpan(RelativeSizeSpan(0.8f), m0, f.sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            if (marks.contains(i)) f.sb.setSpan(BackgroundColorSpan(SAVED), a0, f.sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            f.anchors.add(intArrayOf(a0, i, f.sb.length))
            i++
        }
        f.next = i
    }

    private fun style(ctx: Context, tv: TextView, size: Float, spacing: Float, color: Int) {
        tv.typeface = typeface(ctx); tv.textSize = size; tv.setTextColor(color)
        tv.setLineSpacing(0f, spacing); tv.layoutDirection = View.LAYOUT_DIRECTION_RTL; tv.textDirection = View.TEXT_DIRECTION_RTL
        val d = ctx.resources.displayMetrics.density
        tv.setPadding((16 * d).toInt(), (12 * d).toInt(), (16 * d).toInt(), (28 * d).toInt())
    }

    /**
     * The ayah exactly under a point inside the flow text, or -1.
     * x/y are local to the text view itself (not to the scroll view), so padding and scroll never shift the answer.
     * A point on a page heading, a surah heading, or empty space returns -1 instead of snapping to a neighbour.
     */
    fun ayaAtPoint(f: Flow, x: Float, y: Float): Int {
        val lay = f.tv.layout ?: return -1
        // the text layout starts after the view's padding, so strip it before checking that the point is on text at all
        val px = x - f.tv.totalPaddingLeft
        val py = y - f.tv.totalPaddingTop
        if (px < 0f || px > lay.width.toFloat() || py < 0f || py >= lay.height.toFloat()) return -1
        val off = f.tv.getOffsetForPosition(x, y) // padding aware and clamped by the platform
        if (off < 0) return -1
        // only the ayah whose own characters contain the point counts; headings and gaps answer -1, never a neighbour
        for (a in f.anchors) if (a[0] <= off && off < a[2]) return a[1]
        return -1
    }

    /** the ayah at the top of the visible area of the flow, or -1 (used to remember the reading place while scrolling) */
    fun ayaAtScrollTop(f: Flow, scrollY: Int): Int {
        val lay = f.tv.layout ?: return -1
        val y = (scrollY - f.tv.totalPaddingTop).coerceIn(0, (lay.height - 1).coerceAtLeast(0))
        return ayaAt(f, lay.getLineStart(lay.getLineForVertical(y)))
    }

    /** the character range of one ayah inside the flow, or null */
    fun ayaRange(f: Flow, idx: Int): IntArray? {
        for (k in f.anchors.indices) {
            if (f.anchors[k][1] == idx) return intArrayOf(f.anchors[k][0], f.anchors[k][2])
        }
        return null
    }

    /** paints or unpaints one ayah in the flow without rebuilding the text (keeps the scroll where it is) */
    fun markSpan(f: Flow, idx: Int, on: Boolean) {
        val r = ayaRange(f, idx) ?: return
        val d = f.drawn()
        for (sp in d.getSpans(r[0], r[1], BackgroundColorSpan::class.java)) d.removeSpan(sp)
        if (on) d.setSpan(BackgroundColorSpan(SAVED), r[0], r[1], Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        f.tv.invalidate()
    }

    /** re-attaches the text after it grew, and puts the live band back on the ayah it was on */
    fun rebind(f: Flow, liveIdx: Int) {
        f.bind()
        f.liveSpan = null
        f.liveAt = -1
        if (liveIdx >= 0) setLive(f, liveIdx)
    }

    /** ayah index at a character offset of the flow, or -1 */
    fun ayaAt(f: Flow, off: Int): Int {
        var r = -1
        for (x in f.anchors) { if (x[0] <= off) r = x[1] else break }
        return r
    }
}
