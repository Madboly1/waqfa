package com.madboly.waqfa

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.*
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {
    internal lateinit var store: Store
    private val h = Handler(Looper.getMainLooper())
    internal var screen = "home"
    private var status: TextView? = null
    private var toggle: Button? = null
    private var masterSw: Switch? = null
    private var stDot: View? = null; private var stTitle: TextView? = null; private var stMode: TextView? = null; private var stBig: TextView? = null
    private var stSub: TextView? = null; private var stFill: View? = null; private var stRest: View? = null; private var stMin: TextView? = null
    private var stNext: TextView? = null; private var stIssue: TextView? = null
    internal var settingsTab = "home"
    internal var mushafRead = false
    internal var perms: LinearLayout? = null
    internal var presetRow: LinearLayout? = null
    internal var pause: CheckBox? = null
    internal var durField: EditText? = null
    internal var pageField: EditText? = null
    internal var accountText: TextView? = null
    internal var backupText: TextView? = null
    internal var prayerText: TextView? = null
    private var permSig = ""
    private var backAt = 0L
    private var obPage: Int get() = store.obPage; set(v) { store.obPage = v }
    private var obRender: (() -> Unit)? = null
    internal var booksBox: LinearLayout? = null
    internal var redrawBooks: (() -> Unit)? = null
    internal val green = Color.parseColor("#0F5C4A")
    private val gold = Color.parseColor("#C9A24A")
    internal val cream = Color.parseColor("#FBF7EC")

    internal fun num(t: String): Int? {
        val sb = StringBuilder()
        for (c in t.trim()) sb.append(when (c) { in '\u0660'..'\u0669' -> '0' + (c - '\u0660'); in '\u06F0'..'\u06F9' -> '0' + (c - '\u06F0'); else -> c })
        return sb.toString().toIntOrNull()
    }
    internal fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    internal fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_SHORT).show()

    internal fun btn(t: String, filled: Boolean = true, onClick: () -> Unit): Button {
        val b = Button(this); b.text = t; b.isAllCaps = false
        b.setTextColor(if (filled) Color.WHITE else green)
        b.background = GradientDrawable().apply { setColor(if (filled) green else Color.parseColor("#E9E2CE")); cornerRadius = dp(12).toFloat() }
        b.setOnClickListener { onClick() }
        return b
    }
    internal fun lp(top: Int = 8) = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(top) }
    internal fun label(t: String, size: Float = 15f, bold: Boolean = false): TextView {
        val v = TextView(this); v.text = t; v.textSize = size; v.setTextColor(Color.parseColor("#222222"))
        if (bold) v.setTypeface(v.typeface, android.graphics.Typeface.BOLD); return v
    }
    internal fun card(): LinearLayout {
        val c = LinearLayout(this); c.orientation = LinearLayout.VERTICAL; c.setPadding(dp(14), dp(12), dp(14), dp(12))
        c.background = GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = dp(16).toFloat() }
        return c
    }
    internal fun page(): Pair<ScrollView, LinearLayout> {
        val sv = ScrollView(this); sv.setBackgroundColor(cream); sv.layoutDirection = View.LAYOUT_DIRECTION_RTL
        sv.isVerticalScrollBarEnabled = false; sv.isHorizontalScrollBarEnabled = false
        val col = LinearLayout(this); col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(20), dp(36), dp(20), dp(28)); sv.addView(col)
        return Pair(sv, col)
    }
    internal fun numField(hint: String, value: String): EditText {
        val e = EditText(this); e.hint = hint; e.inputType = InputType.TYPE_CLASS_NUMBER; e.setText(value); return e
    }
    internal fun textRow(e: EditText, saveTxt: String, onSave: () -> Unit): LinearLayout {
        val r = LinearLayout(this); r.orientation = LinearLayout.HORIZONTAL; r.gravity = Gravity.CENTER_VERTICAL
        r.addView(e, LinearLayout.LayoutParams(0, -2, 1f)); r.addView(btn(saveTxt, false, onSave)); return r
    }

    override fun onCreate(b: Bundle?) {
        Verses.preload(this)
        super.onCreate(b)
        store = Store(this)
        val cf = java.io.File(filesDir, "crash.txt")
        if (cf.exists()) { val t = try { cf.readText() } catch (_: Throwable) { "?" }; showError("آخر مرة توقف التطبيق بسبب خطأ", t); return }
        try {
            try { Background.scheduleAll(this) } catch (e: Throwable) { store.lastErr = "sched: " + e.javaClass.simpleName }
            try { handleIntent(intent) } catch (e: Throwable) { store.lastErr = "intent: " + e.javaClass.simpleName }
            if (intent?.getBooleanExtra("reader", false) == true) showReader() else if (!store.onboarded) showOnboarding() else showHome()
            if (store.enabled && store.usageOn && Build.VERSION.SDK_INT >= 29 && !Background.usageGranted(this)) h.postDelayed({ try { usageGuide() } catch (_: Throwable) {} }, 900)
            if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED)
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        } catch (e: Throwable) { showError("خطأ عند الفتح", trace(e)) }
    }

    private fun showReader() {
        screen = "reader"
        intent?.removeExtra("reader")
        val book = if (Library.nextIsBook(store)) Library.current(store) else null
        val page = if (book != null) book.cur else store.page
        val vres = if (book == null && store.qmode == "verses") Verses.view(this, store) else null
        val root = LinearLayout(this); root.orientation = LinearLayout.VERTICAL; root.setBackgroundColor(cream); root.layoutDirection = View.LAYOUT_DIRECTION_RTL
        val hd = TextView(this); hd.setTextColor(Color.WHITE); hd.textSize = 17f; hd.gravity = Gravity.CENTER; hd.setBackgroundColor(green); hd.setPadding(dp(16), dp(36), dp(16), dp(12))
        hd.text = if (vres != null) "وردك الآن  ·  " + vres.second else if (book != null) "وردك الآن  ·  " + book.title + "  ·  صفحة $page من " + book.count else "وردك الآن  ·  صفحة $page"
        root.addView(hd, LinearLayout.LayoutParams(-1, -2))
        if (vres != null) {
            vres.first.setBackgroundColor(Color.parseColor("#FBF7EC")); root.addView(vres.first, LinearLayout.LayoutParams(-1, 0, 1f))
        } else if (book != null && book.type != "pdf") {
            val tv = TextView(this); tv.text = "..."; Library.async({ Library.textPage(this, book, page) }) { r -> tv.text = r ?: "" }; tv.textSize = 18f; tv.setTextColor(Color.parseColor("#222222"))
            tv.setLineSpacing(0f, 1.25f); tv.setPadding(dp(18), dp(14), dp(18), dp(14)); tv.textDirection = View.TEXT_DIRECTION_FIRST_STRONG
            val sc = ScrollView(this); sc.addView(tv); root.addView(sc, LinearLayout.LayoutParams(-1, 0, 1f))
        } else {
            val img = ImageView(this); img.scaleType = ImageView.ScaleType.FIT_CENTER; img.setPadding(dp(6), dp(6), dp(6), dp(6))
            if (book != null) Library.async({ Library.pdfPage(this, book, page, resources.displayMetrics.widthPixels) }) { bmp -> if (bmp != null) img.setImageBitmap(bmp) }
            else try { assets.open(String.format(Locale.US, "pages/p%03d.webp", page)).use { android.graphics.BitmapFactory.decodeStream(it) }?.let { img.setImageBitmap(it) } } catch (_: Throwable) {}
            root.addView(img, LinearLayout.LayoutParams(-1, 0, 1f))
        }
        val row = LinearLayout(this); row.orientation = LinearLayout.HORIZONTAL; row.setPadding(dp(10), dp(8), dp(10), dp(16))
        row.addView(btn("قرأت وردي") { Wird.applyDone(store, book, page); try { (getSystemService(NOTIFICATION_SERVICE) as android.app.NotificationManager).cancel(3); (getSystemService(NOTIFICATION_SERVICE) as android.app.NotificationManager).cancel(2) } catch (_: Throwable) {}; showHome() }, LinearLayout.LayoutParams(0, dp(52), 2f).apply { setMargins(dp(4), 0, dp(4), 0) })
        row.addView(btn("لاحقًا", false) { Wird.applyLater(store); showHome() }, LinearLayout.LayoutParams(0, dp(52), 1f).apply { setMargins(dp(4), 0, dp(4), 0) })
        root.addView(row, LinearLayout.LayoutParams(-1, -2))
        Wird.markShown(store)
        setContentView(root)
    }

    private fun trace(e: Throwable): String { val sw = java.io.StringWriter(); e.printStackTrace(java.io.PrintWriter(sw)); return sw.toString().take(6000) }

    private fun showError(title: String, text: String) {
        screen = "error"
        val sv = ScrollView(this); sv.setBackgroundColor(cream)
        val col = LinearLayout(this); col.orientation = LinearLayout.VERTICAL; col.setPadding(dp(20), dp(36), dp(20), dp(28)); sv.addView(col)
        col.addView(TextView(this).apply { this.text = title; textSize = 20f; setTextColor(Color.parseColor("#9B1C1C")) })
        col.addView(TextView(this).apply { this.text = text; textSize = 11f; setTextIsSelectable(true); setTextColor(Color.parseColor("#222222")); setPadding(0, dp(12), 0, dp(12)) })
        col.addView(btn("نسخ الخطأ") {
            try { (getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(android.content.ClipData.newPlainText("waqfa", text)); toast("تم النسخ") } catch (_: Throwable) {}
        }, lp(6))
        col.addView(btn("متابعة", false) {
            try { java.io.File(filesDir, "crash.txt").delete() } catch (_: Throwable) {}
            try { recreate() } catch (_: Throwable) {}
        }, lp(8))
        col.addView(btn("إعادة ضبط الإعدادات ثم متابعة", false) {
            try { store.resetAll(); java.io.File(filesDir, "crash.txt").delete() } catch (_: Throwable) {}
            try { recreate() } catch (_: Throwable) {}
        }, lp(8))
        setContentView(sv)
    }

    override fun onNewIntent(i: Intent) { super.onNewIntent(i); setIntent(i); handleIntent(i); if (i.getBooleanExtra("reader", false)) { i.removeExtra("reader"); try { showReader() } catch (e: Throwable) { showError("خطأ في القراءة", trace(e)) } } }

    private fun handleIntent(i: Intent?) {
        val d = i?.data ?: return
        if (d.scheme != Drive.SCHEME) return
        i.data = null
        val code = d.getQueryParameter("code")
        if (code == null) { toast("تم إلغاء تسجيل الدخول"); return }
        toast("جاري تسجيل الدخول...")
        Thread { try {
            val err = Drive.exchange(store, code)
            var msg = err ?: "تم تسجيل الدخول"
            if (err == null) { val e2 = Drive.backup(store); store.backupMsg = e2 ?: ""; if (e2 != null) msg = e2 }
            runOnUiThread { toast(msg); if (screen == "settings") updateBackupViews() }
        } catch (_: Throwable) {} }.start()
    }

    // ---------------- Home ----------------
    private fun showHome() {
        screen = "home"
        val (sv, col) = page(); col.setPadding(dp(20), dp(4), dp(20), dp(16))
        val sw = Switch(this); sw.textSize = 14f; sw.setTextColor(green); masterSw = sw
        sw.isChecked = store.enabled; sw.text = if (store.enabled) "مُفعّلة" else "متوقفة"
        sw.setOnCheckedChangeListener { _, o -> if (o != store.enabled) toggleService() }
        val title = label("وَقفَة", 34f, true); title.setTextColor(green); title.gravity = Gravity.CENTER
        col.addView(title, lp(0))
        val verT = label("الإصدار " + (try { packageManager.getPackageInfo(packageName, 0).versionName } catch (_: Throwable) { "?" }), 12f); verT.gravity = Gravity.CENTER; verT.setTextColor(Color.GRAY); col.addView(verT, lp(2))
        status = TextView(this)
        val c1 = card(); c1.setPadding(dp(18), dp(16), dp(18), dp(16))
        val hr = LinearLayout(this); hr.orientation = LinearLayout.HORIZONTAL; hr.gravity = Gravity.CENTER_VERTICAL
        stDot = View(this); stDot!!.background = GradientDrawable().apply { setColor(Color.parseColor("#1EA97F")); shape = GradientDrawable.OVAL }
        hr.addView(stDot, LinearLayout.LayoutParams(dp(11), dp(11)).apply { setMargins(0, 0, 0, 0) })
        stTitle = label("", 17f, true).apply { setTextColor(green); setPadding(dp(8), 0, dp(8), 0) }; hr.addView(stTitle)
        hr.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        stMode = label("", 12f).apply { setTextColor(Color.GRAY) }; hr.addView(stMode)
        c1.addView(hr)
        stBig = label("", 30f, true).apply { setTextColor(green) }; c1.addView(stBig, lp(10))
        stSub = label("", 13f).apply { setTextColor(Color.parseColor("#777777")) }; c1.addView(stSub)
        val pb = LinearLayout(this); pb.orientation = LinearLayout.HORIZONTAL; pb.background = GradientDrawable().apply { setColor(Color.parseColor("#EFE7CF")); cornerRadius = dp(5).toFloat() }
        stFill = View(this); stFill!!.background = GradientDrawable().apply { setColor(gold); cornerRadius = dp(5).toFloat() }
        stRest = View(this)
        pb.addView(stFill, LinearLayout.LayoutParams(0, dp(10), 0f)); pb.addView(stRest, LinearLayout.LayoutParams(0, dp(10), 1000f))
        c1.addView(pb, lp(10))
        stMin = label("", 12f).apply { setTextColor(Color.GRAY) }; c1.addView(stMin, lp(4))
        c1.addView(View(this).apply { setBackgroundColor(Color.parseColor("#EEEEEE")) }, LinearLayout.LayoutParams(-1, dp(1)).apply { topMargin = dp(12) })
        c1.addView(label("وردك القادم", 12f).apply { setTextColor(Color.GRAY) }, lp(10))
        stNext = label("", 16f); c1.addView(stNext, lp(2))
        col.addView(c1, lp(14))
        stIssue = label("", 14f).apply { setTextColor(Color.parseColor("#8A5A00")); setPadding(dp(14), dp(12), dp(14), dp(12)); background = GradientDrawable().apply { setColor(Color.parseColor("#FFF3DC")); cornerRadius = dp(14).toFloat() }; visibility = View.GONE }
        col.addView(stIssue, lp(10))
        if (store.usageOn && Build.VERSION.SDK_INT >= 29 && !Background.usageGranted(this)) {
            val pw = label("⚠ إذن «الوصول لبيانات الاستخدام» غير مفعّل، والعدّ حاليًا تقديري. اضغط هنا لتفعيله.", 13f, true)
            pw.setTextColor(Color.parseColor("#B3261E")); pw.setPadding(dp(14), dp(12), dp(14), dp(12))
            pw.background = GradientDrawable().apply { setColor(Color.parseColor("#FBE4E2")); cornerRadius = dp(12).toFloat() }
            pw.setOnClickListener { usageGuide() }
            col.addView(pw, lp(10))
        }
        val cb = Library.current(store)
        if (store.mode != "quran" && cb != null) {
            val bc = card(); bc.addView(label("الكتاب الحالي", 12f).apply { setTextColor(Color.GRAY) }); bc.addView(label(cb.title, 17f, true))
            bc.addView(label("صفحة " + cb.cur + " من " + cb.count, 13f).apply { setTextColor(Color.GRAY) })
            val bar = LinearLayout(this); bar.orientation = LinearLayout.HORIZONTAL
            bar.addView(View(this).apply { background = GradientDrawable().apply { setColor(gold); cornerRadius = dp(4).toFloat() } }, LinearLayout.LayoutParams(0, dp(8), cb.cur.toFloat().coerceAtLeast(1f)))
            bar.addView(View(this).apply { background = GradientDrawable().apply { setColor(Color.parseColor("#E9E2CE")); cornerRadius = dp(4).toFloat() } }, LinearLayout.LayoutParams(0, dp(8), (cb.count - cb.cur).toFloat().coerceAtLeast(0f)))
            bc.addView(bar, lp(8)); col.addView(bc, lp(10))
        }

        val row = LinearLayout(this); row.orientation = LinearLayout.HORIZONTAL
        fun stat(t: String, v: String): LinearLayout {
            val c = card(); c.addView(label(t, 12f).apply { setTextColor(Color.GRAY) }); c.addView(label(v, 28f, true).apply { setTextColor(gold) }); return c
        }
        val wk = (0..6).sumOf { val c = Calendar.getInstance(); c.add(Calendar.DAY_OF_YEAR, -it); store.pagesOn(c) }
        row.addView(stat("أيام متتالية", store.streak().toString()), LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(0, 0, dp(6), 0) })
        row.addView(stat("ورد منجز هذا الأسبوع", wk.toString()), LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(6), 0, 0, 0) })
        col.addView(row, lp(14))

        val ch = card(); ch.addView(label("آخر ٧ أيام", 12f).apply { setTextColor(Color.GRAY) })
        val bars = LinearLayout(this); bars.orientation = LinearLayout.HORIZONTAL; bars.gravity = Gravity.BOTTOM
        val vals = (6 downTo 0).map { val c = Calendar.getInstance(); c.add(Calendar.DAY_OF_YEAR, -it); store.pagesOn(c) }
        val mx = (vals.maxOrNull() ?: 1).coerceAtLeast(1)
        for (v in vals) {
            val bar = View(this); bar.background = GradientDrawable().apply { setColor(if (v > 0) gold else Color.parseColor("#E9E2CE")); cornerRadius = dp(3).toFloat() }
            bars.addView(bar, LinearLayout.LayoutParams(0, dp(6 + 64 * v / mx), 1f).apply { setMargins(dp(3), 0, dp(3), 0) })
        }
        ch.addView(bars, LinearLayout.LayoutParams(-1, dp(76)).apply { topMargin = dp(8) })
        col.addView(ch, lp(12))

        val c3 = card()
        val avg = if (store.doneCount > 0) (store.sumMs / store.doneCount / 60000).toString() + " د" else "-"
        c3.addView(label("إجمالي الورد: ${store.totalPages}", 15f))
        c3.addView(label("متوسط وقت الشاشة قبل الورد: $avg", 15f), lp(6))
        c3.addView(label("مرات «لاحقًا»: ${store.laterCount}", 15f), lp(6))
        col.addView(c3, lp(12))
        section(col, "تفاصيل القراءة", false) { s ->
            fun ar(n: Int): String { val d = "٠١٢٣٤٥٦٧٨٩"; return n.toString().map { d[it - '0'] }.joinToString("") }
            val r3 = LinearLayout(this); r3.orientation = LinearLayout.HORIZONTAL
            for ((t, v) in listOf("ختمات" to store.khatmas, "صفحات المصحف" to store.pagesRead, "آيات" to store.ayatRead)) {
                val c = LinearLayout(this); c.orientation = LinearLayout.VERTICAL; c.gravity = Gravity.CENTER; c.setPadding(dp(6), dp(10), dp(6), dp(10))
                c.background = GradientDrawable().apply { setColor(Color.parseColor("#FCF7EC")); cornerRadius = dp(14).toFloat() }
                c.addView(label(ar(v), 24f, true).apply { setTextColor(gold); gravity = Gravity.CENTER }); c.addView(label(t, 12f).apply { setTextColor(Color.GRAY); gravity = Gravity.CENTER })
                r3.addView(c, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(3), 0, dp(3), 0) })
            }
            s.addView(r3, lp(4))
            s.addView(label("من الكتب: ${ar(store.bookPages)} صفحة", 15f), lp(10))
            Library.current(store)?.let { bk ->
                val done = (bk.cur - 1).coerceAtLeast(0); val pc = if (bk.count > 0) done * 100 / bk.count else 0
                s.addView(label("كتاب «${bk.title}»: ${ar(pc)}٪ · ${ar(done)} من ${ar(bk.count)} صفحة", 15f), lp(6))
            }
            s.addView(btn("إعادة ضبط الإحصائيات", false) {
                android.app.AlertDialog.Builder(this).setTitle("إعادة ضبط الإحصائيات؟")
                    .setMessage("سيُمسح: إجمالي الورد، الأيام المتتالية، أرقام الأسبوع والرسم، متوسط الوقت، مرات «لاحقًا»، الآيات، صفحات المصحف، الختمات، وعدّ صفحات الكتب.\n\nلن يتغير: صفحتك الحالية، تقدّم الكتب، الإعدادات، والنسخة الاحتياطية في درايف.\n\nلا يمكن التراجع.")
                    .setPositiveButton("مسح الإحصائيات") { _, _ -> store.resetStats(); toast("تمت إعادة الضبط"); showHome() }
                    .setNegativeButton("إلغاء", null).show()
            }, lp(12))
            s.addView(label("تُحسب من ضغطات «قرأت وردي» فقط. الكتب تُعدّ لوحدها ولا تدخل في الختمات والصفحات والآيات. العدّ يبدأ من هذا التحديث.", 12f).apply { setTextColor(Color.GRAY) }, lp(8))
        }
        val bottomPad = View(this); col.addView(bottomPad, LinearLayout.LayoutParams(-1, dp(16)))
        shell("home", sv, sw); refresh()
    }

    // ---------------- Shell (top bar with gear, bottom navigation) ----------------
    internal fun shell(tab: String, content: View, right: View?) {
        screen = tab
        val root = LinearLayout(this); root.orientation = LinearLayout.VERTICAL; root.setBackgroundColor(cream); root.layoutDirection = View.LAYOUT_DIRECTION_RTL
        val top = LinearLayout(this); top.orientation = LinearLayout.HORIZONTAL; top.gravity = Gravity.CENTER_VERTICAL; top.setPadding(dp(16), dp(34), dp(16), dp(4))
        val tt = label(if (tab == "mushaf") "المصحف" else if (tab == "books") "الكتب" else "", 20f, true)
        tt.setTextColor(green); top.addView(tt)
        top.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        if (right != null) top.addView(right, LinearLayout.LayoutParams(-2, -2))
        val gear = TextView(this); gear.text = "⚙"; gear.textSize = 22f; gear.gravity = Gravity.CENTER; gear.setTextColor(green)
        gear.background = GradientDrawable().apply { setColor(Color.parseColor("#EBE3CD")); shape = GradientDrawable.OVAL }
        gear.setOnClickListener { if (screen == "mushaf") leaveMushaf(); showSettings(tab) }
        top.addView(gear, LinearLayout.LayoutParams(dp(42), dp(42)))
        root.addView(top, LinearLayout.LayoutParams(-1, -2))
        root.addView(content, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(View(this).apply { setBackgroundColor(Color.parseColor("#E4DCC4")) }, LinearLayout.LayoutParams(-1, dp(1)))
        val nav = LinearLayout(this); nav.orientation = LinearLayout.HORIZONTAL; nav.setBackgroundColor(Color.WHITE); nav.setPadding(0, dp(6), 0, dp(8))
        for ((id, ic, t) in listOf(Triple("home", "🏠", "الرئيسية"), Triple("mushaf", "📖", "المصحف"), Triple("books", "📚", "الكتب"))) {
            val on = id == tab
            val v = TextView(this); v.text = ic + "\n" + t; v.gravity = Gravity.CENTER; v.textSize = 12f
            v.setTextColor(if (on) green else Color.parseColor("#888888")); if (on) v.setTypeface(v.typeface, android.graphics.Typeface.BOLD)
            v.setOnClickListener { if (!on) try { if (screen == "mushaf") leaveMushaf(); when (id) { "home" -> showHome(); "mushaf" -> showMushaf(); else -> showBooks() } } catch (e: Throwable) { showError("خطأ في الشاشة", trace(e)) } }
            nav.addView(v, LinearLayout.LayoutParams(0, -2, 1f))
        }
        root.addView(nav, LinearLayout.LayoutParams(-1, -2))
        setContentView(root)
    }

    // ---------------- Settings ----------------
    internal var usageRedraw: (() -> Unit)? = null
    internal fun section(col: LinearLayout, title: String, open: Boolean, grp: MutableList<Triple<TextView, View, String>>? = null, build: (LinearLayout) -> Unit) {
        val head = TextView(this); head.text = (if (open) "▾  " else "▸  ") + title; head.textSize = 17f; head.setTextColor(green)
        head.setTypeface(head.typeface, android.graphics.Typeface.BOLD); head.setPadding(dp(14), dp(12), dp(14), dp(12))
        head.background = GradientDrawable().apply { setColor(Color.parseColor("#EFE7CF")); cornerRadius = dp(12).toFloat() }
        val body = LinearLayout(this); body.orientation = LinearLayout.VERTICAL; body.setPadding(dp(4), dp(4), dp(4), dp(8))
        build(body); body.visibility = if (open) View.VISIBLE else View.GONE
        grp?.add(Triple(head, body, title))
        head.setOnClickListener {
            val o = body.visibility == View.VISIBLE
            if (!o) grp?.forEach { (h2, b2, t2) -> if (b2 !== body) { b2.visibility = View.GONE; h2.text = "▸  " + t2 } }
            body.visibility = if (o) View.GONE else View.VISIBLE; head.text = (if (o) "▸  " else "▾  ") + title
        }
        col.addView(head, lp(12)); col.addView(body, lp(2))
    }

    internal fun showSettings(tab: String = "home") {
        screen = "settings"; settingsTab = tab
        presetRow = null; durField = null; pageField = null; pause = null
        accountText = null; backupText = null; prayerText = null; perms = null
        val (sv, col) = page()
        val hdr = LinearLayout(this); hdr.orientation = LinearLayout.HORIZONTAL; hdr.gravity = Gravity.CENTER_VERTICAL
        val back = TextView(this); back.text = "→"; back.textSize = 20f; back.gravity = Gravity.CENTER; back.setTextColor(green)
        back.background = GradientDrawable().apply { setColor(Color.parseColor("#EBE3CD")); shape = GradientDrawable.OVAL }
        back.setOnClickListener { when (tab) { "mushaf" -> showMushaf(); "books" -> showBooks(); else -> showHome() } }
        hdr.addView(back, LinearLayout.LayoutParams(dp(38), dp(38)))
        hdr.addView(View(this), LinearLayout.LayoutParams(dp(12), 1))
        val title = label("إعدادات " + when (tab) { "mushaf" -> "المصحف"; "books" -> "الكتب"; else -> "الرئيسية" }, 24f, true)
        title.setTextColor(green); hdr.addView(title)
        col.addView(hdr, lp(0))
        if (tab == "home") {
        section(col, "الورد", true) { s ->
            val wgrp = mutableListOf<Triple<TextView, View, String>>()
            section(s, "اللي يظهر لما وقت التطبيقات يخلص", true, wgrp) { s2 ->
            fun askDhikr(done: () -> Unit) {
                val box = LinearLayout(this); box.orientation = LinearLayout.VERTICAL; box.setPadding(dp(16), dp(8), dp(16), dp(8))
                val et = EditText(this); et.setText(store.dhikrText); box.addView(et)
                val pr = LinearLayout(this); pr.orientation = LinearLayout.HORIZONTAL
                for (d in arrayOf("سبحان الله وبحمده", "سبحان الله", "الحمد لله", "الله أكبر")) pr.addView(btn(d, false) { et.setText(d) }, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(2), 0, dp(2), 0) })
                box.addView(pr, lp(6))
                android.app.AlertDialog.Builder(this).setTitle("الذكر").setView(box)
                    .setPositiveButton("حفظ") { _, _ -> store.dhikrText = et.text.toString(); done(); toast("تم الحفظ: " + store.dhikrText) }
                    .setNegativeButton("إلغاء", null).show()
            }
            fun askCount(done: () -> Unit) {
                val box = LinearLayout(this); box.orientation = LinearLayout.VERTICAL; box.setPadding(dp(16), dp(8), dp(16), dp(8))
                val et = numField("مثلًا ٣٣", store.dhikrTarget.toString()); box.addView(et)
                val pr = LinearLayout(this); pr.orientation = LinearLayout.HORIZONTAL
                for (n in listOf(10, 33, 50, 100)) pr.addView(btn(n.toString(), false) { et.setText(n.toString()) }, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(2), 0, dp(2), 0) })
                box.addView(pr, lp(6))
                box.addView(label("اكتب أي عدد تختاره، ويتحفظ ويبقى هو هدف العدّاد.", 12f).apply { setTextColor(Color.GRAY) }, lp(4))
                android.app.AlertDialog.Builder(this).setTitle("عدد التسبيحات").setView(box)
                    .setPositiveButton("حفظ") { _, _ ->
                        val v = num(et.text.toString())
                        if (v != null && v in 1..1000) { store.dhikrTarget = v; done(); toast("تم الحفظ: $v") } else toast("اكتب عددًا من ١ إلى ١٠٠٠")
                    }.setNegativeButton("إلغاء", null).show()
            }
            val mr = LinearLayout(this); mr.orientation = LinearLayout.HORIZONTAL
            fun drawAM() { mr.removeAllViews(); for ((tt, m) in listOf("عدّاد ذكر" to "dhikr", "صفحة قرآن" to "page")) mr.addView(btn(tt, store.afterMode == m) { store.afterMode = m; drawAM(); toast("تم الحفظ") }, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(3), 0, dp(3), 0) }) }
            s2.addView(mr, lp(4)); drawAM()
            val dTx = label("", 14f); fun drawD() { dTx.text = "الذكر: " + store.dhikrText; dTx.setTextColor(green) }
            s2.addView(dTx, lp(12)); drawD()
            s2.addView(btn("غيّر الذكر", false) { askDhikr { drawD() } }, lp(6))
            val dNu = label("", 14f); fun drawN() { dNu.text = "عدد التسبيحات: " + store.dhikrTarget; dNu.setTextColor(green) }
            s2.addView(dNu, lp(10)); drawN()
            s2.addView(btn("غيّر العدد", false) { askCount { drawN() } }, lp(6))
            s2.addView(label("في وضع الصفحة: زر «قرأت وردي» يظهر بعد", 13f).apply { setTextColor(Color.GRAY) }, lp(14))
            val gR = LinearLayout(this); gR.orientation = LinearLayout.HORIZONTAL
            fun drawG() { gR.removeAllViews(); for (g in listOf(10, 15, 20)) gR.addView(btn("$g ثانية", store.pageGateSec == g) { store.pageGateSec = g; drawG(); toast("تم الحفظ: $g ثانية") }, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(3), 0, dp(3), 0) }) }
            s2.addView(gR, lp(4)); drawG()
            s2.addView(label("العدّاد هو الافتراضي، والعدد والذكر من هنا وبيتحفظوا.", 12f).apply { setTextColor(Color.GRAY) }, lp(8))
            }


            section(s, "المدة", true, wgrp) { s2 ->
            presetRow = LinearLayout(this); presetRow!!.orientation = LinearLayout.HORIZONTAL
            s2.addView(label("المدة", 15f, true)); s2.addView(presetRow, lp(4))
            val et = numField("مدة مخصصة بالدقائق", store.targetMin.toString()); durField = et
            s2.addView(textRow(et, "حفظ") {
                val v = num(et.text.toString())
                if (v != null && v > 0) { store.targetMin = v; et.setText(v.toString()); refresh(); toast("تم الحفظ: $v دقيقة") } else toast("اكتب عدد دقائق صحيح")
            }, lp(6))
            }
            section(s, "الصفحة", false, wgrp) { s2 ->
            s2.addView(label("الصفحة", 15f, true), lp(12))
            val pe = numField("ابدأ من صفحة (١ إلى ٦٠٤)", store.page.toString()); pageField = pe
            s2.addView(textRow(pe, "حفظ") {
                val v = num(pe.text.toString())
                if (v != null && v in 1..604) { store.page = v; store.vidx = -1; pe.setText(v.toString()); refresh(); toast("تم الحفظ: صفحة $v") } else toast("اكتب رقم من 1 إلى 604")
            }, lp(6))
                s2.addView(label("نفس الصفحة التي يفتحها المصحف والتنبيه.", 12f).apply { setTextColor(Color.GRAY) }, lp(4))
            }
            section(s, "تثبيت الصفحة", false, wgrp) { s2 ->
                val st0 = label("", 12f).apply { setTextColor(Color.GRAY) }
                fun drawP() { st0.text = if (store.pinActive()) "مثبّت الآن: من صفحة ${store.pinFrom} إلى ${store.pinTo}" + (if (store.pinUntil > 0) " حتى " + java.text.SimpleDateFormat("yyyy/MM/dd", java.util.Locale.US).format(java.util.Date(store.pinUntil)) else " بلا نهاية") else "غير مفعّل: الورد يمشي على المصحف كله بالترتيب." }
                s2.addView(label("تكرار صفحة أو سورة تختارها بدل المصحف كله، لمدة تحددها.", 13f), lp(2))
                val sf = numField("رقم السورة (١ إلى ١١٤)", ""); val pf = numField("أو من صفحة", ""); val pt = numField("إلى صفحة", "")
                s2.addView(sf, lp(6))
                val prw = LinearLayout(this); prw.orientation = LinearLayout.HORIZONTAL
                prw.addView(pf, LinearLayout.LayoutParams(0, -2, 1f)); prw.addView(pt, LinearLayout.LayoutParams(0, -2, 1f)); s2.addView(prw, lp(4))
                var days = 7
                val dr = LinearLayout(this); dr.orientation = LinearLayout.HORIZONTAL
                fun drawD() { dr.removeAllViews(); for ((tt, d) in listOf("يوم" to 1, "٧ أيام" to 7, "٣٠ يومًا" to 30, "بلا حد" to 0)) dr.addView(btn(tt, days == d) { days = d; drawD() }, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(3), 0, dp(3), 0) }) }
                drawD(); s2.addView(label("المدة", 15f, true), lp(8)); s2.addView(dr, lp(4))
                s2.addView(btn("تثبيت", true) {
                    val sn = num(sf.text.toString())
                    var a: Int? = null; var b: Int? = null
                    if (sn != null) { Wird.surahPages(sn)?.let { a = it.first; b = it.second } }
                    else { a = num(pf.text.toString()); b = num(pt.text.toString()) ?: a }
                    val x = a; val y = b
                    if (x != null && y != null && x in 1..604 && y in x..604) {
                        store.pinFrom = x; store.pinTo = y; store.pinUntil = if (days == 0) 0L else System.currentTimeMillis() + days * 86400000L
                        store.page = x; store.vidx = -1; drawP(); refresh(); toast("تم التثبيت")
                    } else toast("اكتب رقم سورة صحيح أو صفحات صحيحة")
                }, lp(6))
                s2.addView(btn("إلغاء التثبيت", false) { store.pinFrom = 0; store.pinTo = 0; store.pinUntil = 0L; drawP(); toast("تم الإلغاء") }, lp(6))
                drawP(); s2.addView(st0, lp(4))
            }
        }

        section(col, "ما الذي يظهر؟", false) { s ->
            val modeRow = LinearLayout(this); modeRow.orientation = LinearLayout.HORIZONTAL
            fun drawModes() {
                modeRow.removeAllViews()
                for ((t, m) in listOf("القرآن" to "quran", "كتبي" to "books", "بالتناوب" to "alt")) {
                    modeRow.addView(btn(t, store.mode == m) { store.mode = m; drawModes(); toast("تم الحفظ") }, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(3), 0, dp(3), 0) })
                }
            }
            drawModes(); s.addView(modeRow, lp(4))
            s.addView(label("بالتناوب: مرة صفحة قرآن ومرة صفحة من كتابك الحالي. لو ما أضفت كتابًا يظهر القرآن.", 12f).apply { setTextColor(Color.GRAY) }, lp(8))
        }

        section(col, "شكل العرض", false) { s ->
            val vr = LinearLayout(this); vr.orientation = LinearLayout.HORIZONTAL
            fun drawQ() {
                vr.removeAllViews()
                for ((tt, m) in listOf("صفحة كاملة" to "page", "عدد آيات" to "verses")) {
                    vr.addView(btn(tt, store.qmode == m) { if (m == "verses" && store.vidx < 0) store.vidx = Verses.startOf(this, store.page); store.qmode = m; drawQ(); toast("تم الحفظ") }, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(3), 0, dp(3), 0) })
                }
            }
            drawQ(); s.addView(vr, lp(4))
            s.addView(label("عدد الآيات في كل مرة", 15f, true), lp(12))
            val ve = numField("مثلًا ٥", store.vcount.toString())
            s.addView(textRow(ve, "حفظ") { val v = num(ve.text.toString()); if (v != null && v in 1..50) { store.vcount = v; ve.setText(v.toString()); toast("تم الحفظ: $v") } else toast("اكتب رقم من 1 إلى 50") }, lp(4))
            s.addView(label("وضع الآيات يعرض نصًا بخط أميري قرآن بدل صورة المصحف، وتتقدّم الآيات بعد كل «قرأت وردي».", 12f).apply { setTextColor(Color.GRAY) }, lp(6))
        }

        section(col, "شكل النافذة", false) { s ->
            val wr = LinearLayout(this); wr.orientation = LinearLayout.HORIZONTAL
            fun drawW() { wr.removeAllViews(); for ((tt, hf) in listOf("نصف الشاشة (الأعلى)" to true, "ملء الشاشة" to false)) wr.addView(btn(tt, store.halfScreen == hf) { store.halfScreen = hf; drawW(); toast("تم الحفظ") }, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(3), 0, dp(3), 0) }) }
            drawW(); s.addView(wr, lp(4))
            s.addView(label("نصف الشاشة: النافذة في النصف الأعلى فقط، والنصف الأسفل يبقى لتطبيقك (مثل يوتيوب). ملء الشاشة: تغطي الشاشة كلها.", 12f).apply { setTextColor(Color.GRAY) }, lp(4))
        }

        section(col, "التذكير", true) { s ->
            val rgrp = mutableListOf<Triple<TextView, View, String>>()
            section(s, "تذكير دوري", store.periodic, rgrp) { s2 ->
                val sw = Switch(this); sw.text = "تذكير دوري"; sw.textSize = 16f; sw.isChecked = store.periodic
                val box = LinearLayout(this); box.orientation = LinearLayout.VERTICAL
                val note = label("", 12f).apply { setTextColor(Color.GRAY) }
                fun drawP2() {
                    box.removeAllViews(); box.visibility = if (store.periodic) View.VISIBLE else View.GONE
                    if (!store.periodic) return
                    box.addView(label("كل كم دقيقة؟", 15f, true), lp(8))
                    val r = LinearLayout(this); r.orientation = LinearLayout.HORIZONTAL
                    for ((tt, m) in listOf("كل ساعة" to 60, "كل ساعة ونصف" to 90)) r.addView(btn(tt, store.periodMin == m) { store.periodMin = m; store.periodReset(); drawP2(); toast("تم الحفظ") }, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(3), 0, dp(3), 0) })
                    box.addView(r, lp(4))
                    val pe2 = numField("أو عدد دقائق مخصص (٥ إلى ٦٠٠)", store.periodMin.toString())
                    box.addView(textRow(pe2, "حفظ") { val v = num(pe2.text.toString()); if (v != null && v in 5..600) { store.periodMin = v; store.periodReset(); drawP2(); toast("تم الحفظ: $v دقيقة") } else toast("اكتب رقمًا من ٥ إلى ٦٠٠") }, lp(4))
                    note.text = "تظهر النافذة كل ${store.periodMin} دقيقة بعد آخر ورد، سواء كنت تستخدم الهاتف أو لا. لو الشاشة مقفلة تظهر أول ما تفتحها."
                    box.addView(note, lp(4))
                }
                sw.setOnCheckedChangeListener { _, o -> store.periodic = o; if (o) store.periodReset(); drawP2(); Background.accrue(this, false) }
                s2.addView(sw); drawP2(); s2.addView(box)
            }
            section(s, "تذكير حسب استخدام الهاتف", !store.periodic, rgrp) { s2 ->
            val sw = Switch(this); sw.text = "تذكير حسب استخدام الهاتف"; sw.textSize = 16f; sw.isChecked = store.usageOn
            val box = LinearLayout(this); box.orientation = LinearLayout.VERTICAL
            fun drawU() {
                box.removeAllViews(); box.visibility = if (store.usageOn) View.VISIBLE else View.GONE
                if (!store.usageOn) return
                if (Build.VERSION.SDK_INT >= 29) {
                    if (Background.usageGranted(this)) box.addView(label("✓ العدّ الدقيق عبر النظام مفعّل.", 13f).apply { setTextColor(green) }, lp(2))
                    else {
                        val warn = label("⚠ الإذن غير مفعّل بعد، والعدّ حاليًا تقديري.", 13f, true)
                        warn.setTextColor(Color.parseColor("#B3261E")); warn.setPadding(dp(10), dp(8), dp(10), dp(8))
                        warn.background = GradientDrawable().apply { setColor(Color.parseColor("#FBE4E2")); cornerRadius = dp(10).toFloat() }
                        box.addView(warn, lp(6))
                        box.addView(label("خطوات التفعيل:", 14f, true), lp(8))
                        box.addView(label("١) اضغط الزر تحت.", 13f), lp(2))
                        box.addView(label("٢) اختر «وَقفَة» من القائمة.", 13f), lp(2))
                        box.addView(label("٣) فعّل «السماح بالوصول لبيانات الاستخدام».", 13f), lp(2))
                        box.addView(label("٤) ارجع للتطبيق. لو ظهر الخيار «محظور» فذلك من إعدادات الجهاز.", 12f).apply { setTextColor(Color.GRAY) }, lp(2))
                        box.addView(btn("افتح شاشة الإذن الآن", true) {
                            try { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:$packageName"))) }
                            catch (_: Throwable) { try { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) } catch (_: Throwable) {} }
                        }, lp(8))
                    }
                }
                box.addView(label("ذكّرني بعد كم دقيقة استخدام؟", 15f, true), lp(10))
                val r = LinearLayout(this); r.orientation = LinearLayout.HORIZONTAL
                for (m in listOf(10, 15, 30, 45, 60)) r.addView(btn("$m", store.targetMin == m) { store.targetMin = m; drawU(); refresh(); toast("تم الحفظ: $m دقيقة") }, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(2), 0, dp(2), 0) })
                box.addView(r, lp(4))
                box.addView(label("الحالي: ${store.targetMin} دقيقة. مدة مخصصة من قسم «الورد».", 12f).apply { setTextColor(Color.GRAY) }, lp(2))
            }
            usageRedraw = { drawU() }
            sw.setOnCheckedChangeListener { _, o -> store.usageOn = o; drawU(); Background.accrue(this, false) }
            s2.addView(sw); drawU(); s2.addView(box)
            }
        }

        section(col, "التنبيه الذكي", false) { s ->
            val sv = CheckBox(this); sv.text = "تأجيل النافذة والشاشة بالعرض (فيديو أو ألعاب)"; sv.isChecked = store.smartVideo
            sv.setOnCheckedChangeListener { _, o -> store.smartVideo = o }; s.addView(sv)
            val wc = CheckBox(this); wc.text = "العدّ بالوقت العادي (مش وقت الاستخدام فقط)"; wc.isChecked = store.wallMode
            wc.setOnCheckedChangeListener { _, o -> store.wallMode = o }; s.addView(wc, lp(6))
            s.addView(label("المكالمات تؤجّل النافذة تلقائيًا دائمًا.", 12f).apply { setTextColor(Color.GRAY) }, lp(2))
            s.addView(label("مدة «لاحقًا» بالدقائق (وقت شاشة)", 15f, true), lp(12))
            val le = numField("مثلًا ٥", store.snoozeMin.toString())
            s.addView(textRow(le, "حفظ") { val v = num(le.text.toString()); if (v != null && v in 1..120) { store.snoozeMin = v; le.setText(v.toString()); toast("تم الحفظ: $v دقيقة") } else toast("اكتب رقم من 1 إلى 120") }, lp(4))
            s.addView(label("أقصى عدد نوافذ في اليوم (٠ بلا حد)", 15f, true), lp(12))
            val me = numField("٠", store.maxPerDay.toString())
            s.addView(textRow(me, "حفظ") { val v = num(me.text.toString()); if (v != null && v in 0..100) { store.maxPerDay = v; me.setText(v.toString()); toast("تم الحفظ: $v") } else toast("اكتب رقم من 0 إلى 100") }, lp(4))
            val qc = CheckBox(this); qc.text = "ساعات الهدوء (بلا نوافذ)"; qc.isChecked = store.quietOn
            qc.setOnCheckedChangeListener { _, o -> store.quietOn = o }; s.addView(qc, lp(12))
            val qf = numField("من الساعة (0-23)", (store.quietFrom / 60).toString()); val qt = numField("إلى الساعة (0-23)", (store.quietTo / 60).toString())
            val qr = LinearLayout(this); qr.orientation = LinearLayout.HORIZONTAL
            qr.addView(qf, LinearLayout.LayoutParams(0, -2, 1f)); qr.addView(qt, LinearLayout.LayoutParams(0, -2, 1f)); s.addView(qr, lp(4))
            s.addView(btn("حفظ ساعات الهدوء", false) {
                val f = num(qf.text.toString()); val t = num(qt.text.toString())
                if (f != null && t != null && f in 0..23 && t in 0..23) { store.quietFrom = f * 60; store.quietTo = t * 60; qf.setText(f.toString()); qt.setText(t.toString()); toast("تم الحفظ") } else toast("اكتب ساعات من 0 إلى 23")
            }, lp(6))
        }

        section(col, "أوقات الصلاة", false) { s ->
            val sw = CheckBox(this); sw.text = "تجنّب التنبيه وقت الصلاة"; sw.isChecked = store.prayerOn
            sw.setOnCheckedChangeListener { _, o -> store.prayerOn = o }
            s.addView(sw)
            val cityE = EditText(this); cityE.hint = "المدينة (بالإنجليزي مثل Cairo)"; cityE.setText(store.city)
            val ctyE = EditText(this); ctyE.hint = "الدولة (بالإنجليزي مثل Egypt)"; ctyE.setText(store.country)
            s.addView(cityE, lp(6)); s.addView(ctyE, lp(2))
            val bE = numField("دقائق قبل الصلاة", store.pBefore.toString()); val aE = numField("دقائق بعد الصلاة", store.pAfter.toString())
            s.addView(label("المواقيت: الهيئة المصرية العامة للمساحة، وتُحمّل من الإنترنت وتُحفظ على الجهاز", 12f).apply { setTextColor(Color.GRAY) }, lp(4))
            val r = LinearLayout(this); r.orientation = LinearLayout.HORIZONTAL
            r.addView(bE, LinearLayout.LayoutParams(0, -2, 1f)); r.addView(aE, LinearLayout.LayoutParams(0, -2, 1f)); s.addView(r, lp(6))
            prayerText = label(store.prayerMsg, 13f); s.addView(prayerText, lp(6))
            s.addView(btn("حفظ وتحديث المواقيت", false) {
                val cy = cityE.text.toString().trim(); val co = ctyE.text.toString().trim()
                if (cy.isEmpty() || co.isEmpty()) { toast("اكتب المدينة والدولة"); return@btn }
                store.city = cy; store.country = co
                num(bE.text.toString())?.let { store.pBefore = it }; num(aE.text.toString())?.let { store.pAfter = it }
                bE.setText(store.pBefore.toString()); aE.setText(store.pAfter.toString())
                prayerText?.text = "جاري التحميل..."
                Thread { try { val ok = Prayer.fetchNow(store); runOnUiThread { prayerText?.text = store.prayerMsg; toast(if (ok) "تم" else "فشل التحميل") } } catch (_: Throwable) {} }.start()
            }, lp(8))
        }

        section(col, "النسخ الاحتياطي", false) { s ->
            accountText = label("", 14f); s.addView(accountText)
            s.addView(btn("تسجيل الدخول بجوجل", true) { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Drive.authUrl(store)))) }, lp(6))
            val au = CheckBox(this); au.text = "نسخ تلقائي يومي إلى درايف"; au.isChecked = store.autoBackup
            au.setOnCheckedChangeListener { _, o -> store.autoBackup = o }
            s.addView(au, lp(8))
            backupText = label("", 13f); s.addView(backupText, lp(4))
            s.addView(btn("نسخ الآن", false) {
                toast("جاري النسخ..."); Thread { try { val e = Drive.backup(store); store.backupMsg = e ?: ""; runOnUiThread { toast(e ?: "تم النسخ"); updateBackupViews() } } catch (_: Throwable) {} }.start()
            }, lp(8))
            s.addView(btn("استعادة من درايف", false) {
                toast("جاري الاستعادة..."); Thread { try { val e = Drive.restore(store); runOnUiThread { toast(e ?: "تمت الاستعادة"); if (e == null) showSettings() } } catch (_: Throwable) {} }.start()
            }, lp(6))
            s.addView(btn("تسجيل الخروج", false) { val rt = store.refreshToken; store.refreshToken = ""; store.email = ""; Thread { Drive.revoke(rt) }.start(); updateBackupViews() }, lp(6))
            s.addView(label("نسخة محلية", 14f, true), lp(14))
            s.addView(btn("تصدير ملف", false) {
                val i = Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json").putExtra(Intent.EXTRA_TITLE, "waqfa-backup.json")
                startActivityForResult(i, 11)
            }, lp(6))
            s.addView(btn("استيراد ملف", false) {
                startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 12)
            }, lp(6))
            s.addView(label("يُحفظ: الإعدادات والصفحة الحالية والإحصائيات وتقدّم الكتب (ملفات الكتب نفسها لا تُنسخ)، في مساحة التطبيق الخاصة في درايف.", 12f).apply { setTextColor(Color.GRAY) }, lp(8))
            updateBackupViews()
        }

        section(col, "الأذونات والبطارية", false) { s -> perms = LinearLayout(this); perms!!.orientation = LinearLayout.VERTICAL; s.addView(perms) }

        section(col, "عن التطبيق", false) { s ->
            s.addView(btn("تحقق من التحديث", false) { checkUpdate() }, lp(6))
            s.addView(btn("عرض الشرح", false) { obPage = 0; showOnboarding() }, lp(6))
            val ver = label("الإصدار ${packageManager.getPackageInfo(packageName, 0).versionName}", 12f); ver.gravity = Gravity.CENTER; s.addView(ver, lp(10))
            val credit = label("صفحات المصحف: مصحف المدينة النبوية، مجمع الملك فهد لطباعة المصحف الشريف", 11f)
            credit.gravity = Gravity.CENTER; credit.setTextColor(Color.GRAY); s.addView(credit, lp(8))
            val c2 = label("نص القرآن (وضع الآيات): Tanzil Project، tanzil.net، رخصة Creative Commons Attribution 3.0، بدون أي تعديل على النص.", 11f)
            c2.gravity = Gravity.CENTER; c2.setTextColor(Color.GRAY); s.addView(c2, lp(6))
            val c3 = label("الخط: Amiri Quran، رخصة SIL Open Font License 1.1 (الملف مرفق داخل التطبيق).", 11f)
            c3.gravity = Gravity.CENTER; c3.setTextColor(Color.GRAY); s.addView(c3, lp(6))
        }
        }
        if (tab == "mushaf") {
        section(col, "المصحف", true) { s ->
            val cc = CheckBox(this); cc.text = "احسب قراءتي في تبويب المصحف"; cc.isChecked = store.mushafCount
            cc.setOnCheckedChangeListener { _, o -> store.mushafCount = o }; s.addView(cc)
            s.addView(label("مطفأ افتراضيًا. لو شغّلته يظهر زر «أتممت الصفحة» في المصحف، ولا يُحسب شيء إلا بضغطه (ختمات وصفحات وآيات فقط).", 12f).apply { setTextColor(Color.GRAY) }, lp(2))
            s.addView(label("شكل العرض في المصحف", 15f, true), lp(10))
            val mr = LinearLayout(this); mr.orientation = LinearLayout.HORIZONTAL
            fun drawMM() { mr.removeAllViews(); for ((tt, tx) in listOf("نص الآيات" to true, "صورة المصحف" to false)) mr.addView(btn(tt, store.mushafText == tx) { store.mushafText = tx; drawMM(); toast("تم الحفظ") }, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(3), 0, dp(3), 0) }) }
            drawMM(); s.addView(mr, lp(4))
            s.addView(label("حجم الخط في وضع النص", 15f, true), lp(12))
            val szl = label("", 15f, true); szl.setTextColor(green)
            val sb2 = SeekBar(this); sb2.max = 24; sb2.progress = (store.mushafFont - 16).coerceIn(0, 24)
            fun showSz() { szl.text = store.mushafFont.toString() }
            sb2.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, pr: Int, fromUser: Boolean) { store.mushafFont = 16 + pr; showSz() }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
            showSz()
            val szr = LinearLayout(this); szr.orientation = LinearLayout.HORIZONTAL; szr.gravity = Gravity.CENTER_VERTICAL
            szr.addView(sb2, LinearLayout.LayoutParams(0, -2, 1f)); szr.addView(szl, LinearLayout.LayoutParams(dp(44), -2))
            s.addView(szr, lp(4))
            s.addView(label("من ١٦ إلى ٤٠، ويظهر الرقم بجانب الشريط. يخص تبويب المصحف فقط.", 12f).apply { setTextColor(Color.GRAY) }, lp(4))
            s.addView(label("نمط القراءة", 15f, true), lp(12))
            val thr = LinearLayout(this); thr.orientation = LinearLayout.HORIZONTAL
            fun drawTh() { thr.removeAllViews(); for ((tt, v2) in listOf("فاتح" to 0, "دافئ" to 1, "ليلي" to 2)) thr.addView(btn(tt, store.mushafTheme == v2) { store.mushafTheme = v2; drawTh() }, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(2), 0, dp(2), 0) }) }
            drawTh(); s.addView(thr, lp(4))
            s.addView(label("في وضع الصور يُعتم على الصفحة نفسها ليلًا.", 12f).apply { setTextColor(Color.GRAY) }, lp(2))

            s.addView(label("تباعد الأسطر", 15f, true), lp(12))
            val spv = label("", 14f, true); spv.setTextColor(green)
            val spb = SeekBar(this); spb.max = 16; spb.progress = (store.mushafSpacing - 10).coerceIn(0, 16)
            fun showSp() { spv.text = String.format(Locale.US, "%.1f", store.mushafSpacing / 10f) }
            spb.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, pr: Int, fromUser: Boolean) { store.mushafSpacing = 10 + pr; showSp() }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
            showSp()
            val spr = LinearLayout(this); spr.orientation = LinearLayout.HORIZONTAL; spr.gravity = Gravity.CENTER_VERTICAL
            spr.addView(spb, LinearLayout.LayoutParams(0, -2, 1f)); spr.addView(spv, LinearLayout.LayoutParams(dp(44), -2))
            s.addView(spr, lp(4))

            val mko = CheckBox(this); mko.text = "إبقاء الشاشة مضاءة أثناء القراءة"; mko.isChecked = store.mushafKeepOn
            mko.setOnCheckedChangeListener { _, o -> store.mushafKeepOn = o }; s.addView(mko, lp(10))
        }

            val note = label("«علامتي» تُحفظ داخل تبويب المصحف، وصفحة المصحف منفصلة عن صفحة الورد في الرئيسية.", 12f)
            note.setTextColor(Color.parseColor("#555555")); note.setPadding(dp(14), dp(10), dp(14), dp(10))
            note.background = GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = dp(12).toFloat() }
            col.addView(note, lp(10))
        }
        if (tab == "books") {
            section(col, "الكتب", true) { s ->
                s.addView(label("نمط القراءة", 15f, true), lp(2))
                val thr = LinearLayout(this); thr.orientation = LinearLayout.HORIZONTAL
                fun drawTh() { thr.removeAllViews(); for ((tt, v2) in listOf("فاتح" to 0, "دافئ" to 1, "ليلي" to 2)) thr.addView(btn(tt, store.booksTheme == v2) { store.booksTheme = v2; drawTh() }, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(2), 0, dp(2), 0) }) }
                drawTh(); s.addView(thr, lp(4))

                s.addView(label("حجم الخط", 15f, true), lp(12))
                val fv = label("", 14f, true); fv.setTextColor(green)
                val fb = SeekBar(this); fb.max = 24; fb.progress = (store.booksFont - 16).coerceIn(0, 24)
                fun showF() { fv.text = store.booksFont.toString() }
                fb.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(sb: SeekBar?, pr: Int, fromUser: Boolean) { store.booksFont = 16 + pr; showF() }
                    override fun onStartTrackingTouch(sb: SeekBar?) {}
                    override fun onStopTrackingTouch(sb: SeekBar?) {}
                })
                showF()
                val fr = LinearLayout(this); fr.orientation = LinearLayout.HORIZONTAL; fr.gravity = Gravity.CENTER_VERTICAL
                fr.addView(fb, LinearLayout.LayoutParams(0, -2, 1f)); fr.addView(fv, LinearLayout.LayoutParams(dp(44), -2))
                s.addView(fr, lp(4))

                s.addView(label("تباعد الأسطر", 15f, true), lp(12))
                val spv = label("", 14f, true); spv.setTextColor(green)
                val spb = SeekBar(this); spb.max = 16; spb.progress = (store.booksSpacing - 10).coerceIn(0, 16)
                fun showSp() { spv.text = String.format(Locale.US, "%.1f", store.booksSpacing / 10f) }
                spb.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(sb: SeekBar?, pr: Int, fromUser: Boolean) { store.booksSpacing = 10 + pr; showSp() }
                    override fun onStartTrackingTouch(sb: SeekBar?) {}
                    override fun onStopTrackingTouch(sb: SeekBar?) {}
                })
                showSp()
                val spr = LinearLayout(this); spr.orientation = LinearLayout.HORIZONTAL; spr.gravity = Gravity.CENTER_VERTICAL
                spr.addView(spb, LinearLayout.LayoutParams(0, -2, 1f)); spr.addView(spv, LinearLayout.LayoutParams(dp(44), -2))
                s.addView(spr, lp(4))

                val ko = CheckBox(this); ko.text = "إبقاء الشاشة مضاءة أثناء القراءة"; ko.isChecked = store.booksKeepOn
                ko.setOnCheckedChangeListener { _, o -> store.booksKeepOn = o }; s.addView(ko, lp(12))

                val bp = CheckBox(this); bp.text = "تجنّب وقت الصلاة مع صفحات الكتب"; bp.isChecked = store.booksPrayer
                bp.setOnCheckedChangeListener { _, o -> store.booksPrayer = o }; s.addView(bp, lp(12))
                s.addView(label("مطفأ افتراضيًا. المواقيت تُضبط من إعدادات الرئيسية فقط (" + store.city + " · " + store.pBefore + " دقيقة قبل و" + store.pAfter + " بعد).", 12f).apply { setTextColor(Color.GRAY) }, lp(4))

                s.addView(label("الكتب لا تدخل في الختمات ولا في إحصائيات المصحف، وملفاتها تبقى على هاتفك. إضافة كتاب من تبويب الكتب بزر +.", 12f).apply { setTextColor(Color.GRAY) }, lp(10))
            }
        }
        setContentView(sv); permSig = ""; refresh()
    }

    private fun updateBackupViews() {
        accountText?.text = if (store.tokenUnreadable()) Drive.TOKEN_LOST else if (store.email.isNotEmpty()) "الحساب: " + store.email else if (store.refreshToken.isNotEmpty()) "مسجّل الدخول" else "غير مسجّل الدخول"
        val last = if (store.lastBackup > 0) "آخر نسخة: " + SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.US).format(Date(store.lastBackup)) else "لا توجد نسخة بعد"
        backupText?.text = last + (if (store.backupMsg.isNotEmpty()) "\n" + store.backupMsg else "")
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(rq: Int, rs: Int, data: Intent?) {
        super.onActivityResult(rq, rs, data)
        val u = data?.data ?: return
        if (rs != RESULT_OK) return
        if (rq == 13) {
            toast("جاري إضافة الكتاب...")
            Thread { try { val e = Library.add(this, store, u); runOnUiThread { toast(e ?: "تمت إضافة الكتاب"); if (screen == "books") redrawBooks?.invoke() } } catch (_: Throwable) {} }.start()
            return
        }
        try {
            if (rq == 11) { contentResolver.openOutputStream(u)?.use { it.write(store.exportJson().toByteArray()) }; toast("تم التصدير") }
            if (rq == 12) { val ins = contentResolver.openInputStream(u); if (ins == null) toast("تعذر فتح الملف") else { val t = ins.bufferedReader().use { it.readText() }; try { store.importJson(t); toast("تم الاستيراد") } catch (_: Throwable) { toast("ملف النسخة الاحتياطية غير صالح") } }; showSettings() }
        } catch (e: Throwable) { toast("فشل: " + e.javaClass.simpleName) }
    }

    // ---------------- Onboarding ----------------
    private fun showOnboarding() {
        screen = "onboarding"
        val (sv, col) = page()
        val skip = label("تخطي", 14f); skip.setTextColor(Color.GRAY); skip.setOnClickListener { finishOnboarding() }
        col.addView(skip, LinearLayout.LayoutParams(-2, -2).apply { gravity = Gravity.START })
        val big = label("", 70f); big.gravity = Gravity.CENTER; col.addView(big, lp(40))
        val ttl = label("", 24f, true); ttl.gravity = Gravity.CENTER; ttl.setTextColor(green); col.addView(ttl, lp(10))
        val body = label("", 17f); body.gravity = Gravity.CENTER; col.addView(body, lp(12))
        val extra = LinearLayout(this); extra.orientation = LinearLayout.VERTICAL; col.addView(extra, lp(16))
        val dots = label("", 28f); dots.gravity = Gravity.CENTER; dots.setTextColor(gold); col.addView(dots, lp(24))
        val next = btn("التالي") {}
        col.addView(next, lp(10))
        fun render() {
            extra.removeAllViews()
            dots.text = (0..3).joinToString(" ") { if (it == obPage) "●" else "○" }
            when (obPage) {
                0 -> { big.text = "⏸"; ttl.text = "وَقفَة بين شاشتك وورد القرآن"; body.text = "بعد مدة استخدام للموبايل تظهر نافذة صغيرة بصفحة واحدة من المصحف فوق أي تطبيق. اقرأ الصفحة واضغط «قرأت وردي»." }
                1 -> {
                    big.text = "⏱"; ttl.text = "اختر المدة"; body.text = "المدة هي وقت استخدام الشاشة المتراكم قبل كل ورد."
                    val r = LinearLayout(this); r.orientation = LinearLayout.HORIZONTAL
                    for ((t, m) in listOf("١٥ د" to 15, "٣٠ د" to 30, "ساعة" to 60, "ساعتين" to 120)) {
                        r.addView(btn(t, store.targetMin == m) { store.targetMin = m; render() }, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(3), 0, dp(3), 0) })
                    }
                    extra.addView(r)
                }
                2 -> {
                    big.text = "🔓"; ttl.text = "الأذونات"; body.text = "تحتاج وَقفَة هذه الأذونات لتعمل في الخلفية."
                    if (Settings.canDrawOverlays(this)) extra.addView(label("✓ الظهور فوق التطبيقات: مسموح", 15f).apply { setTextColor(green) }, lp(6))
                    else extra.addView(btn("الظهور فوق التطبيقات (مطلوب)", false) { startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))) }, lp(6))
                    if ((getSystemService(POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(packageName)) extra.addView(label("✓ استثناء البطارية: مسموح", 15f).apply { setTextColor(green) }, lp(6))
                    else extra.addView(btn("استثناء من توفير البطارية", false) { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }, lp(6))
                    extra.addView(label("فعّل أيضًا «التشغيل التلقائي» للتطبيق من إعدادات الهاتف (شاومي أو إنفينكس أو غيرها)، وبعد التعديل ارجع لوَقفَة.", 13f).apply { setTextColor(Color.GRAY); gravity = Gravity.CENTER }, lp(8))
                }
                else -> {
                    big.text = "☁"; ttl.text = "نسخة احتياطية"; body.text = "سجّل الدخول بجوجل لحفظ إعداداتك وإحصائياتك في درايف تلقائيًا. يمكنك تأجيل هذا."
                    extra.addView(btn("تسجيل الدخول بجوجل", true) { finishOnboarding(); startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Drive.authUrl(store)))) }, lp(6))
                }
            }
            next.text = if (obPage == 3) "ابدأ" else "التالي"
        }
        next.setOnClickListener { if (obPage < 3) { obPage++; render() } else finishOnboarding() }
        obRender = { render() }
        render(); setContentView(sv)
    }
    private fun finishOnboarding() { store.onboarded = true; showHome() }

    // ---------------- actions ----------------
    private fun toggleService() {
        if (store.enabled) { store.enabled = false; stopService(Intent(this, WaqfaService::class.java)) }
        else {
            if (!Settings.canDrawOverlays(this)) { Toast.makeText(this, "اسمح بالظهور فوق التطبيقات أولًا (الإعدادات ثم الأذونات)", Toast.LENGTH_LONG).show(); refresh(); return }
            store.enabled = true; startForegroundService(Intent(this, WaqfaService::class.java))
        }
        refresh()
    }

    private fun testOverlay() {
        if (!Settings.canDrawOverlays(this)) { Toast.makeText(this, "اسمح بالظهور فوق التطبيقات أولًا", Toast.LENGTH_LONG).show(); return }
        startForegroundService(Intent(this, WaqfaService::class.java).putExtra("test", true))
        if (!store.enabled) toast("تجربة فقط، التنبيه التلقائي متوقف")
    }

    private fun checkUpdate() {
        toast("جاري التحقق...")
        Thread {
            var msg: String
            try {
                val info = Updater.check()
                val cur = packageManager.getPackageInfo(packageName, 0).let { @Suppress("DEPRECATION") it.versionCode }
                if (info == null) msg = "لا توجد قناة تحديث متاحة حاليًا"
                else if (info.code <= cur) msg = "أنت على آخر إصدار"
                else if (info.url.isBlank()) msg = "يوجد إصدار أحدث لكن رابط التنزيل غير متاح بعد"
                else if (!Updater.validHash(info.sha256)) msg = "يوجد إصدار أحدث لكنه بلا بصمة تحقق، لن يُثبَّت"
                else {
                    runOnUiThread { Toast.makeText(this, "جاري تنزيل الإصدار ${info.name}", Toast.LENGTH_LONG).show() }
                    Updater.install(this, info.url, info.sha256); msg = "تم التنزيل، أكمل التثبيت"
                }
            } catch (e: Updater.Rejected) { msg = e.why
            } catch (e: Exception) { msg = "تعذر التحقق من التحديث" }
            runOnUiThread { Toast.makeText(this, msg, Toast.LENGTH_LONG).show() }
        }.start()
    }

    private var usageDialog: android.app.AlertDialog? = null

    private fun openUsageAccess() {
        try { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:$packageName"))) }
        catch (_: Throwable) { try { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) } catch (_: Throwable) {} }
    }

    /** the four-step screen for a missing (or restricted) usage-access permission */
    internal fun usageGuide() {
        if (isFinishing) return
        val box = LinearLayout(this); box.orientation = LinearLayout.VERTICAL; box.setPadding(dp(18), dp(10), dp(18), dp(6))
        box.addView(label("وَقفَة بتقرا وقت الشاشة من أندرويد نفسه، ومحتاجة الإذن ده.", 14f), lp(2))
        box.addView(label("لو الزر ظهر رمادي ومكتوب «يتحكم فيه إعداد محظور» (زي الإنفينكس):", 13f).apply { setTextColor(Color.GRAY) }, lp(10))
        for (t in listOf("١) الإعدادات ← التطبيقات ← وَقفَة.", "٢) اضغط النقط التلاتة ⋮ فوق على اليمين. لو مش ظاهرة: افتح وَقفَة وارجع تاني.", "٣) اختار «السماح بالإعدادات المقيّدة» وأكّد بالبصمة أو الرقم السري.", "٤) ارجع لـ«الوصول لبيانات الاستخدام» وشغّل المفتاح.")) box.addView(label(t, 13f), lp(6))
        box.addView(label("الإذن ده بيخلي وَقفَة تعرف وقت الشاشة الحقيقي بس، ومش بتشوف محتوى تطبيقاتك ولا رسائلك.", 12f).apply { setTextColor(Color.GRAY) }, lp(12))
        box.addView(btn("افتح صفحة وَقفَة في الإعدادات", true) {
            try { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) } catch (_: Throwable) { toast("افتح الإعدادات ← التطبيقات ← وَقفَة") }
        }, lp(6))
        box.addView(btn("فتح «الوصول لبيانات الاستخدام»", false) { openUsageAccess() }, lp(6))
        box.addView(btn("تحقّق من الإذن", false) {
            if (Background.usageGranted(this)) { toast("الإذن مفعّل ✓"); try { usageDialog?.dismiss() } catch (_: Throwable) {} }
            else toast("الإذن لسه مش مفعّل")
        }, lp(6))
        val sv = ScrollView(this); sv.addView(box)
        val d = android.app.AlertDialog.Builder(this).setTitle("محتاج إذن «بيانات الاستخدام»").setView(sv).setNegativeButton("لاحقًا", null).create()
        usageDialog = d
        try { d.show() } catch (_: Throwable) {}
    }

    private fun permRow(text: String, action: () -> Unit) { perms?.addView(btn(text, false, action), lp(6)) }

    private fun nextLabel(): String {
        val b = if (Library.nextIsBook(store)) Library.current(store) else null
        return if (b != null) "القادم: " + b.title + " · صفحة " + b.cur + " من " + b.count else if (store.qmode == "verses") "الآيات القادمة: " + Verses.label(store) else "الصفحة القادمة: " + store.page
    }

    private fun openFirst(vararg comps: Pair<String, String>) {
        for ((p, c) in comps) {
            try { startActivity(Intent().setClassName(p, c)); return } catch (_: Throwable) {}
        }
        try { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) } catch (_: Throwable) {}
    }

    private fun refresh() {
        val on = store.enabled
        val sec = (store.accMs / 1000).coerceAtLeast(0)
        val tgt = store.targetMin
        fun mmss(x: Long) = String.format(Locale.US, "%d:%02d", x / 60, x % 60)
        val age = (System.currentTimeMillis() - store.lastTick) / 1000
        val ticking = store.lastTick > 0 && age < 20
        val svc = if (!on) "متوقفة" else if (ticking) "تعمل ✓" else "مفعّلة لكن الخدمة لا تعمل"
        val err = if (store.lastErr.isNotEmpty()) "\nآخر خطأ: " + store.lastErr else ""
        val reasons = ArrayList<String>()
        if (on && !ticking) reasons.add("الخدمة متوقفة، غالبًا النظام قتلها. افتح التطبيق، وفعّل التشغيل التلقائي واستثناء البطارية")
        if (on && ticking && store.why.isNotEmpty()) reasons.add(store.why)
        if (!Settings.canDrawOverlays(this)) reasons.add("ناقص إذن الظهور فوق التطبيقات")
        if (on && store.prayerOn && !Prayer.loadedToday(store)) reasons.add("مواقيت الصلاة غير محمّلة، " + store.prayerMsg)
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) reasons.add("الإشعارات غير مسموحة")
        val hold = if (on && store.holdMsg.isNotEmpty()) "\n" + store.holdMsg else ""
        val why = if (reasons.isEmpty()) "" else "\nلماذا لم تظهر النافذة؟\n- " + reasons.joinToString("\n- ")
        fun ar(n: Long): String { val d = "٠١٢٣٤٥٦٧٨٩"; return n.toString().map { d[it - '0'] }.joinToString("") }
        fun mins(n: Long): String = when { n <= 0L -> "أقل من دقيقة"; n == 1L -> "دقيقة"; n == 2L -> "دقيقتان"; n in 3..10 -> ar(n) + " دقائق"; else -> ar(n) + " دقيقة" }
        val nowMs = System.currentTimeMillis()
        var remMs = Long.MAX_VALUE; var frac = 0.0; var modeTxt = ""; var detail = ""
        if (store.usageOn) { remMs = store.targetMin * 60000L - store.accMs; frac = store.accMs.toDouble() / (store.targetMin * 60000L); modeTxt = "حسب استخدام الهاتف"; detail = "${ar((store.accMs / 60000))} من ${ar(store.targetMin.toLong())} دقيقة استخدام" }
        if (store.periodic) { val pr = store.perDueAt() - nowMs; if (pr < remMs) { remMs = pr; frac = 1.0 - pr.toDouble() / (store.periodMin * 60000L); modeTxt = "تذكير دوري"; detail = "كل ${ar(store.periodMin.toLong())} دقيقة" } }
        val running = on && ticking
        (stDot?.background as? GradientDrawable)?.setColor(Color.parseColor(if (running) "#1EA97F" else "#B0A98F"))
        stTitle?.text = if (!on) "وَقفَة متوقفة" else if (running) "وَقفَة تعمل" else "وَقفَة لا تعمل الآن"
        stMode?.text = if (!on) "" else modeTxt
        if (!on) { stBig?.text = "—"; stSub?.text = "شغّل المفتاح في الأعلى"; frac = 0.0; stMin?.text = "" }
        else if (remMs == Long.MAX_VALUE) { stBig?.text = "—"; stSub?.text = "كل التذكيرات مطفأة من الإعدادات"; frac = 0.0; stMin?.text = "" }
        else { stBig?.text = mins((remMs + 59999) / 60000).let { if (remMs <= 0) "الآن" else it }; stSub?.text = if (remMs <= 0) "وردك جاهز" else "باقية حتى وردك القادم"; stMin?.text = detail }
        val fr = frac.coerceIn(0.0, 1.0)
        (stFill?.layoutParams as? LinearLayout.LayoutParams)?.let { it.weight = (fr * 1000).toFloat(); stFill?.layoutParams = it }
        (stRest?.layoutParams as? LinearLayout.LayoutParams)?.let { it.weight = ((1 - fr) * 1000).toFloat().coerceAtLeast(0.01f); stRest?.layoutParams = it }
        stNext?.text = nextLabel().substringAfter(": ")
        val issues = reasons + (if (hold.isNotEmpty()) listOf(store.holdMsg) else emptyList())
        if (on && issues.isNotEmpty()) { stIssue?.visibility = View.VISIBLE; stIssue?.text = "⚠ " + issues.joinToString("\n⚠ ") } else stIssue?.visibility = View.GONE
        masterSw?.let { w -> w.setOnCheckedChangeListener(null); w.isChecked = on; w.text = if (on) "مُفعّلة" else "متوقفة"; w.setOnCheckedChangeListener { _, o -> if (o != store.enabled) toggleService() } }
        toggle?.text = if (on) "إيقاف وَقفَة" else "تشغيل وَقفَة"
        if (screen != "settings") return
        presetRow?.let { pr ->
            pr.removeAllViews()
            for ((t, m) in listOf("١٥ د" to 15, "٣٠ د" to 30, "ساعة" to 60, "ساعتين" to 120)) {
                val b = btn(t, store.targetMin == m) { store.targetMin = m; refresh() }
                pr.addView(b, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(3), 0, dp(3), 0) })
            }
        }
        usageRedraw?.invoke()
        durField?.let { f -> if (!f.hasFocus()) { val t = store.targetMin.toString(); if (f.text.toString() != t) f.setText(t) } }
        pageField?.let { f -> if (!f.hasFocus()) { val t = store.page.toString(); if (f.text.toString() != t) f.setText(t) } }
        pause?.let { p -> p.setOnCheckedChangeListener(null); p.isChecked = store.pausedToday(); p.setOnCheckedChangeListener { _, o -> store.setPausedToday(o) } }
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        val sig = "" + Background.usageGranted(this) + Settings.canDrawOverlays(this) + pm.isIgnoringBatteryOptimizations(packageName) + packageManager.canRequestPackageInstalls() + (Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED)
        if (sig != permSig) {
            permSig = sig
            perms?.removeAllViews()
            fun okRow(t: String) { perms?.addView(label("✓ $t", 15f).apply { setTextColor(green) }, lp(6)) }
            if (Settings.canDrawOverlays(this)) okRow("الظهور فوق التطبيقات: مسموح") else permRow("السماح بالظهور فوق التطبيقات (مطلوب)") {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            }
            if (false) {
                if (Background.usageGranted(this)) okRow("العدّ الدقيق عبر النظام (بيانات الاستخدام): مفعّل") else {
                    perms?.addView(label("لو فعّلت «الوصول لبيانات الاستخدام» لوَقفَة، النظام نفسه يحسب وقت فتح الشاشة، فيكون العدّ دقيقًا حتى لو أوقف الهاتف الخدمة في الخلفية. وَقفَة لا تقرأ إلا أوقات تشغيل الشاشة وقفلها، ولا ترى أي تطبيق تستخدمه.\nلو ظهر أن الخيار «محظور» أو غير متاح: افتح معلومات التطبيق من إعدادات الهاتف، اضغط ⋮ ثم «السماح بالإعدادات المقيّدة»، وارجع للمحاولة.", 13f).apply { setTextColor(Color.GRAY) }, lp(8))
                    permRow("تفعيل العدّ الدقيق (الوصول لبيانات الاستخدام)") {
                        try { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:$packageName"))) } catch (_: Throwable) { try { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) } catch (_: Throwable) {} }
                    }
                }
            }
            if (pm.isIgnoringBatteryOptimizations(packageName)) okRow("استثناء توفير البطارية: مسموح") else permRow("استثناء من توفير البطارية (يُنصح به)") {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
            if (packageManager.canRequestPackageInstalls()) okRow("تثبيت التحديثات من التطبيق: مسموح") else permRow("السماح بتثبيت التحديثات من التطبيق") {
                startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
            }
            if (Build.VERSION.SDK_INT >= 33) {
                if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED) okRow("الإشعارات: مسموحة")
                else permRow("السماح بالإشعارات") { requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1) }
            }
            if (Build.VERSION.SDK_INT >= 34) {
                val nm = getSystemService(NOTIFICATION_SERVICE) as android.app.NotificationManager
                if (!nm.canUseFullScreenIntent()) permRow("السماح بالإشعارات بملء الشاشة") {
                    try { startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:$packageName"))) } catch (_: Throwable) {}
                }
            }
            val mf = (Build.MANUFACTURER + " " + Build.BRAND).lowercase()
            if (mf.contains("infinix") || mf.contains("tecno") || mf.contains("itel") || mf.contains("transsion")) {
                perms?.addView(label("جهاز إنفينكس (XOS): لازم تفعّل هذه الأشياء عشان النافذة تظهر في الخلفية: (١) التشغيل التلقائي لوَقفَة (مدير الهاتف ثم إدارة التشغيل التلقائي). (٢) إدارة تطبيقات الخلفية أو توفير الطاقة: اختر وَقفَة «بلا قيود» أو «السماح بالتشغيل في الخلفية». (٣) اقفل التطبيق في شاشة التطبيقات الأخيرة (اضغط على البطاقة مطولًا ثم القفل). (٤) تأكد من «العرض فوق التطبيقات الأخرى» و«النوافذ المنبثقة في الخلفية» و«الإشعارات بملء الشاشة» مسموحة. بعد كل تعديل اضغط رجوع وافتح وَقفَة.", 13f), lp(12))
                permRow("فتح التشغيل التلقائي (مدير الهاتف)") {
                    openFirst("com.transsion.phonemaster" to "com.cyin.himgr.autostart.AutoStartActivity",
                        "com.transsion.phonemaster" to "com.cyin.himgr.autostart.view.AutoStartActivity",
                        "com.itel.autobootmanager" to "com.itel.autobootmanager.activity.AutoBootMgrActivity",
                        "com.transsion.phonemaster" to "com.cyin.himgr.MainActivity")
                }
                permRow("فتح مدير الهاتف (البطارية وتطبيقات الخلفية)") {
                    openFirst("com.transsion.phonemaster" to "com.cyin.himgr.MainActivity",
                        "com.transsion.powersaving" to "com.transsion.powersaving.MainActivity")
                }
                permRow("فتح صفحة التطبيق (الأذونات والبطارية)") { openFirst() }
            }
            if (mf.contains("xiaomi") || mf.contains("redmi") || mf.contains("poco")) {
                perms?.addView(label("جهاز شاومي: لازم تفعّل ثلاثة أشياء عشان النافذة تظهر في الخلفية: (١) التشغيل التلقائي لوَقفَة. (٢) توفير الطاقة لوَقفَة على «بلا قيود». (٣) اقفل التطبيق في شاشة التطبيقات الأخيرة (اسحب البطاقة لأسفل أو اضغط عليها مطولًا ثم القفل).", 13f), lp(12))
                permRow("فتح صفحة التشغيل التلقائي") {
                    try { startActivity(Intent().setClassName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")) }
                    catch (_: Throwable) { try { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) } catch (_: Throwable) {} }
                }
                permRow("فتح أذونات شاومي (النوافذ المنبثقة في الخلفية، العرض على شاشة القفل)") {
                    try { startActivity(Intent("miui.intent.action.APP_PERM_EDITOR").setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity").putExtra("extra_pkgname", packageName)) }
                    catch (_: Throwable) { try { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) } catch (_: Throwable) {} }
                }
                permRow("فتح صفحة البطارية للتطبيق (اختر بلا قيود)") {
                    try { startActivity(Intent().setClassName("com.miui.powerkeeper", "com.miui.powerkeeper.ui.HiddenAppsConfigActivity").putExtra("package_name", packageName).putExtra("package_label", "وَقفَة")) }
                    catch (_: Throwable) { try { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) } catch (_: Throwable) {} }
                }
            }
        }
    }

    private val ticker = object : Runnable { override fun run() { try { refresh() } catch (_: Throwable) {}; h.postDelayed(this, 1000) } }
    override fun onResume() {
        super.onResume()
        if (store.enabled) try { startForegroundService(Intent(this, WaqfaService::class.java)) } catch (_: Exception) {}
        if (screen == "error") return
        if (screen == "onboarding") try { obRender?.invoke() } catch (_: Throwable) {}
        try { Background.accrue(this, false) } catch (_: Throwable) {}
        try { if (screen == "home") showHome() } catch (e: Throwable) { showError("خطأ في الشاشة الرئيسية", trace(e)); return }
        h.post(ticker)
    }
    override fun onPause() {
        h.removeCallbacks(ticker)
        if (screen == "mushaf") store.page = store.mushafView.coerceIn(1, 604)
        super.onPause()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (screen == "settings") { when (settingsTab) { "mushaf" -> showMushaf(); "books" -> showBooks(); else -> showHome() }; return }
        if (screen == "mushaf") { leaveMushaf(); showHome(); return }
        if (screen == "marks") { showMushaf(); return }
        if (screen == "reader") { showBooks(); return }
        if (screen == "books") { showHome(); return }
        if (screen == "onboarding") { finishOnboarding(); return }
        val now = System.currentTimeMillis()
        if (now - backAt < 2000) finish() else { backAt = now; toast("اضغط مرة أخرى للخروج") }
    }
}
