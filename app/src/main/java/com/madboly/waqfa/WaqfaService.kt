package com.madboly.waqfa

import android.app.*
import android.app.Notification
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.PixelFormat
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

    /** window height: the top half of the screen by default, or the whole screen */
    private fun winH(): Int = if (!store.halfScreen) -1 else try {
        val d = android.graphics.Point(); @Suppress("DEPRECATION") (getSystemService(WINDOW_SERVICE) as WindowManager).defaultDisplay.getRealSize(d); d.y / 2
    } catch (_: Throwable) { -1 }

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
        val root = FrameLayout(this)
        root.setBackgroundColor(if (store.halfScreen) Color.TRANSPARENT else Color.argb(if (Build.VERSION.SDK_INT >= 31) 60 else 150, 0, 0, 0))
        root.layoutDirection = View.LAYOUT_DIRECTION_RTL
        fun glass(fill1: String, fill2: String, stroke: String, r: Int) = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(Color.parseColor(fill1), Color.parseColor(fill2))).apply { cornerRadius = dp(r).toFloat(); setStroke(dp(1), Color.parseColor(stroke)) }
        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.background = glass("#D9356B5E", "#D91B3F39", "#99FFFFFF", 34)
        card.clipToOutline = true
        card.elevation = dp(12).toFloat()
        val hd = LinearLayout(this); hd.orientation = LinearLayout.VERTICAL; hd.setPadding(dp(22), dp(18), dp(70), dp(6))
        val ht = TextView(this); ht.text = "وردك الآن"; ht.setTextColor(Color.WHITE); ht.textSize = 19f; ht.typeface = android.graphics.Typeface.DEFAULT_BOLD; 
        val vres = if (book == null && store.qmode == "verses") Verses.view(this, store) else null
        val hs = TextView(this); hs.setTextColor(Color.argb(210, 255, 255, 255)); hs.textSize = 13f
        hs.text = if (vres != null) vres.second else if (book != null) book.title + "  ·  صفحة $page من " + book.count else "صفحة $page" + Wird.surahName(page).let { if (it.isEmpty()) "" else "  ·  $it" }
        hd.addView(ht); hd.addView(hs)
        card.addView(hd, LinearLayout.LayoutParams(-1, -2))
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
        card.addView(panel, LinearLayout.LayoutParams(-1, 0, 1f).apply { setMargins(dp(16), dp(10), dp(16), dp(10)) })
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.setPadding(dp(16), dp(4), dp(16), dp(20))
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
        stop.setTextColor(Color.argb(190, 255, 255, 255)); stop.setPadding(0, dp(2), 0, dp(10))
        stop.setOnClickListener { store.setPausedToday(true); hideOverlay() }
        card.addView(stop, LinearLayout.LayoutParams(-1, -2))
        root.addView(card, FrameLayout.LayoutParams(-1, -1).apply { setMargins(dp(16), dp(46), dp(16), dp(46)); gravity = Gravity.CENTER })
        val mn = FrameLayout(this)
        mn.background = GradientDrawable().apply { setColor(Color.parseColor("#38FFFFFF")); shape = GradientDrawable.OVAL; setStroke(dp(1), Color.parseColor("#80FFFFFF")) }
        for (k in 0..1) mn.addView(View(this).apply { background = GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = dp(2).toFloat() } }, FrameLayout.LayoutParams(dp(4), dp(14)).apply { gravity = Gravity.CENTER; leftMargin = if (k == 0) -dp(5) else dp(5) })
        mn.elevation = dp(24).toFloat()
        root.addView(mn, FrameLayout.LayoutParams(dp(38), dp(38)).apply { gravity = Gravity.TOP or Gravity.LEFT; setMargins(dp(38), dp(66), dp(22), 0) })
        mn.setOnClickListener { minimize(page) }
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
        val lp = WindowManager.LayoutParams(
            -1, winH(), WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
            PixelFormat.TRANSLUCENT)
        lp.gravity = Gravity.TOP
        if (Build.VERSION.SDK_INT >= 31 && !store.halfScreen) { try { lp.flags = lp.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND; lp.blurBehindRadius = 40 } catch (_: Throwable) {} }
        bigView = root
        try { wm.addView(root, lp); overlay = root; store.overlayUp = true; store.lastErr = ""; Wird.markShown(store); Log.i(this, "window shown, page $page"); h.removeCallbacks(autoClose); h.postDelayed(autoClose, 10 * 60 * 1000L); checkVisible(root) } catch (e: Throwable) { overlay = null; store.lastErr = "overlay: " + e.javaClass.simpleName + " " + (e.message ?: ""); Log.i(this, "window FAILED: " + store.lastErr); alertNote(page); store.accMs = Wird.laterAcc(store) }
    }

    private val DHIKRS = arrayOf("سبحان الله وبحمده", "سبحان الله", "الحمد لله", "الله أكبر", "لا إله إلا الله", "أستغفر الله", "لا حول ولا قوة إلا بالله")

    /** counter mode: the dhikr counter IS the window that appears when the app time limit is reached */
    private fun showDhikrOverlay() {
        if (!Settings.canDrawOverlays(this)) { store.lastErr = "overlay permission missing"; return }
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        if (store.dhikrCount >= store.dhikrTarget) store.dhikrCount = 0
        val root = FrameLayout(this)
        root.setBackgroundColor(if (store.halfScreen) Color.TRANSPARENT else Color.argb(if (Build.VERSION.SDK_INT >= 31) 60 else 150, 0, 0, 0))
        root.layoutDirection = View.LAYOUT_DIRECTION_RTL
        fun glass(fill1: String, fill2: String, stroke: String, r: Int) = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(Color.parseColor(fill1), Color.parseColor(fill2))).apply { cornerRadius = dp(r).toFloat(); setStroke(dp(1), Color.parseColor(stroke)) }
        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.background = glass("#D9356B5E", "#D91B3F39", "#99FFFFFF", 34)
        card.clipToOutline = true
        card.elevation = dp(12).toFloat()
        val hd = TextView(this); hd.text = "وقتك خلص · ذكر"; hd.setTextColor(Color.WHITE); hd.textSize = 19f
        hd.typeface = android.graphics.Typeface.DEFAULT_BOLD; hd.setPadding(dp(22), dp(18), dp(70), dp(2))
        card.addView(hd, LinearLayout.LayoutParams(-1, -2))
        val sub = TextView(this); sub.text = "دوس على الدايرة لكل تسبيحة"; sub.setTextColor(Color.argb(210, 255, 255, 255)); sub.textSize = 13f
        sub.setPadding(dp(22), 0, dp(70), dp(4)); card.addView(sub, LinearLayout.LayoutParams(-1, -2))
        val dhikr = TextView(this); dhikr.text = store.dhikrText; dhikr.setTextColor(Color.parseColor("#FFF8E7")); dhikr.textSize = 26f
        dhikr.gravity = Gravity.CENTER; dhikr.setPadding(dp(18), dp(12), dp(18), dp(10)); dhikr.textDirection = View.TEXT_DIRECTION_FIRST_STRONG
        card.addView(dhikr, LinearLayout.LayoutParams(-1, -2))
        val cnt = TextView(this); val of = TextView(this)
        cnt.setTextColor(Color.WHITE); cnt.textSize = 46f; cnt.typeface = android.graphics.Typeface.DEFAULT_BOLD; cnt.gravity = Gravity.CENTER
        of.setTextColor(Color.argb(225, 255, 255, 255)); of.textSize = 14f; of.gravity = Gravity.CENTER
        fun drawCnt() { cnt.text = store.dhikrCount.toString(); of.text = "من " + store.dhikrTarget }
        val circle = FrameLayout(this)
        circle.background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(Color.parseColor("#8C22B884"), Color.parseColor("#40128A63"))).apply { shape = GradientDrawable.OVAL; setStroke(dp(2), Color.parseColor("#B3FFFFFF")) }
        val inner = LinearLayout(this); inner.orientation = LinearLayout.VERTICAL; inner.gravity = Gravity.CENTER
        inner.addView(cnt, LinearLayout.LayoutParams(-1, -2)); inner.addView(of, LinearLayout.LayoutParams(-1, -2))
        circle.addView(inner, FrameLayout.LayoutParams(-1, -1).apply { gravity = Gravity.CENTER })
        card.addView(circle, LinearLayout.LayoutParams(dp(210), dp(210)).apply { gravity = Gravity.CENTER; topMargin = dp(6); bottomMargin = dp(8) })
        val done = Button(this); done.text = "خلّصت الذكر"; done.isAllCaps = false; done.typeface = android.graphics.Typeface.DEFAULT_BOLD; done.textSize = 17f
        done.setTextColor(Color.WHITE); done.background = glass("#D93CDCAA", "#E60F785F", "#8CFFFFFF", 27)
        val next = Button(this); next.text = "ذكر تاني"; next.isAllCaps = false; next.textSize = 15f; next.setTextColor(Color.WHITE)
        next.background = glass("#2EFFFFFF", "#2EFFFFFF", "#73FFFFFF", 27)
        val later = Button(this); later.text = "لاحقًا"; later.isAllCaps = false; later.typeface = android.graphics.Typeface.DEFAULT_BOLD; later.textSize = 16f
        later.setTextColor(Color.WHITE); later.background = glass("#2EFFFFFF", "#2EFFFFFF", "#73FFFFFF", 27)
        val row1 = LinearLayout(this); row1.orientation = LinearLayout.HORIZONTAL; row1.setPadding(dp(16), dp(2), dp(16), dp(4))
        row1.addView(done, LinearLayout.LayoutParams(-1, dp(52)))
        val row2 = LinearLayout(this); row2.orientation = LinearLayout.HORIZONTAL; row2.setPadding(dp(16), 0, dp(16), dp(4))
        row2.addView(next, LinearLayout.LayoutParams(0, dp(48), 1f).apply { setMargins(dp(6), 0, dp(6), 0) })
        row2.addView(later, LinearLayout.LayoutParams(0, dp(48), 1f).apply { setMargins(dp(6), 0, dp(6), 0) })
        card.addView(row1, LinearLayout.LayoutParams(-1, -2)); card.addView(row2, LinearLayout.LayoutParams(-1, -2))
        val stop = TextView(this); stop.text = "إيقاف لليوم"; stop.textSize = 13f; stop.gravity = Gravity.CENTER
        stop.setTextColor(Color.argb(190, 255, 255, 255)); stop.setPadding(0, dp(2), 0, dp(10))
        stop.setOnClickListener { store.setPausedToday(true); hideOverlay() }
        card.addView(stop, LinearLayout.LayoutParams(-1, -2))
        fun refreshDone() { done.visibility = if (store.dhikrCount >= store.dhikrTarget) View.VISIBLE else View.INVISIBLE }
        drawCnt(); refreshDone()
        circle.setOnClickListener {
            if (store.dhikrCount < store.dhikrTarget) store.dhikrCount = store.dhikrCount + 1
            drawCnt(); refreshDone()
        }
        next.setOnClickListener {
            val i = DHIKRS.indexOf(store.dhikrText)
            store.dhikrText = DHIKRS[(i + 1 + DHIKRS.size) % DHIKRS.size]
            dhikr.text = store.dhikrText; store.dhikrCount = 0; drawCnt(); refreshDone()
        }
        done.setOnClickListener {
            Log.i(this, "dhikr done pressed"); if (!testMode) Wird.applyDhikr(store); hideOverlay()
        }
        later.setOnClickListener {
            Log.i(this, "later pressed"); if (!testMode) Wird.applyLater(store); hideOverlay()
        }
        root.addView(card, FrameLayout.LayoutParams(-1, -1).apply { setMargins(dp(16), dp(46), dp(16), dp(46)); gravity = Gravity.CENTER })
        val mn = FrameLayout(this)
        mn.background = GradientDrawable().apply { setColor(Color.parseColor("#38FFFFFF")); shape = GradientDrawable.OVAL; setStroke(dp(1), Color.parseColor("#80FFFFFF")) }
        for (k in 0..1) mn.addView(View(this).apply { background = GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = dp(2).toFloat() } }, FrameLayout.LayoutParams(dp(4), dp(14)).apply { gravity = Gravity.CENTER; leftMargin = if (k == 0) -dp(5) else dp(5) })
        mn.elevation = dp(24).toFloat()
        root.addView(mn, FrameLayout.LayoutParams(dp(38), dp(38)).apply { gravity = Gravity.TOP or Gravity.LEFT; setMargins(dp(38), dp(66), dp(22), 0) })
        mn.setOnClickListener { minimize(store.page) }
        val lp = WindowManager.LayoutParams(
            -1, winH(), WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
            PixelFormat.TRANSLUCENT)
        lp.gravity = Gravity.TOP
        if (Build.VERSION.SDK_INT >= 31 && !store.halfScreen) { try { lp.flags = lp.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND; lp.blurBehindRadius = 40 } catch (_: Throwable) {} }
        bigView = root
        try { wm.addView(root, lp); overlay = root; store.overlayUp = true; store.lastErr = ""; Wird.markShown(store); Log.i(this, "dhikr window shown, target " + store.dhikrTarget); h.removeCallbacks(autoClose); h.postDelayed(autoClose, 10 * 60 * 1000L); checkVisible(root) } catch (e: Throwable) { overlay = null; store.lastErr = "dhikr overlay: " + e.javaClass.simpleName + " " + (e.message ?: ""); Log.i(this, "dhikr window FAILED: " + store.lastErr); store.accMs = Wird.laterAcc(store) }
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
        try { wm.addView(t, lp); bubble = t } catch (e: Throwable) { store.lastErr = "bubble: " + e.javaClass.simpleName; try { wm.addView(big, WindowManager.LayoutParams(-1, -1, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON, PixelFormat.TRANSLUCENT)) } catch (_: Exception) {} }
    }

    private fun restore() {
        h.removeCallbacks(autoClose); h.postDelayed(autoClose, 10 * 60 * 1000L)
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        removeTarget()
        bubble?.let { try { wm.removeView(it) } catch (_: Exception) {} }; bubble = null
        val big = bigView ?: return
        try { wm.addView(big, WindowManager.LayoutParams(-1, winH(), WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON, PixelFormat.TRANSLUCENT).apply { gravity = Gravity.TOP }) } catch (e: Throwable) { store.lastErr = "restore: " + e.javaClass.simpleName }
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
        try { (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).cancel(3) } catch (_: Throwable) {}
        Background.accrue(this, false)
    }

    override fun onTaskRemoved(rootIntent: Intent?) { Background.scheduleWatchdog(this); super.onTaskRemoved(rootIntent) }

    override fun onDestroy() {
        Log.i(this, "service destroyed"); h.removeCallbacks(tick); try { unregisterReceiver(screenRx) } catch (_: Throwable) {}; hideOverlay(); super.onDestroy()
    }
}
