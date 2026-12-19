package com.madboly.waqfa

import android.app.*
import android.app.Notification
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.app.KeyguardManager
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.ScrollView
import android.widget.LinearLayout
import android.widget.TextView

class WaqfaService : Service() {
    private val h = Handler(Looper.getMainLooper())
    private lateinit var store: Store
    private var last = 0L
    private var overlay: View? = null
    private var bubble: View? = null
    private var bigView: View? = null
    private var testMode = false
    private var lastWhy = "?"
    /** the window params of the big window, kept so a resize can move it */
    private var winLp: WindowManager.LayoutParams? = null
    /** the resizable box inside the window (card + grip), kept so a resize can change it */
    private var holderView: FrameLayout? = null
    /** recomputes the counter circle to whatever space is left */
    private var fitCircle: () -> Unit = {}
    private val tick = object : Runnable {
        override fun run() {
            try { step() } catch (e: Throwable) { store.lastErr = "tick: " + e.javaClass.simpleName + " " + (e.message ?: "") }
            h.postDelayed(this, 5000)
        }
        fun step() {
            val now = System.currentTimeMillis()
            store.lastTick = now
            val d = (now - last).coerceIn(0L, 15000L)
            last = now
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            val km = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
            val active = pm.isInteractive && !km.isKeyguardLocked
            Prayer.ensure(store)
            val hold = if (Library.nextIsBook(store) && !store.booksPrayer) null else Prayer.blockedUntil(store)
            store.holdMsg = if (hold != null) "مؤجّل لوقت الصلاة حتى $hold" else ""
            if (store.overlayUp && overlay == null && bubble == null) { store.overlayUp = false; Log.i(this@WaqfaService, "cleared stuck window flag") }
            Background.accrue(this@WaqfaService, false)
            val smart = Wird.smartHold(this@WaqfaService, store)
            val call = inCall()
            val canDraw = Settings.canDrawOverlays(this@WaqfaService)
            val ready = (store.usageOn && store.accMs >= store.targetMin * 60000L) || (store.periodic && System.currentTimeMillis() >= store.perDueAt())
            store.why = when {
                !active -> "الشاشة مقفلة، العدّاد واقف"
                overlay != null || bubble != null -> "النافذة ظاهرة الآن"
                !canDraw -> "ناقص إذن الظهور فوق التطبيقات (فعّله من الإعدادات)"
                !ready -> ""
                hold != null -> "مؤجّل لوقت الصلاة حتى $hold"
                smart != null -> smart
                store.pausedToday() -> "موقوف لباقي اليوم (من الإعدادات)"
                call -> "مؤجّل: النظام في وضع مكالمة أو رنين"
                else -> ""
            }
            if (store.why != lastWhy) { lastWhy = store.why; Log.i(this@WaqfaService, "state: " + (if (lastWhy.isEmpty()) "ok" else lastWhy) + " acc=" + (store.accMs / 1000) + "s") }
            if (active) {
                if (overlay == null && hold == null && smart == null && ready && !store.pausedToday() && !call) {
                    if (canDraw) showOverlay() else notifyFallback()
                }
            }
            autoBackup(now)
        }
    }

    private fun autoBackup(now: Long) {
        if (!store.autoBackup || store.refreshToken.isEmpty() || now - store.lastBackup < 24 * 3600 * 1000L) return
        if (now - store.lastBackupTry < 3600 * 1000L) return
        store.lastBackupTry = now
        Thread { Background.backupOnce(store) }.start()
    }

