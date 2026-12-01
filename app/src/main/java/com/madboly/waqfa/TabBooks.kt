package com.madboly.waqfa

import android.app.AlertDialog
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

internal fun MainActivity.booksBg(): Int = when (store.booksTheme) { 1 -> Color.parseColor("#F7EFDE"); 2 -> Color.parseColor("#121A19"); else -> Color.parseColor("#FBF7EC") }
internal fun MainActivity.booksFg(): Int = when (store.booksTheme) { 1 -> Color.parseColor("#3A2E22"); 2 -> Color.parseColor("#E9E3D3"); else -> Color.parseColor("#1D1D1D") }

internal fun MainActivity.showBooks() {
    screen = "books"
    val st = store
    keepScreen(false)
    val root = LinearLayout(this); root.orientation = LinearLayout.VERTICAL

    val colls = Colls.list(st)
    val strip = HorizontalScrollView(this); strip.isHorizontalScrollBarEnabled = false
    val sr = LinearLayout(this); sr.orientation = LinearLayout.HORIZONTAL; sr.setPadding(dp(12), dp(2), dp(12), dp(8))
    fun tabChip(label: String, id: String) {
        val on = st.booksTab == id
        val t = TextView(this); t.text = label; t.textSize = 12.5f; t.gravity = Gravity.CENTER
        t.setPadding(dp(12), dp(7), dp(12), dp(7))
        t.setTextColor(if (on) Color.WHITE else Color.parseColor("#555555"))
        if (on) t.setTypeface(t.typeface, android.graphics.Typeface.BOLD)
        t.background = GradientDrawable().apply {
            cornerRadius = dp(20).toFloat(); setColor(if (on) green else Color.WHITE)
        }
        t.setOnClickListener { st.booksTab = id; showBooks() }
        sr.addView(t, LinearLayout.LayoutParams(-2, -2).apply { setMargins(dp(3), 0, dp(3), 0) })
    }
    tabChip("الكل", "all")
    for (c in colls) tabChip(c.name, c.id)
    tabChip("خلصت", "done")
    tabChip("أقرأ فيها الآن", "reading")
    strip.addView(sr)
    root.addView(strip, LinearLayout.LayoutParams(-1, -2))

    val list = LinearLayout(this); list.orientation = LinearLayout.VERTICAL; list.setPadding(dp(14), 0, dp(14), dp(10))
    val books = Library.list(st)
    val shown = when (st.booksTab) {
        "all" -> books
        "done" -> books.filter { Library.isFinished(it) }
        "reading" -> books.filter { !Library.isFinished(it) }
        else -> books.filter { it.coll == st.booksTab }
    }
    if (books.isEmpty()) {
        list.addView(label("لا توجد كتب بعد. اضغط + لإضافة كتاب (PDF / EPUB / TXT).", 13f), lp(10))
    } else if (shown.isEmpty()) {
        list.addView(label("لا شيء في هذا التبويب.", 13f), lp(10))
    }
    for (b in shown) {
        val c = card()
        val r = LinearLayout(this); r.orientation = LinearLayout.HORIZONTAL; r.gravity = Gravity.CENTER_VERTICAL
        val cover = TextView(this); cover.text = ""; cover.setBackgroundColor(Color.parseColor("#EBE3CD"))
        val cv = LinearLayout.LayoutParams(dp(40), dp(54)); cv.setMargins(0, 0, dp(10), 0)
        val cvl = LinearLayout(this); cvl.orientation = LinearLayout.VERTICAL; cvl.background = GradientDrawable().apply { setColor(Color.parseColor("#EBE3CD")); cornerRadius = dp(6).toFloat() }
        r.addView(cvl, cv)
        val col2 = LinearLayout(this); col2.orientation = LinearLayout.VERTICAL
        val t = label(b.title, 14f, true); t.setTextColor(Color.parseColor("#222222")); col2.addView(t)
        col2.addView(label(b.type.uppercase() + " · صفحة " + b.cur + " من " + b.count, 11f).apply { setTextColor(Color.GRAY) }, lp(2))
        val chips = LinearLayout(this); chips.orientation = LinearLayout.HORIZONTAL
        val cn = Colls.byId(st, b.coll)?.name ?: ""
        if (cn.isNotEmpty()) {
            val ch = label(cn, 10.5f, true); ch.setTextColor(Color.WHITE); ch.setPadding(dp(8), dp(3), dp(8), dp(3))
            ch.background = GradientDrawable().apply { setColor(Color.parseColor(Colls.byId(st, b.coll)?.color ?: "#0F5C4A")); cornerRadius = dp(9).toFloat() }
            chips.addView(ch, LinearLayout.LayoutParams(-2, -2).apply { setMargins(0, 0, dp(4), 0) })
        }
        if (Library.isFinished(b)) {
            val ch = label("خلصت", 10.5f, true); ch.setTextColor(Color.WHITE); ch.setPadding(dp(8), dp(3), dp(8), dp(3))
            ch.background = GradientDrawable().apply { setColor(green); cornerRadius = dp(9).toFloat() }
            chips.addView(ch)
        }
        if (chips.childCount > 0) col2.addView(chips, lp(4))
        val prog = LinearLayout(this); prog.orientation = LinearLayout.HORIZONTAL
        val barBg = View(this); barBg.setBackgroundColor(Color.parseColor("#E8E1CC"))
        val bar = View(this); bar.setBackgroundColor(green)
        val pct = (100 * b.cur / b.count.coerceAtLeast(1)).coerceIn(0, 100)
        val barRow = LinearLayout(this); barRow.orientation = LinearLayout.HORIZONTAL
        barRow.addView(bar, LinearLayout.LayoutParams(0, dp(3), pct.toFloat()))
        barRow.addView(barBg, LinearLayout.LayoutParams(0, dp(3), (100 - pct).toFloat()))
        col2.addView(barRow, lp(6))
        r.addView(col2, LinearLayout.LayoutParams(0, -2, 1f))
        c.addView(r)
        c.setOnClickListener { showReader(b) }
        c.setOnLongClickListener { bookOptions(b); true }
        list.addView(c, lp(8))
    }
    root.addView(list, LinearLayout.LayoutParams(-1, 0, 1f))

    val rightRow = LinearLayout(this); rightRow.orientation = LinearLayout.HORIZONTAL; rightRow.gravity = Gravity.CENTER_VERTICAL
    val plus = TextView(this); plus.text = "+"; plus.textSize = 24f; plus.gravity = Gravity.CENTER; plus.setTextColor(Color.WHITE)
    plus.background = GradientDrawable().apply { setColor(green); shape = GradientDrawable.OVAL }
    plus.setOnClickListener { addBook() }
    rightRow.addView(plus, LinearLayout.LayoutParams(dp(40), dp(40)).apply { setMargins(0, 0, dp(8), 0) })
    shell("books", root, rightRow)
}

