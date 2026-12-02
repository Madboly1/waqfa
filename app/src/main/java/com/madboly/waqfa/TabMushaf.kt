package com.madboly.waqfa

import android.app.AlertDialog
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.Locale

internal fun MainActivity.mushafBg(): Int = when (store.mushafTheme) { 1 -> Color.parseColor("#F7EFDE"); 2 -> Color.parseColor("#121A19"); else -> Color.parseColor("#FBF7EC") }
internal fun MainActivity.mushafFg(): Int = when (store.mushafTheme) { 1 -> Color.parseColor("#3A2E22"); 2 -> Color.parseColor("#E9E3D3"); else -> Color.parseColor("#1D1D1D") }

internal fun MainActivity.keepScreen(on: Boolean) {
    if (on) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
}

/** the shared reading place moves to where he stopped when he leaves the Mushaf */
internal fun MainActivity.leaveMushaf() {
    if (screen != "mushaf") return
    val st = store
    st.page = st.mushafView.coerceIn(1, 604)
    val read = mushafRead
    mushafRead = false
    if (read) wirdPrompt()
}

internal fun MainActivity.wirdPrompt() {
    try {
        AlertDialog.Builder(this)
            .setTitle("تحسبها وردي؟")
            .setMessage("قرأت في المصحف الآن. تحب تحتسب القراءة في ورد اليوم؟")
            .setPositiveButton("احسبها وردي") { _, _ -> Wird.applyDone(store, null, store.page); toast("تم احتساب الورد") }
            .setNegativeButton("لا، خلّيها للورد", null)
            .show()
    } catch (_: Throwable) {}
}