    private val screenRx = object : android.content.BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) { Background.accrue(c, true) }
    }

    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        store = Store(this)
        store.overlayUp = false
        Log.i(this, "service created")
        try { registerReceiver(screenRx, android.content.IntentFilter().apply { addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_USER_PRESENT) }) } catch (_: Throwable) {}
        val ch = NotificationChannel("waqfa2", "وَقفَة", NotificationManager.IMPORTANCE_LOW)
        (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(ch)
    }

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(this, "waqfa2")
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("وَقفَة تعمل").setContentText("تعدّ وقت الشاشة لورد اليوم")
            .setContentIntent(open).setOngoing(true).build()
        try { startForeground(1, n) } catch (e: Throwable) { store.lastErr = "fgs: " + e.javaClass.simpleName; stopSelf(); return START_NOT_STICKY }
        try { Background.scheduleAll(this) } catch (e: Throwable) { store.lastErr = "sched: " + e.javaClass.simpleName }
        if (i?.getBooleanExtra("test", false) == true) { if (overlay == null) { testMode = true; showOverlay() } }
        Log.i(this, "service started cmd")
        last = System.currentTimeMillis()
        h.removeCallbacks(tick); h.post(tick)
        return START_STICKY
    }

    private fun notifyFallback() {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel("waqfa_alert", "تنبيه الورد", NotificationManager.IMPORTANCE_HIGH))
        val open = PendingIntent.getActivity(this, 1, Intent(this, MainActivity::class.java).putExtra("reader", true), PendingIntent.FLAG_IMMUTABLE)
        nm.notify(2, Notification.Builder(this, "waqfa_alert").setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("وقت وردك").setContentText("اضغط لقراءة ورد اليوم (وللنافذة فوق التطبيقات اسمح بالظهور من الإعدادات)").setContentIntent(open).setAutoCancel(true).build())
        store.lastErr = "overlay permission missing"
        store.accMs = Wird.laterAcc(store)
    }

    private fun inCall(): Boolean {
        val m = (getSystemService(AUDIO_SERVICE) as AudioManager).mode
        return m == AudioManager.MODE_IN_CALL || m == AudioManager.MODE_IN_COMMUNICATION || m == AudioManager.MODE_RINGTONE
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun dpf(v: Float) = v * resources.displayMetrics.density

    // ---------- window size: his dragged size if he ever dragged one, otherwise the old default ----------

    private val minW = 260   // dp
    private val minH = 360   // dp
    private val edge = 16    // dp, the gap around the card
    private val vgap = 46    // dp, the gap above and below the card

    private fun screenPx(): Point = try {
        val d = Point()
        @Suppress("DEPRECATION") (getSystemService(WINDOW_SERVICE) as WindowManager).defaultDisplay.getRealSize(d)
        d
    } catch (_: Throwable) { Point(resources.displayMetrics.widthPixels, resources.displayMetrics.heightPixels) }

    /** the biggest the card may get on this screen */
    private fun maxCard(): Point {
        val s = screenPx()
        return Point((s.x - dp(2 * edge)).coerceAtLeast(dp(minW)), (s.y - dp(2 * vgap)).coerceAtLeast(dp(minH)))
    }

    /**
     * The card size: what he dragged it to last time (kept in dp), otherwise the default.
     * The dhikr card needs room for the counter, so its default is at least the size that shows
     * the whole thing instead of half a screen that used to cut the button off.
     */
    private fun cardSize(dhikr: Boolean = false): Point {
        val s = screenPx(); val max = maxCard()
        val defW = s.x - dp(2 * edge)
        val full = s.y - dp(2 * vgap)
        val half = s.y / 2 - dp(2 * vgap)
        val defH = if (!store.halfScreen) full else if (dhikr) Math.min(full, Math.max(half, dp(480))) else half
        val w = if (store.overlayW > 0) dp(store.overlayW) else defW
        val h = if (store.overlayH > 0) dp(store.overlayH) else defH
        return Point(w.coerceIn(dp(minW), max.x), h.coerceIn(dp(minH), max.y))
    }

    private fun windowHeightFor(cardH: Int): Int =
        if (!store.halfScreen) -1 else Math.min(screenPx().y, cardH + dp(2 * vgap))

    private fun overlayFlags(): Int =
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON

    private fun overlayParams(cardH: Int): WindowManager.LayoutParams {
        val lp = WindowManager.LayoutParams(-1, windowHeightFor(cardH), WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, overlayFlags(), PixelFormat.TRANSLUCENT)
        lp.gravity = Gravity.TOP
        if (Build.VERSION.SDK_INT >= 31 && !store.halfScreen) { try { lp.flags = lp.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND; lp.blurBehindRadius = 40 } catch (_: Throwable) {} }
        return lp
    }

    /** the dark backdrop: only in full-screen mode, where it also dims the app behind */
    private fun rootView(): FrameLayout {
        val root = FrameLayout(this)
        root.setBackgroundColor(if (store.halfScreen) Color.TRANSPARENT else Color.argb(if (Build.VERSION.SDK_INT >= 31) 60 else 150, 0, 0, 0))
        root.layoutDirection = View.LAYOUT_DIRECTION_RTL
        return root
    }

    private fun glass(fill1: String, fill2: String, stroke: String, r: Int) =
        GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(Color.parseColor(fill1), Color.parseColor(fill2))).apply {
            cornerRadius = dp(r).toFloat(); setStroke(dp(1), Color.parseColor(stroke))
        }

    private fun glassCard(): LinearLayout {
        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.background = glass("#D9356B5E", "#D91B3F39", "#99FFFFFF", 34)
        card.clipToOutline = true
        card.elevation = dp(12).toFloat()
        return card
    }

    /** title + subtitle, with the minimise button on the far side */
    private fun header(title: String, sub: String?, onMin: () -> Unit): LinearLayout {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(dp(16), dp(14), dp(16), dp(4))
        val col = LinearLayout(this); col.orientation = LinearLayout.VERTICAL
        val ht = TextView(this); ht.text = title; ht.setTextColor(Color.WHITE); ht.textSize = 19f; ht.typeface = android.graphics.Typeface.DEFAULT_BOLD
        ht.maxLines = 1; ht.ellipsize = android.text.TextUtils.TruncateAt.END
        col.addView(ht, LinearLayout.LayoutParams(-1, -2))
        if (sub != null && sub.isNotEmpty()) {
            val hs = TextView(this); hs.text = sub; hs.setTextColor(Color.argb(210, 255, 255, 255)); hs.textSize = 13f
            hs.maxLines = 1; hs.ellipsize = android.text.TextUtils.TruncateAt.END
            hs.setPadding(0, dp(2), 0, 0)
            col.addView(hs, LinearLayout.LayoutParams(-1, -2))
        }
        row.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
        val mn = FrameLayout(this)
        mn.background = GradientDrawable().apply { setColor(Color.parseColor("#38FFFFFF")); shape = GradientDrawable.OVAL; setStroke(dp(1), Color.parseColor("#80FFFFFF")) }
        for (k in 0..1) mn.addView(View(this).apply { background = GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = dp(2).toFloat() } },
            FrameLayout.LayoutParams(dp(3), dp(12)).apply { gravity = Gravity.CENTER; leftMargin = if (k == 0) -dp(4) else dp(4) })
        mn.contentDescription = "تصغير"
        mn.setOnClickListener { onMin() }
        row.addView(mn, LinearLayout.LayoutParams(dp(34), dp(34)).apply { setMargins(dp(10), 0, 0, 0) })
        return row
    }

    /**
     * Wraps the card in a resizable box with a grip in the corner. Dragging the grip changes the
     * width and height; the size is saved when the finger lifts and comes back next time.
     */
    private fun host(root: FrameLayout, card: LinearLayout, wm: WindowManager, dhikr: Boolean) {
        val sz = cardSize(dhikr)
        val box = FrameLayout(this)
        box.addView(card, FrameLayout.LayoutParams(-1, -1))
        val grip = GripView(this)
        grip.contentDescription = "تغيير حجم النافذة"
        box.addView(grip, FrameLayout.LayoutParams(dp(46), dp(46)).apply { gravity = Gravity.BOTTOM or Gravity.END; setMargins(0, 0, dp(2), dp(2)) })
        root.addView(box, FrameLayout.LayoutParams(sz.x, sz.y).apply { gravity = Gravity.CENTER })
        holderView = box
        // in a right-to-left layout END is the left side: dragging left makes the card wider
        var sw = 0; var sh = 0; var sx = 0f; var sy = 0f; var dragging = false
        grip.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { sx = e.rawX; sy = e.rawY; sw = box.width; sh = box.height; dragging = false; true }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - sx; val dy = e.rawY - sy
                    if (!dragging && (Math.abs(dx) > dpf(4f) || Math.abs(dy) > dpf(4f))) dragging = true
                    if (dragging) {
                        val max = maxCard()
                        val w = (sw - 2 * dx).toInt().coerceIn(dp(minW), max.x)
                        val hh = (sh + dy).toInt().coerceIn(dp(minH), max.y)
                        box.layoutParams = FrameLayout.LayoutParams(w, hh).apply { gravity = Gravity.CENTER }
                        val lp = winLp
                        if (lp != null) {
                            if (store.halfScreen) lp.height = windowHeightFor(hh)
                            try { wm.updateViewLayout(root, lp) } catch (_: Exception) {}
                        }
                        fitCircle()
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (dragging) {
                        val density = resources.displayMetrics.density
                        store.overlayW = Math.round(box.width / density)
                        store.overlayH = Math.round(box.height / density)
                        Log.i(this, "window resized to " + store.overlayW + "x" + store.overlayH + "dp")
                    }
                }
            }
            true
        }
    }

    private var gateRun: Runnable? = null

    private fun showOverlay() {
        if (!Settings.canDrawOverlays(this)) { store.lastErr = "overlay permission missing"; return }
        if (store.afterMode == "dhikr") { showDhikrOverlay(); return }
        showPageOverlay()
    }

    private fun showPageOverlay() {
        if (!Settings.canDrawOverlays(this)) { store.lastErr = "overlay permission missing"; return }
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val book = if (Library.nextIsBook(store)) Library.current(store) else null
        val page = if (book != null) book.cur else store.page
        val root = rootView()
        val card = glassCard()
        val vres = if (book == null && store.qmode == "verses") Verses.view(this, store) else null
        val sub = if (vres != null) vres.second else if (book != null) book.title + "  ·  صفحة $page من " + book.count else "صفحة $page" + Wird.surahName(page).let { if (it.isEmpty()) "" else "  ·  $it" }
        card.addView(header("وردك الآن", sub) { minimize(page) }, LinearLayout.LayoutParams(-1, -2))
        val panel = FrameLayout(this)
        panel.background = GradientDrawable().apply { setColor(Color.parseColor("#FBF7EC")); cornerRadius = dp(22).toFloat() }
        panel.clipToOutline = true; panel.elevation = dp(4).toFloat()
        val img = ImageView(this)
        img.scaleType = ImageView.ScaleType.FIT_CENTER
        img.setPadding(dp(6), dp(6), dp(6), dp(6))
        if (vres != null) {
            panel.addView(vres.first, FrameLayout.LayoutParams(-1, -1))
        } else if (book != null && book.type != "pdf") {
            val tv = TextView(this); tv.text = "..."; Library.async({ Library.textPage(this, book, page) }) { r -> tv.text = r ?: "" }; tv.textSize = 18f; tv.setTextColor(Color.parseColor("#222222"))
            tv.setLineSpacing(0f, 1.25f); tv.setPadding(dp(18), dp(14), dp(18), dp(14)); tv.textDirection = View.TEXT_DIRECTION_FIRST_STRONG
            val sc = ScrollView(this); sc.addView(tv)
            panel.addView(sc, FrameLayout.LayoutParams(-1, -1))
        } else {
            try {
                if (book != null) {
                    Library.async({ Library.pdfPage(this, book, page, resources.displayMetrics.widthPixels) }) { bmp -> if (bmp == null) store.lastErr = "pdf page failed: $page" else img.setImageBitmap(bmp) }
                } else {
                    val name = String.format(java.util.Locale.US, "pages/p%03d.webp", page)
                    val bmp = assets.open(name).use { BitmapFactory.decodeStream(it) }
                    if (bmp == null) store.lastErr = "page decode failed: $page" else img.setImageBitmap(bmp)
                }
            } catch (e: Throwable) { store.lastErr = "page: " + e.javaClass.simpleName + " " + (e.message ?: "") }
            panel.addView(img, FrameLayout.LayoutParams(-1, -1))
        }
        card.addView(panel, LinearLayout.LayoutParams(-1, 0, 1f).apply { setMargins(dp(16), dp(8), dp(16), dp(8)) })
        // the buttons stay pinned under the panel: they never scroll out of the window
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.setPadding(dp(16), dp(4), dp(16), dp(4))
        val done = Button(this); done.text = "قرأت وردي"; done.isAllCaps = false; done.typeface = android.graphics.Typeface.DEFAULT_BOLD; done.textSize = 17f
        done.setTextColor(Color.WHITE)
        done.background = glass("#D93CDCAA", "#E60F785F", "#8CFFFFFF", 27)
        val later = Button(this); later.text = "لاحقًا"; later.isAllCaps = false; later.typeface = android.graphics.Typeface.DEFAULT_BOLD; later.textSize = 16f
        later.setTextColor(Color.WHITE)
        later.background = glass("#2EFFFFFF", "#2EFFFFFF", "#73FFFFFF", 27)
        row.addView(done, LinearLayout.LayoutParams(0, dp(54), 2f).apply { setMargins(dp(6), 0, dp(6), 0) })
        row.addView(later, LinearLayout.LayoutParams(0, dp(54), 1f).apply { setMargins(dp(6), 0, dp(6), 0) })
        card.addView(row, LinearLayout.LayoutParams(-1, -2))
        val stop = TextView(this); stop.text = "إيقاف لليوم"; stop.textSize = 13f; stop.gravity = Gravity.CENTER
        stop.setTextColor(Color.argb(190, 255, 255, 255)); stop.setPadding(dp(44), dp(2), dp(44), dp(12))
        stop.setOnClickListener { store.setPausedToday(true); hideOverlay() }
        card.addView(stop, LinearLayout.LayoutParams(-1, -2))
        done.setOnClickListener {
            Log.i(this, "done pressed"); if (!testMode) Wird.applyDone(store, book, page); hideOverlay()
        }
        later.setOnClickListener {
            Log.i(this, "later pressed"); if (!testMode) Wird.applyLater(store); hideOverlay()
        }
        if (store.pageGateSec > 0) {
            done.isEnabled = false; done.alpha = 0f
            val g = Runnable { done.isEnabled = true; done.animate().alpha(1f).setDuration(200).start() }
            gateRun = g
            h.postDelayed(g, store.pageGateSec * 1000L)
        }
        val sz = cardSize()
        val lp = overlayParams(sz.y)
        host(root, card, wm, false)
        fitCircle = {}
        winLp = lp
        bigView = root
        try { wm.addView(root, lp); overlay = root; store.overlayUp = true; store.lastErr = ""; Wird.markShown(store); Log.i(this, "window shown, page $page"); h.removeCallbacks(autoClose); h.postDelayed(autoClose, 10 * 60 * 1000L); checkVisible(root) } catch (e: Throwable) { overlay = null; store.lastErr = "overlay: " + e.javaClass.simpleName + " " + (e.message ?: ""); Log.i(this, "window FAILED: " + store.lastErr); alertNote(page); store.accMs = Wird.laterAcc(store) }
    }

    private val DHIKRS = arrayOf("سبحان الله وبحمده", "سبحان الله", "الحمد لله", "الله أكبر", "لا إله إلا الله", "أستغفر الله", "لا حول ولا قوة إلا بالله")

    /** counter mode: the dhikr counter IS the window that appears when the app time limit is reached */
    private fun showDhikrOverlay() {
        if (!Settings.canDrawOverlays(this)) { store.lastErr = "overlay permission missing"; return }
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        if (store.dhikrCount >= store.dhikrTarget) store.dhikrCount = 0
        val root = rootView()
        val card = glassCard()
        card.addView(header("وقتك خلص · ذكر", "دوس على الدايرة لكل تسبيحة") { minimize(store.page) }, LinearLayout.LayoutParams(-1, -2))
        // everything above the buttons scrolls: a long dhikr never pushes the buttons out of the window
        val scroll = ScrollView(this)
        scroll.overScrollMode = View.OVER_SCROLL_NEVER
        scroll.isFillViewport = true
        scroll.isVerticalScrollBarEnabled = false
        val body = LinearLayout(this); body.orientation = LinearLayout.VERTICAL; body.gravity = Gravity.CENTER_VERTICAL
        val dhikr = TextView(this); dhikr.text = store.dhikrText; dhikr.setTextColor(Color.parseColor("#FFF8E7")); dhikr.textSize = 26f
        dhikr.gravity = Gravity.CENTER; dhikr.setPadding(dp(16), dp(10), dp(16), dp(8)); dhikr.textDirection = View.TEXT_DIRECTION_FIRST_STRONG
        body.addView(dhikr, LinearLayout.LayoutParams(-1, -2))
        val cnt = TextView(this); val of = TextView(this)
        cnt.setTextColor(Color.WHITE); cnt.textSize = 46f; cnt.typeface = android.graphics.Typeface.DEFAULT_BOLD; cnt.gravity = Gravity.CENTER
        of.setTextColor(Color.argb(225, 255, 255, 255)); of.textSize = 14f; of.gravity = Gravity.CENTER
        fun drawCnt() { cnt.text = store.dhikrCount.toString(); of.text = "من " + store.dhikrTarget }
        val circle = FrameLayout(this)
        circle.background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(Color.parseColor("#8C22B884"), Color.parseColor("#40128A63"))).apply { shape = GradientDrawable.OVAL; setStroke(dp(2), Color.parseColor("#B3FFFFFF")) }
        val inner = LinearLayout(this); inner.orientation = LinearLayout.VERTICAL; inner.gravity = Gravity.CENTER
        inner.addView(cnt, LinearLayout.LayoutParams(-1, -2)); inner.addView(of, LinearLayout.LayoutParams(-1, -2))
        circle.addView(inner, FrameLayout.LayoutParams(-1, -1).apply { gravity = Gravity.CENTER })
        body.addView(circle, LinearLayout.LayoutParams(dp(210), dp(210)).apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = dp(4); bottomMargin = dp(10) })
        scroll.addView(body, FrameLayout.LayoutParams(-1, -2))
        card.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        // the circle takes whatever height is left after the dhikr text, and grows back when he enlarges the window
        fitCircle = {
            scroll.post {
                try {
                    val room = scroll.height - dhikr.height - dp(36)
                    val wide = scroll.width - dp(28)
                    val s = Math.min(room, wide).coerceIn(dp(84), dp(240))
                    val lp = circle.layoutParams as LinearLayout.LayoutParams
                    if (lp.width != s) { lp.width = s; lp.height = s; circle.layoutParams = lp }
                } catch (_: Throwable) {}
            }
        }
        // re-fit after every real layout pass, so a resized window always gets a circle that fits it
        scroll.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> fitCircle() }
        val done = Button(this); done.text = "خلّصت الذكر"; done.isAllCaps = false; done.typeface = android.graphics.Typeface.DEFAULT_BOLD; done.textSize = 17f
        done.setTextColor(Color.WHITE); done.background = glass("#D93CDCAA", "#E60F785F", "#8CFFFFFF", 27)
        val next = Button(this); next.text = "ذكر تاني"; next.isAllCaps = false; next.textSize = 15f; next.setTextColor(Color.WHITE)
        next.background = glass("#2EFFFFFF", "#2EFFFFFF", "#73FFFFFF", 27)
        val later = Button(this); later.text = "لاحقًا"; later.isAllCaps = false; later.typeface = android.graphics.Typeface.DEFAULT_BOLD; later.textSize = 16f
        later.setTextColor(Color.WHITE); later.background = glass("#2EFFFFFF", "#2EFFFFFF", "#73FFFFFF", 27)
        // pinned under the scroll area
        val footer = LinearLayout(this); footer.orientation = LinearLayout.VERTICAL
        val row1 = LinearLayout(this); row1.orientation = LinearLayout.HORIZONTAL; row1.setPadding(dp(16), dp(2), dp(16), dp(4))
        row1.addView(done, LinearLayout.LayoutParams(-1, dp(52)))
        val row2 = LinearLayout(this); row2.orientation = LinearLayout.HORIZONTAL; row2.setPadding(dp(16), 0, dp(16), dp(4))
        row2.addView(next, LinearLayout.LayoutParams(0, dp(48), 1f).apply { setMargins(dp(6), 0, dp(6), 0) })
        row2.addView(later, LinearLayout.LayoutParams(0, dp(48), 1f).apply { setMargins(dp(6), 0, dp(6), 0) })
        footer.addView(row1, LinearLayout.LayoutParams(-1, -2)); footer.addView(row2, LinearLayout.LayoutParams(-1, -2))
        val stop = TextView(this); stop.text = "إيقاف لليوم"; stop.textSize = 13f; stop.gravity = Gravity.CENTER
        stop.setTextColor(Color.argb(190, 255, 255, 255)); stop.setPadding(dp(44), dp(2), dp(44), dp(12))
        stop.setOnClickListener { store.setPausedToday(true); hideOverlay() }
        footer.addView(stop, LinearLayout.LayoutParams(-1, -2))
        card.addView(footer, LinearLayout.LayoutParams(-1, -2))
        fun refreshDone() {
            val ok = store.dhikrCount >= store.dhikrTarget
            done.isEnabled = ok
            done.alpha = if (ok) 1f else 0.45f
        }
        drawCnt(); refreshDone()
        circle.setOnClickListener {
            if (store.dhikrCount < store.dhikrTarget) store.dhikrCount = store.dhikrCount + 1
            drawCnt(); refreshDone()
        }
        next.setOnClickListener {
            val i = DHIKRS.indexOf(store.dhikrText)
            store.dhikrText = DHIKRS[(i + 1 + DHIKRS.size) % DHIKRS.size]
            dhikr.text = store.dhikrText; store.dhikrCount = 0; drawCnt(); refreshDone(); fitCircle()
        }
        done.setOnClickListener {
            Log.i(this, "dhikr done pressed"); if (!testMode) Wird.applyDhikr(store); hideOverlay()
        }
        later.setOnClickListener {
            Log.i(this, "later pressed"); if (!testMode) Wird.applyLater(store); hideOverlay()
        }
        val sz = cardSize(true)
        val lp = overlayParams(sz.y)
        host(root, card, wm, true)
        winLp = lp
        bigView = root
        try { wm.addView(root, lp); overlay = root; store.overlayUp = true; store.lastErr = ""; Wird.markShown(store); Log.i(this, "dhikr window shown, target " + store.dhikrTarget); h.removeCallbacks(autoClose); h.postDelayed(autoClose, 10 * 60 * 1000L); checkVisible(root); fitCircle() } catch (e: Throwable) { overlay = null; store.lastErr = "dhikr overlay: " + e.javaClass.simpleName + " " + (e.message ?: ""); Log.i(this, "dhikr window FAILED: " + store.lastErr); store.accMs = Wird.laterAcc(store) }
    }

    private fun alertNote(page: Int) {
        try {
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(NotificationChannel("waqfa_alert2", "تنبيه الورد", NotificationManager.IMPORTANCE_HIGH))
            val open = PendingIntent.getActivity(this, 2, Intent(this, MainActivity::class.java).putExtra("reader", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
            nm.notify(3, Notification.Builder(this, "waqfa_alert2").setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("وقت وردك").setContentText("اضغط لقراءة ورد اليوم").setContentIntent(open)
                .setFullScreenIntent(open, true).setCategory(Notification.CATEGORY_ALARM).setAutoCancel(true).build())
            Log.i(this, "alert notification posted")
        } catch (e: Throwable) { Log.i(this, "alert notification FAILED: " + e.javaClass.simpleName) }
    }

    private fun checkVisible(v: View) {
        h.postDelayed({
            try {
                val ok = v.isAttachedToWindow && v.isShown && v.windowVisibility == View.VISIBLE
                Log.i(this, "window check after 2s: attached=" + v.isAttachedToWindow + " shown=" + v.isShown + " winVis=" + v.windowVisibility + " size=" + v.width + "x" + v.height)
                if (!ok && overlay != null) {
                    hideOverlay()
                    store.accMs = Wird.laterAcc(store)
                    alertNote(store.page)
                    try { startActivity(Intent(this, MainActivity::class.java).putExtra("reader", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); Log.i(this, "fallback: opened in-app reader") }
                    catch (e: Throwable) { Log.i(this, "fallback activity FAILED: " + e.javaClass.simpleName) }
                }
            } catch (_: Throwable) {}
        }, 2000)
    }

    private var target: View? = null

    private fun removeTarget() { target?.let { try { (getSystemService(WINDOW_SERVICE) as WindowManager).removeView(it) } catch (_: Exception) {} }; target = null }

    private fun minimize(page: Int) {
        h.removeCallbacks(autoClose); h.postDelayed(autoClose, 10 * 60 * 1000L)
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val big = bigView ?: return
        try { wm.removeView(big) } catch (_: Exception) {}
        val sz = dp(58); val edge = dp(14)
        val dm = resources.displayMetrics; val sw = dm.widthPixels; val sh = dm.heightPixels
        val t = FrameLayout(this)
        t.background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(Color.parseColor("#F2358B76"), Color.parseColor("#F2155046"))).apply { shape = GradientDrawable.OVAL; setStroke(dp(2), Color.parseColor("#B3FFFFFF")) }
        t.elevation = dp(10).toFloat()
        for (k in 0..1) t.addView(View(this).apply { background = GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = dp(2).toFloat() } }, FrameLayout.LayoutParams(dp(5), dp(20)).apply { gravity = Gravity.CENTER; leftMargin = if (k == 0) -dp(6) else dp(6) })
        val lp = WindowManager.LayoutParams(sz, sz, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT)
        lp.gravity = Gravity.TOP or Gravity.START; lp.x = sw - sz + edge; lp.y = dp(220)
        var sx = 0f; var sy = 0f; var ox = 0; var oy = 0; var moved = false
        val tsz = dp(68)
        fun showTarget() {
            if (target != null) return
            val g = FrameLayout(this)
            g.background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.parseColor("#59FFFFFF")); setStroke(dp(2), Color.parseColor("#99FFFFFF")) }
            for (r in intArrayOf(45, -45)) g.addView(View(this).apply { rotation = r.toFloat(); background = GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = dp(2).toFloat() } }, FrameLayout.LayoutParams(dp(26), dp(4)).apply { gravity = Gravity.CENTER })
            val tl = WindowManager.LayoutParams(tsz, tsz, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT)
            tl.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL; tl.y = dp(70)
            try { wm.addView(g, tl); target = g } catch (_: Throwable) {}
        }
        fun near(): Boolean {
            val cx = lp.x + sz / 2f; val cy = lp.y + sz / 2f
            val tx = sw / 2f; val ty = sh - dp(70) - tsz / 2f
            return Math.hypot((cx - tx).toDouble(), (cy - ty).toDouble()) < dp(95)
        }
        t.setOnTouchListener { v, e ->
            when (e.action) {
                android.view.MotionEvent.ACTION_DOWN -> { sx = e.rawX; sy = e.rawY; ox = lp.x; oy = lp.y; moved = false }
                android.view.MotionEvent.ACTION_MOVE -> {
                    if (Math.abs(e.rawX - sx) > dp(6) || Math.abs(e.rawY - sy) > dp(6)) { if (!moved) showTarget(); moved = true }
                    if (moved) {
                        lp.x = ox + (e.rawX - sx).toInt(); lp.y = oy + (e.rawY - sy).toInt(); try { wm.updateViewLayout(v, lp) } catch (_: Exception) {}
                        val n = near(); v.scaleX = if (n) 1.2f else 1f; v.scaleY = v.scaleX
                        target?.let { it.scaleX = if (n) 1.25f else 1f; it.scaleY = it.scaleX; (it.background as? GradientDrawable)?.setColor(Color.parseColor(if (n) "#8CFF5A5A" else "#59FFFFFF")) }
                    }
                }
                android.view.MotionEvent.ACTION_UP -> {
                    if (!moved) restore()
                    else if (near()) { removeTarget(); if (!testMode) Wird.applyLater(store); hideOverlay() }
                    else {
                        removeTarget(); v.scaleX = 1f; v.scaleY = 1f
                        lp.x = if (lp.x + sz / 2 < sw / 2) -edge else sw - sz + edge
                        lp.y = lp.y.coerceIn(dp(40), sh - sz - dp(40))
                        try { wm.updateViewLayout(v, lp) } catch (_: Exception) {}
                    }
                }
            }
            true
        }
        try { wm.addView(t, lp); bubble = t } catch (e: Throwable) { store.lastErr = "bubble: " + e.javaClass.simpleName; try { wm.addView(big, overlayParams(cardSize(store.afterMode == "dhikr").y)) } catch (_: Exception) {} }
    }

    private fun restore() {
        h.removeCallbacks(autoClose); h.postDelayed(autoClose, 10 * 60 * 1000L)
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        removeTarget()
        bubble?.let { try { wm.removeView(it) } catch (_: Exception) {} }; bubble = null
        val big = bigView ?: return
        val lp = overlayParams(cardSize(store.afterMode == "dhikr").y)
        try { wm.addView(big, lp); winLp = lp; fitCircle() } catch (e: Throwable) { store.lastErr = "restore: " + e.javaClass.simpleName }
    }

    private val autoClose = Runnable { if (overlay != null) { Log.i(this, "window auto-closed after 10 min"); if (!testMode) Wird.applyLater(store); hideOverlay() } }

    private fun hideOverlay() {
        h.removeCallbacks(autoClose)
        gateRun?.let { h.removeCallbacks(it) }; gateRun = null
        removeTarget()
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        bubble?.let { try { wm.removeView(it) } catch (_: Exception) {} }; bubble = null
        bigView?.let { try { wm.removeView(it) } catch (_: Exception) {} }; bigView = null
        overlay = null; testMode = false; store.overlayUp = false
        holderView = null; winLp = null; fitCircle = {}
        try { (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).cancel(3) } catch (_: Throwable) {}
        Background.accrue(this, false)
    }

    override fun onTaskRemoved(rootIntent: Intent?) { Background.scheduleWatchdog(this); super.onTaskRemoved(rootIntent) }

    override fun onDestroy() {
        Log.i(this, "service destroyed"); h.removeCallbacks(tick); try { unregisterReceiver(screenRx) } catch (_: Throwable) {}; hideOverlay(); super.onDestroy()
    }

    /** the corner grip he drags to change the window size */
    private class GripView(c: Context) : View(c) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(135, 255, 255, 255)
            strokeWidth = dpf(2f)
            strokeCap = Paint.Cap.ROUND
        }
        private fun dpf(v: Float) = v * resources.displayMetrics.density
        override fun onDraw(canvas: Canvas) {
            val a = dpf(9f); val step = dpf(8f); val len = dpf(10f)
            val rtl = layoutDirection == View.LAYOUT_DIRECTION_RTL
            for (i in 0 until 3) {
                val x = a + i * step
                val y = height - a
                if (rtl) canvas.drawLine(width - x, y, width - x - len, y - len, p)
                else canvas.drawLine(x, y, x + len, y - len, p)
            }
        }
    }
}