internal fun MainActivity.addBook() {
    startActivityForResult(
        android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT).addCategory(android.content.Intent.CATEGORY_OPENABLE).setType("*/*")
            .putExtra(android.content.Intent.EXTRA_MIME_TYPES, arrayOf("application/pdf", "application/epub+zip", "text/plain")), 13
    )
}

internal fun MainActivity.bookOptions(b: Library.Book) {
    val st = store
    val items = arrayListOf<String>()
    items.add("اجعله الكتاب الحالي")
    items.add(if (b.done) "أرجعه إلى «أقرأ فيها الآن»" else "علّمه كـ«خلصت»")
    items.add("تغيير المجموعة")
    items.add("حذف الكتاب")
    AlertDialog.Builder(this).setTitle(b.title).setItems(items.toTypedArray()) { _, i ->
        when (i) {
            0 -> { Library.setCurrent(st, b.id); toast("الكتاب الحالي: " + b.title); showBooks() }
            1 -> { Library.setDone(st, b.id, !b.done); showBooks() }
            2 -> pickCollection(b)
            else -> AlertDialog.Builder(this).setTitle("حذف " + b.title + "؟").setPositiveButton("حذف") { _, _ -> Library.delete(this, st, b.id); showBooks() }.setNegativeButton("إلغاء", null).show()
        }
    }.show()
}

internal fun MainActivity.pickCollection(b: Library.Book) {
    val st = store
    val colls = Colls.list(st)
    val names = ArrayList<String>(); names.add("بدون مجموعة"); for (c in colls) names.add(c.name); names.add("+ مجموعة جديدة")
    AlertDialog.Builder(this).setTitle("المجموعة").setItems(names.toTypedArray()) { _, i ->
        when {
            i == 0 -> { Library.setColl(st, b.id, ""); showBooks() }
            i <= colls.size -> { Library.setColl(st, b.id, colls[i - 1].id); showBooks() }
            else -> newCollection(b)
        }
    }.show()
}