internal fun MainActivity.showMushaf() {
    screen = "mushaf"
    val st = store
    keepScreen(st.mushafKeepOn)
    val act = this
    val page = st.mushafView.coerceIn(1, 604)
    val root = LinearLayout(this); root.orientation = LinearLayout.VERTICAL
    root.setBackgroundColor(mushafBg())

    val suraName = Wird.surahName(page)
    val sub = label("صفحة " + page + (if (suraName.isEmpty()) "" else "  ·  " + suraName), 13f, true)
    sub.setTextColor(if (st.mushafTheme == 2) Color.parseColor("#CFC9B8") else green); sub.gravity = Gravity.CENTER
    sub.maxLines = 1; sub.ellipsize = android.text.TextUtils.TruncateAt.END
    root.addView(sub, lp(2))

    val bar = LinearLayout(this); bar.orientation = LinearLayout.HORIZONTAL
    bar.setPadding(dp(8), dp(2), dp(8), dp(4)); bar.visibility = View.GONE
    fun barBtn(t: String, f: () -> Unit) {
        val b = btn(t, false) { f() }; b.textSize = 12f
        bar.addView(b, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(3), 0, dp(3), 0) })
    }
    barBtn("علاماتي") { showMarks() }
    barBtn(if (Marks.hasPage(st, page)) "إزالة العلامة" else "وقفت هنا") {
        val on = Marks.togglePage(st, page)
        toast(if (on) "تم حفظ العلامة: صفحة $page" else "تم حذف العلامة")
        showMushaf()
    }
    barBtn("مكان وردي") { st.mushafView = st.page; st.vidx = -1; toast("مكان الورد: صفحة " + st.page); showMushaf() }
    root.addView(bar, lp(2))

    fun go(p: Int) { st.mushafView = p.coerceIn(1, 604); mushafRead = true; showMushaf() }

    var flow: Verses.Flow? = null
    var scRef: ScrollView? = null
    var gdRef: GestureDetector? = null

    val area = object : FrameLayout(this) {
        private var x0 = 0f
        private var y0 = 0f
        private var t0 = 0L
        override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
            // text mode feeds the detector from the ScrollView listener only, so one tap is one tap
            if (!st.mushafText) gdRef?.onTouchEvent(ev)
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> { x0 = ev.x; y0 = ev.y; t0 = ev.eventTime }
                MotionEvent.ACTION_UP -> {
                    val dx = ev.x - x0
                    val dy = ev.y - y0
                    if (ev.eventTime - t0 < 900 && Math.abs(dx) > dp(48) && Math.abs(dx) > Math.abs(dy) * 1.2f) {
                        val target = if (dx > 0) page + 1 else page - 1
                        post { go(target) }
                    }
                }
            }
            return super.dispatchTouchEvent(ev)
        }
    }
    area.background = GradientDrawable().apply { setColor(mushafBg()); cornerRadius = dp(18).toFloat() }

    fun markAt(f: Verses.Flow, idx: Int) {
        val pg = Verses.pageOf(act, idx)
        val added = Marks.toggleAya(st, idx, pg)
        // mark it in place: the text is not rebuilt, so the reading position stays exactly where he is
        Verses.markSpan(f, idx, added)
        st.mushafView = pg; st.page = pg; st.vidx = idx
        val where = "سورة " + Wird.surah(Verses.suraOf(act, idx)) + " · آية " + Verses.ayaOf(act, idx)
        if (added) {
            toast("وقفت هنا: " + where)
            try { f.tv.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS) } catch (_: Throwable) {}
        } else toast("تم حذف العلامة")
    }

    // moves the live gold band (and his saved place) onto one ayah, without rebuilding anything
    fun liveTo(f: Verses.Flow, idx: Int, tick: Boolean) {
        Verses.setLive(f, idx)
        val pg = Verses.pageOf(act, idx)
        st.mushafView = pg; st.page = pg; st.vidx = idx
        sub.text = "صفحة " + pg + "  ·  سورة " + Wird.surah(Verses.suraOf(act, idx)) + " · آية " + Verses.ayaOf(act, idx)
        if (tick) try { f.tv.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK) } catch (_: Throwable) {}
    }

    // which ayah is under the finger: measured against the text view's own screen position, so scroll offset and
    // padding cannot shift it. Falls back to the old scroll arithmetic only if the screen point gives nothing.
    fun ayaUnder(e: MotionEvent): Int {
        val f = flow ?: return -1
        val loc = IntArray(2)
        f.tv.getLocationOnScreen(loc)
        var i = Verses.ayaAtPoint(f, e.rawX - loc[0], e.rawY - loc[1])
        if (i < 0) i = Verses.ayaAtPoint(f, e.x, e.y + (scRef?.scrollY ?: 0))
        return i
    }

    val gd = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent): Boolean = true

        // one tap moves the gold band to the ayah he tapped; a tap that lands on no ayah does nothing
        override fun onSingleTapUp(e: MotionEvent): Boolean {
            if (!st.mushafText) return true
            val f = flow ?: return true
            val idx = ayaUnder(e)
            if (idx >= 0) liveTo(f, idx, true)
            return true
        }
        override fun onSingleTapConfirmed(e: MotionEvent): Boolean = true

        // the natural gesture to stop at an ayah: press and hold it
        override fun onLongPress(e: MotionEvent) {
            if (!st.mushafText) { bar.visibility = if (bar.visibility == View.VISIBLE) View.GONE else View.VISIBLE; return }
            val f = flow ?: return
            val idx = ayaUnder(e)
            if (idx < 0) { toast("اضغط مطوّلاً على نص آية"); return }
            markAt(f, idx)
        }

        override fun onDoubleTap(e: MotionEvent): Boolean {
            if (st.mushafText) {
                val f = flow
                if (f != null) {
                    val idx = ayaUnder(e)
                    if (idx >= 0) { markAt(f, idx); return true }
                }
                bar.visibility = if (bar.visibility == View.VISIBLE) View.GONE else View.VISIBLE
                return true
            }
            bar.visibility = if (bar.visibility == View.VISIBLE) View.GONE else View.VISIBLE
            return true
        }
    })
    gdRef = gd

    if (st.mushafText) {
        val f = Verses.flowNew(this, page, 6, st.mushafFont.toFloat(), st.mushafSpacing / 10f, mushafFg(), Marks.ayaSet(st))
        flow = f; scRef = f.sc
        f.sc.setBackgroundColor(mushafBg())
        f.sc.isVerticalScrollBarEnabled = false
        f.sc.setOnTouchListener { _, ev -> gd.onTouchEvent(ev); false }
        f.sc.setOnScrollChangeListener { v, _, _, _, _ ->
            val ff = flow ?: return@setOnScrollChangeListener
            // his place is where he is on screen, saved as he scrolls (this is what Home and the reminder read)
            val top = Verses.ayaAtScrollTop(ff, v.scrollY)
            if (top >= 0 && top != ff.liveAt) liveTo(ff, top, false)
            if (!v.canScrollVertically(1) && ff.next < Verses.count(this)) {
                Verses.appendPages(this, ff, 6, Marks.ayaSet(st))
                Verses.rebind(ff, ff.liveAt)
            }
        }
        // open exactly where he stopped, not at the top of the page
        val at = if (st.vidx >= 0 && Verses.pageOf(this, st.vidx) == page) st.vidx else Verses.startOf(this, page)
        Verses.setLive(f, at)
        sub.text = "صفحة " + page + "  ·  سورة " + Wird.surah(Verses.suraOf(this, at)) + " · آية " + Verses.ayaOf(this, at)
        if (at >= 0) f.sc.post {
            val r = Verses.ayaRange(f, at)
            val lay = f.tv.layout
            if (r != null && lay != null) {
                val line = lay.getLineForOffset(r[0])
                f.sc.scrollTo(0, (lay.getLineTop(line) - dp(6)).coerceAtLeast(0))
            }
        }
        val modeChip = label("نص", 10f, true)
        modeChip.setTextColor(Color.WHITE); modeChip.setPadding(dp(8), dp(3), dp(8), dp(3))
        modeChip.background = GradientDrawable().apply { setColor(green); cornerRadius = dp(9).toFloat() }
        val mlp = FrameLayout.LayoutParams(-2, -2); mlp.gravity = Gravity.TOP or Gravity.END; mlp.setMargins(0, dp(8), dp(8), 0)
        area.addView(modeChip, mlp)
        area.addView(f.sc, FrameLayout.LayoutParams(-1, -1))
    } else {
        val img = ImageView(this); img.scaleType = ImageView.ScaleType.FIT_CENTER; img.setPadding(dp(4), dp(4), dp(4), dp(4))
        try { assets.open(String.format(Locale.US, "pages/p%03d.webp", page)).use { BitmapFactory.decodeStream(it) }?.let { img.setImageBitmap(it) } } catch (_: Throwable) {}
        if (st.mushafTheme == 2) img.colorFilter = android.graphics.PorterDuffColorFilter(Color.argb(150, 0, 0, 0), android.graphics.PorterDuff.Mode.MULTIPLY)
        else if (st.mushafTheme == 1) img.colorFilter = android.graphics.PorterDuffColorFilter(Color.argb(38, 176, 122, 42), android.graphics.PorterDuff.Mode.MULTIPLY)
        area.addView(img, FrameLayout.LayoutParams(-1, -1))
        val modeChip = label("صورة", 10f, true)
        modeChip.setTextColor(Color.WHITE); modeChip.setPadding(dp(8), dp(3), dp(8), dp(3))
        modeChip.background = GradientDrawable().apply { setColor(Color.parseColor("#8A8A8A")); cornerRadius = dp(9).toFloat() }
        val mlp = FrameLayout.LayoutParams(-2, -2); mlp.gravity = Gravity.TOP or Gravity.END; mlp.setMargins(0, dp(8), dp(8), 0)
        area.addView(modeChip, mlp)
        val curIdx = if (st.vidx >= 0 && Verses.pageOf(this, st.vidx) == page) st.vidx else Verses.startOf(this, page)
        val nowBar = LinearLayout(this); nowBar.orientation = LinearLayout.HORIZONTAL; nowBar.gravity = Gravity.CENTER_VERTICAL
        nowBar.setPadding(dp(10), dp(6), dp(10), dp(6))
        nowBar.background = GradientDrawable().apply { setColor(if (st.mushafTheme == 2) Color.parseColor("#1B2422") else Color.WHITE); cornerRadius = dp(12).toFloat() }
        val dot = View(this); dot.background = GradientDrawable().apply { setColor(Color.parseColor("#B07A2A")); shape = GradientDrawable.OVAL }
        nowBar.addView(dot, LinearLayout.LayoutParams(dp(9), dp(9)).apply { setMargins(0, 0, dp(8), 0) })
        val nowT = label("أنت الآن: سورة " + Wird.surah(Verses.suraOf(this, curIdx)) + " · آية " + Verses.ayaOf(this, curIdx), 12f, true)
        nowT.setTextColor(if (st.mushafTheme == 2) Color.parseColor("#E9E3D3") else green)
        nowBar.addView(nowT)
        val nlp = FrameLayout.LayoutParams(-2, -2); nlp.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL; nlp.setMargins(dp(10), 0, dp(10), dp(10))
        area.addView(nowBar, nlp)
        if (Marks.hasPage(st, page)) {
            val tag = label("وقفت هنا", 11f, true); tag.setTextColor(Color.WHITE); tag.setPadding(dp(10), dp(5), dp(10), dp(5))
            tag.background = GradientDrawable().apply { setColor(green); cornerRadius = dp(10).toFloat() }
            val tlp = FrameLayout.LayoutParams(-2, -2); tlp.gravity = Gravity.TOP or Gravity.START; tlp.setMargins(dp(10), dp(10), 0, 0)
            area.addView(tag, tlp)
        }
    }
    root.addView(area, LinearLayout.LayoutParams(-1, 0, 1f).apply { setMargins(dp(12), dp(2), dp(12), dp(4)) })

    val hint = label(if (st.mushafText) "لمسة تنقل التظليل · ضغطة طويلة تحفظ «وقفت هنا» · اسحب لتغيير الصفحة" else "اسحب يمينًا أو يسارًا لتغيير الصفحة · دبل تاب يظهر الشريط", 11f)
    hint.maxLines = 1; hint.ellipsize = android.text.TextUtils.TruncateAt.END
    hint.setTextColor(Color.parseColor("#8A8A8A")); hint.gravity = Gravity.CENTER
    root.addView(hint, LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, 0, 0, dp(4)) })

    fun row(vararg v: View): LinearLayout {
        val r = LinearLayout(this); r.orientation = LinearLayout.HORIZONTAL
        r.setPadding(dp(10), 0, dp(10), 0)
        for (x in v) r.addView(x, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(3), 0, dp(3), 0) })
        return r
    }

    val jump = btn("الانتقال", false) {
        val lay = LinearLayout(this); lay.orientation = LinearLayout.VERTICAL; lay.setPadding(dp(20), dp(10), dp(20), dp(4)); lay.layoutDirection = View.LAYOUT_DIRECTION_RTL
        var dlg: AlertDialog? = null
        val pf = numField("رقم الصفحة (١ إلى ٦٠٤)", ""); lay.addView(pf)
        lay.addView(btn("اذهب للصفحة", false) { val v = num(pf.text.toString()); if (v != null && v in 1..604) { dlg?.dismiss(); go(v) } else toast("اكتب رقم من ١ إلى ٦٠٤") }, lp(8))
        val sf = numField("رقم السورة (١ إلى ١١٤)", ""); lay.addView(sf, lp(8))
        lay.addView(btn("اذهب للسورة", false) { val v = num(sf.text.toString()); val pg = if (v != null) Wird.surahPages(v) else null; if (pg != null) { dlg?.dismiss(); go(pg.first) } else toast("اكتب رقم سورة صحيح") }, lp(8))
        val lm = Marks.latest(st)
        if (lm != null) lay.addView(btn("الذهاب إلى علامتي (صفحة ${lm.page})", true) { dlg?.dismiss(); go(lm.page) }, lp(8))
        dlg = AlertDialog.Builder(this).setTitle("الانتقال").setView(lay).setNegativeButton("إغلاق", null).show()
    }
    val markBtn = btn("علاماتي", false) { showMarks() }
    val mode = btn(if (st.mushafText) "اعرض صورة" else "اعرض نص", false) { st.mushafText = !st.mushafText; showMushaf() }

    if (st.mushafCount) {
        val done = btn(if (st.mushCounted == page) "تم احتساب الصفحة ✓" else "أتممت الصفحة", true) {
            if (st.mushCounted == page) toast("هذه الصفحة محسوبة")
            else {
                st.ayatRead = st.ayatRead + Wird.ayatOnPage(this, page); st.pagesRead = st.pagesRead + 1
                if (page == 604) st.khatmas = st.khatmas + 1
                st.mushCounted = page; toast("تم احتساب الصفحة")
                go(if (page < 604) page + 1 else 1)
            }
        }
        root.addView(row(jump, markBtn, mode, done), lp(2))
    } else root.addView(row(jump, markBtn, mode), lp(2))

    shell("mushaf", root, null)
}