internal fun MainActivity.newCollection(after: Library.Book? = null) {
    val st = store
    val lay = LinearLayout(this); lay.orientation = LinearLayout.VERTICAL; lay.setPadding(dp(20), dp(10), dp(20), dp(4)); lay.layoutDirection = View.LAYOUT_DIRECTION_RTL
    val name = EditText(this); name.hint = "اسم المجموعة"; name.setTextSize(14f); name.setSingleLine(true)
    lay.addView(name)
    var color = Colls.COLORS[0]
    var icon = Colls.ICONS[0]
    lay.addView(label("اللون", 12f).apply { setTextColor(Color.GRAY) }, lp(10))
    val cr = LinearLayout(this); cr.orientation = LinearLayout.HORIZONTAL
    val dots = ArrayList<TextView>()
    for (c in Colls.COLORS) {
        val d = TextView(this); d.text = "  "; d.setPadding(dp(6), dp(6), dp(6), dp(6))
        d.background = GradientDrawable().apply { setColor(Color.parseColor(c)); shape = GradientDrawable.OVAL }
        d.setOnClickListener { color = c; for (x in dots) x.alpha = if (x === d) 1f else 0.45f }
        dots.add(d); cr.addView(d, LinearLayout.LayoutParams(dp(30), dp(30)).apply { setMargins(dp(4), 0, dp(4), 0) })
    }
    lay.addView(cr, lp(4))
    lay.addView(label("الأيقونة", 12f).apply { setTextColor(Color.GRAY) }, lp(10))
    val ir = LinearLayout(this); ir.orientation = LinearLayout.HORIZONTAL
    val icons = ArrayList<TextView>()
    for (ic in Colls.ICONS) {
        val t = TextView(this); t.text = if (ic == "mark") "علامة" else if (ic == "books") "كتب" else "كتاب"; t.textSize = 11f; t.gravity = Gravity.CENTER
        t.setPadding(dp(8), dp(6), dp(8), dp(6)); t.setTextColor(green)
        t.background = GradientDrawable().apply { setColor(Color.parseColor("#EBE3CD")); cornerRadius = dp(9).toFloat() }
        t.setOnClickListener { icon = ic; for (x in icons) x.alpha = if (x === t) 1f else 0.45f }
        icons.add(t); ir.addView(t, LinearLayout.LayoutParams(-2, -2).apply { setMargins(dp(4), 0, dp(4), 0) })
    }
    lay.addView(ir, lp(4))
    AlertDialog.Builder(this).setTitle("مجموعة جديدة").setView(lay)
        .setPositiveButton("إنشاء") { _, _ ->
            val n = name.text.toString().trim()
            if (n.isEmpty()) { toast("اكتب اسم المجموعة"); return@setPositiveButton }
            val c = Colls.add(st, n, color, icon)
            if (after != null) Library.setColl(st, after.id, c.id)
            showBooks()
        }
        .setNegativeButton("إلغاء", null).show()
}