internal fun MainActivity.showMarks() {
    screen = "marks"
    val st = store
    val (sv, col) = page()
    val hdr = LinearLayout(this); hdr.orientation = LinearLayout.HORIZONTAL; hdr.gravity = Gravity.CENTER_VERTICAL
    val back = TextView(this); back.text = "→"; back.textSize = 18f; back.gravity = Gravity.CENTER; back.setTextColor(green)
    back.background = GradientDrawable().apply { setColor(Color.parseColor("#EBE3CD")); shape = GradientDrawable.OVAL }
    back.setOnClickListener { showMushaf() }
    hdr.addView(back, LinearLayout.LayoutParams(dp(36), dp(36)))
    hdr.addView(View(this), LinearLayout.LayoutParams(dp(10), 1))
    val title = label("علاماتي", 22f, true); title.setTextColor(green); hdr.addView(title)
    col.addView(hdr, lp(0))

    val marks = Marks.list(st).sortedByDescending { it.ts }
    col.addView(label("عدد العلامات: " + Verses.arNum(marks.size), 12f).apply { setTextColor(Color.GRAY) }, lp(6))
    if (marks.isEmpty()) {
        col.addView(label("لا توجد علامات بعد. اضغط ضغطة طويلة على آية في المصحف لحفظ علامة «وقفت هنا».", 13f), lp(12))
    }
    val fmt = java.text.SimpleDateFormat("d/M/yyyy", java.util.Locale.US)
    for (m in marks) {
        val c = card()
        val r = LinearLayout(this); r.orientation = LinearLayout.HORIZONTAL; r.gravity = Gravity.CENTER_VERTICAL
        val idx = if (m.kind == "aya") m.idx else Verses.startOf(this, m.page)
        val what = "سورة " + Wird.surah(Verses.suraOf(this, idx)) + " · آية " + Verses.arNum(Verses.ayaOf(this, idx))
        val ic = TextView(this); ic.text = "🔖"; ic.textSize = 18f
        r.addView(ic, LinearLayout.LayoutParams(dp(30), -2))
        val t = label(what, 14f, true); t.setTextColor(Color.parseColor("#222222"))
        r.addView(t, LinearLayout.LayoutParams(0, -2, 1f))
        val del = btn("🗑", false) { Marks.remove(st, m); toast("تم حذف العلامة"); showMarks() }
        r.addView(del, LinearLayout.LayoutParams(dp(56), -2))
        c.addView(r)
        val date = if (m.ts > 0) " · " + fmt.format(java.util.Date(m.ts)).map { if (it in '0'..'9') "٠١٢٣٤٥٦٧٨٩"[it - '0'] else it }.joinToString("") else ""
        c.addView(label("صفحة " + Verses.arNum(m.page) + date, 11f).apply { setTextColor(Color.GRAY) }, lp(2))
        c.setOnClickListener {
            st.mushafView = m.page
            if (m.kind == "aya") st.mushafText = true
            showMushaf()
        }
        col.addView(c, lp(8))
    }
    setContentView(sv)
}