internal fun MainActivity.showReader(b: Library.Book, at: Int = -1) {
    screen = "reader"
    val st = store
    keepScreen(st.booksKeepOn)
    val total = b.count.coerceAtLeast(1)
    val cur = (if (at > 0) at else b.cur).coerceIn(1, total)
    Library.setPage(st, b.id, cur)
    val act = this
    val (sv, col) = page()
    sv.setBackgroundColor(booksBg())

    val hdr = LinearLayout(this); hdr.orientation = LinearLayout.HORIZONTAL; hdr.gravity = Gravity.CENTER_VERTICAL
    val back = TextView(this); back.text = "→"; back.textSize = 18f; back.gravity = Gravity.CENTER; back.setTextColor(green)
    back.background = GradientDrawable().apply { setColor(Color.parseColor("#EBE3CD")); shape = GradientDrawable.OVAL }
    back.setOnClickListener { showBooks() }
    hdr.addView(back, LinearLayout.LayoutParams(dp(36), dp(36)))
    hdr.addView(View(this), LinearLayout.LayoutParams(dp(10), 1))
    val titleCol = LinearLayout(this); titleCol.orientation = LinearLayout.VERTICAL
    titleCol.addView(label(b.title, 17f, true).apply { setTextColor(green) })
    titleCol.addView(label("صفحة " + cur + " من " + total, 11f).apply { setTextColor(Color.GRAY) })
    hdr.addView(titleCol)
    col.addView(hdr, lp(0))

    fun go(p: Int) { val np = p.coerceIn(1, total); showReader(b, np) }

    val gd = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent): Boolean = true
        override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
            if (e1 == null) return false
            val dx = e2.x - e1.x; val dy = e2.y - e1.y
            if (Math.abs(dx) > Math.abs(dy) * 1.4f && Math.abs(vx) > 600f) { go(if (dx > 0) cur + 1 else cur - 1); return true }
            return false
        }
    })
    val area = object : android.widget.FrameLayout(this) {
        private var x0 = 0f
        private var y0 = 0f
        private var t0 = 0L
        override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
            gd.onTouchEvent(ev)
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> { x0 = ev.x; y0 = ev.y; t0 = ev.eventTime }
                MotionEvent.ACTION_UP -> {
                    val dx = ev.x - x0
                    val dy = ev.y - y0
                    if (ev.eventTime - t0 < 900 && Math.abs(dx) > dp(48) && Math.abs(dx) > Math.abs(dy) * 1.2f) {
                        val target = if (dx > 0) cur + 1 else cur - 1
                        post { go(target) }
                    }
                }
            }
            return super.dispatchTouchEvent(ev)
        }
    }
    area.background = GradientDrawable().apply { setColor(booksBg()); cornerRadius = dp(18).toFloat() }
    if (b.type == "pdf") {
        val img = ImageView(this); img.scaleType = ImageView.ScaleType.FIT_CENTER
        img.setPadding(dp(4), dp(4), dp(4), dp(4))
        area.addView(img, android.widget.FrameLayout.LayoutParams(-1, -1))
        val w = resources.displayMetrics.widthPixels
        Library.async({ Library.pdfPage(act, b, cur, w) }) { bmp -> if (bmp != null) img.setImageBitmap(bmp) }
    } else {
        val tv = TextView(this); tv.textSize = st.booksFont.toFloat(); tv.setTextColor(booksFg())
        tv.setLineSpacing(0f, st.booksSpacing / 10f)
        tv.layoutDirection = View.LAYOUT_DIRECTION_RTL; tv.textDirection = View.TEXT_DIRECTION_RTL
        tv.setPadding(dp(16), dp(12), dp(16), dp(16))
        tv.text = Library.textPage(this, b, cur)
        val sc = ScrollView(this); sc.setBackgroundColor(booksBg()); sc.addView(tv)
        sc.setOnTouchListener { _, ev -> gd.onTouchEvent(ev); false }
        area.addView(sc, android.widget.FrameLayout.LayoutParams(-1, -1))
    }
    col.addView(area, LinearLayout.LayoutParams(-1, 0, 1f).apply { setMargins(0, dp(4), 0, dp(6)) })

    val row = LinearLayout(this); row.orientation = LinearLayout.HORIZONTAL
    row.addView(btn("السابقة", false) { go(cur - 1) }, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(4), 0, dp(4), 0) })
    row.addView(btn("الانتقال", false) {
        val lay = LinearLayout(this); lay.orientation = LinearLayout.VERTICAL; lay.setPadding(dp(20), dp(10), dp(20), dp(4)); lay.layoutDirection = View.LAYOUT_DIRECTION_RTL
        var dlg: AlertDialog? = null
        val pf = numField("رقم الصفحة (١ إلى $total)", "")
        lay.addView(pf)
        lay.addView(btn("اذهب", false) { val v = num(pf.text.toString()); if (v != null && v in 1..total) { dlg?.dismiss(); go(v) } else toast("اكتب رقمًا صحيحًا") }, lp(8))
        dlg = AlertDialog.Builder(this).setTitle("الانتقال").setView(lay).setNegativeButton("إغلاق", null).show()
    }, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(4), 0, dp(4), 0) })
    row.addView(btn("التالية", false) { go(cur + 1) }, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(4), 0, dp(4), 0) })
    col.addView(row, lp(2))
    col.addView(btn("إعدادات الكتب", false) { showSettings("books") }, lp(6))
    setContentView(sv)
}
