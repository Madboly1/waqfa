package com.madboly.waqfa

import android.content.Context
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class Store(ctx: Context) {
    val appCtx: Context = ctx.applicationContext
    private val p = ctx.applicationContext.getSharedPreferences("waqfa", Context.MODE_PRIVATE)
    private fun s(k: String, d: String = ""): String = try { p.getString(k, d) ?: d } catch (_: Throwable) { d }
    private fun ps(k: String, v: String) { p.edit().putString(k, v).apply() }
    private fun i(k: String, d: Int): Int = try { p.getInt(k, d) } catch (_: Throwable) { d }
    private fun pi(k: String, v: Int) { p.edit().putInt(k, v).apply() }
    private fun l(k: String, d: Long = 0L): Long = try { p.getLong(k, d) } catch (_: Throwable) { try { p.getInt(k, d.toInt()).toLong() } catch (_: Throwable) { d } }
    private fun pl(k: String, v: Long) { p.edit().putLong(k, v).apply() }
    private fun b(k: String, d: Boolean): Boolean = try { p.getBoolean(k, d) } catch (_: Throwable) { d }
    private fun pb(k: String, v: Boolean) { p.edit().putBoolean(k, v).apply() }

    var enabled: Boolean get() = b("enabled", false); set(v) = pb("enabled", v)
    var targetMin: Int get() = i("target_min", 15); set(v) = pi("target_min", v.coerceIn(1, 1440))
    var accMs: Long get() = l("acc_ms"); set(v) = pl("acc_ms", v)
    var page: Int get() = i("page", 1); set(v) = pi("page", if (v > 604 || v < 1) 1 else v)
    var snoozeMin: Int get() = i("snooze_min", 5); set(v) = pi("snooze_min", v.coerceIn(1, 120))
    var pauseDay: String get() = s("pause_day"); set(v) = ps("pause_day", v)
    var lastTick: Long get() = l("last_tick"); set(v) = pl("last_tick", v)
    var lastErr: String get() = s("last_err"); set(v) = ps("last_err", v)
    var why: String get() = s("why"); set(v) = ps("why", v)
    var periodic: Boolean get() = b("periodic", false); set(v) = pb("periodic", v)
    var periodMin: Int get() = i("period_min", 60); set(v) = pi("period_min", v.coerceIn(5, 600))
    /** minutes until the next window: the hourly-style period, or the screen-time target */
    val goalMin: Int get() = targetMin
    var usageOn: Boolean get() = b("usage_on", true); set(v) = pb("usage_on", v)
    var perDue: Long get() = l("per_due"); set(v) = pl("per_due", v)
    fun perDueAt(): Long { if (perDue <= 0L) perDue = System.currentTimeMillis() + periodMin * 60000L; return perDue }
    fun periodReset(ms: Long = periodMin * 60000L) { perDue = System.currentTimeMillis() + ms }
    var pinFrom: Int get() = i("pin_from", 0); set(v) = pi("pin_from", v)
    var pinTo: Int get() = i("pin_to", 0); set(v) = pi("pin_to", v)
    var pinUntil: Long get() = l("pin_until"); set(v) = pl("pin_until", v)
    /** true while a pinned page or surah is repeating instead of the whole Quran */
    fun pinActive(): Boolean = pinFrom in 1..604 && pinTo >= pinFrom && (pinUntil == 0L || System.currentTimeMillis() < pinUntil)
    var halfScreen: Boolean get() = b("half_screen", true); set(v) = pb("half_screen", v)
    /** the size he dragged the floating window to, in dp (0 = never dragged, use the default) */
    var overlayW: Int get() = i("overlay_w", 0); set(v) = pi("overlay_w", v)
    var overlayH: Int get() = i("overlay_h", 0); set(v) = pi("overlay_h", v)
    var ayatRead: Int get() = i("ayat_read", 0); set(v) = pi("ayat_read", v)
    var pagesRead: Int get() = i("pages_read", 0); set(v) = pi("pages_read", v)
    var khatmas: Int get() = i("khatmas", 0); set(v) = pi("khatmas", v)
    var mushafPage: Int get() = i("mushaf_page", 1); set(v) = pi("mushaf_page", v)
    var markPage: Int get() = i("mark_page", 0); set(v) = pi("mark_page", v)
    var mushafText: Boolean get() = b("mushaf_text", true); set(v) = pb("mushaf_text", v)
    var mushafFont: Int get() = i("mushaf_font", 25); set(v) = pi("mushaf_font", v)
    var mushafView: Int get() = i("mushaf_view", 1); set(v) = pi("mushaf_view", v.coerceIn(1, 604))
    var mushafTheme: Int get() = i("mushaf_theme", 0); set(v) = pi("mushaf_theme", v.coerceIn(0, 2))
    var mushafSpacing: Int get() = i("mushaf_spacing", 17); set(v) = pi("mushaf_spacing", v.coerceIn(10, 26))
    var mushafKeepOn: Boolean get() = b("mushaf_keep_on", true); set(v) = pb("mushaf_keep_on", v)
    var booksFont: Int get() = i("books_font", 22); set(v) = pi("books_font", v.coerceIn(16, 40))
    var booksTheme: Int get() = i("books_theme", 0); set(v) = pi("books_theme", v.coerceIn(0, 2))
    var booksSpacing: Int get() = i("books_spacing", 17); set(v) = pi("books_spacing", v.coerceIn(10, 26))
    var booksKeepOn: Boolean get() = b("books_keep_on", true); set(v) = pb("books_keep_on", v)
    var marksJson: String get() = s("marks_json"); set(v) = ps("marks_json", v)
    var collsJson: String get() = s("colls_json"); set(v) = ps("colls_json", v)
    var booksTab: String get() = s("books_tab", "all"); set(v) = ps("books_tab", v)
    var mushafCount: Boolean get() = b("mushaf_count", false); set(v) = pb("mushaf_count", v)
    var mushCounted: Int get() = i("mush_counted", 0); set(v) = pi("mush_counted", v)
    var wallMode: Boolean get() = b("wall_mode", false); set(v) = pb("wall_mode", v)
    var qmode: String get() = s("qmode", "page"); set(v) = ps("qmode", v)
    var vcount: Int get() = i("vcount", 5); set(v) = pi("vcount", v.coerceIn(1, 50))
    var vidx: Int get() = i("vidx", -1); set(v) = pi("vidx", v)
    var sAt: Long get() = l("s_at"); set(v) = pl("s_at", v)
    var uAt: Long get() = l("u_at"); set(v) = pl("u_at", v)
    var uInter: Boolean get() = b("u_inter", false); set(v) = pb("u_inter", v)
    var uLock: Boolean get() = b("u_lock", false); set(v) = pb("u_lock", v)
    var sActive: Boolean get() = b("s_active", false); set(v) = pb("s_active", v)
    var overlayUp: Boolean get() = b("overlay_up", false); set(v) = pb("overlay_up", v)
    var mode: String get() = s("mode", "quran"); set(v) = ps("mode", v)
    var altTurn: Int get() = i("alt_turn", 0); set(v) = pi("alt_turn", v)
    var booksJson: String get() = s("books", "[]"); set(v) = ps("books", v)
    var curBook: String get() = s("cur_book"); set(v) = ps("cur_book", v)
    var booksPrayer: Boolean get() = b("books_prayer", false); set(v) = pb("books_prayer", v)
    var bookPages: Int get() = i("book_pages", 0); set(v) = pi("book_pages", v)
    var obPage: Int get() = i("ob_page", 0); set(v) = pi("ob_page", v)
    var maxPerDay: Int get() = i("max_day", 0); set(v) = pi("max_day", v.coerceIn(0, 100))
    var shownDay: String get() = s("shown_day"); set(v) = ps("shown_day", v)
    var shownCount: Int get() = i("shown_count", 0); set(v) = pi("shown_count", v)
    var quietOn: Boolean get() = b("quiet_on", false); set(v) = pb("quiet_on", v)
    var quietFrom: Int get() = i("quiet_from", 23 * 60); set(v) = pi("quiet_from", v.coerceIn(0, 1439))
    var quietTo: Int get() = i("quiet_to", 6 * 60); set(v) = pi("quiet_to", v.coerceIn(0, 1439))
    var smartVideo: Boolean get() = b("smart_video", true); set(v) = pb("smart_video", v)
    var onboarded: Boolean get() = b("onboarded", false); set(v) = pb("onboarded", v)

    // ماذا يظهر لما وقت التطبيقات يخلص: عدّاد ذكر (الافتراضي) أو صفحة القرآن
    var afterMode: String get() = s("after_mode", "dhikr"); set(v) = ps("after_mode", if (v == "page") "page" else "dhikr")
    var dhikrText: String get() = s("dhikr_text", "سبحان الله وبحمده"); set(v) = ps("dhikr_text", v.trim().ifEmpty { "سبحان الله وبحمده" })
    var dhikrTarget: Int get() = i("dhikr_target", 33); set(v) = pi("dhikr_target", v.coerceIn(1, 1000))
    var dhikrCount: Int get() = i("dhikr_count", 0); set(v) = pi("dhikr_count", v.coerceAtLeast(0))
    var dhikrDone: Int get() = i("dhikr_done", 0); set(v) = pi("dhikr_done", v)
    var pageGateSec: Int get() = i("page_gate_sec", 15); set(v) = pi("page_gate_sec", v.coerceIn(0, 120))

    // prayer
    var prayerOn: Boolean get() = b("prayer_on", true); set(v) = pb("prayer_on", v)
    var city: String get() = s("city", "Cairo"); set(v) = ps("city", v)
    var country: String get() = s("country", "Egypt"); set(v) = ps("country", v)
    var pBefore: Int get() = i("p_before", 10); set(v) = pi("p_before", v.coerceIn(0, 120))
    var pAfter: Int get() = i("p_after", 20); set(v) = pi("p_after", v.coerceIn(0, 120))
    var prayerData: String get() = s("prayer_data"); set(v) = ps("prayer_data", v)
    var prayerTry: Long get() = l("prayer_try"); set(v) = pl("prayer_try", v)
    var prayerMsg: String get() = s("prayer_msg"); set(v) = ps("prayer_msg", v)
    var holdMsg: String get() = s("hold_msg"); set(v) = ps("hold_msg", v)

    // stats
    var daysCsv: String get() = s("days"); set(v) = ps("days", v)
    var totalPages: Int get() = i("total", 0); set(v) = pi("total", v)
    var laterCount: Int get() = i("later", 0); set(v) = pi("later", v)
    var sumMs: Long get() = l("sum_ms"); set(v) = pl("sum_ms", v)
    var doneCount: Int get() = i("done_cnt", 0); set(v) = pi("done_cnt", v)

    // backup / account
    var refreshToken: String
        get() {
            val raw = s("refresh")
            if (raw.startsWith("enc1:")) return Secure.dec(raw.substring(5))
            if (raw.isNotEmpty()) { val e = Secure.enc(raw); if (e.isNotEmpty()) ps("refresh", "enc1:$e"); return raw }
            return ""
        }
        set(v) { saveRefreshToken(v) }

    /** Stores the token encrypted. Never writes it in plain text: when encryption fails nothing is saved (and a previous token is cleared). Returns whether it was saved. */
    fun saveRefreshToken(v: String): Boolean {
        if (v.isEmpty()) { ps("refresh", ""); return true }
        val e = Secure.enc(v)
        if (e.isEmpty()) { ps("refresh", ""); return false }
        ps("refresh", "enc1:$e"); return true
    }

    /** true when a saved token exists but cannot be decrypted (the security key was removed or changed). Nothing is wiped; he is told to sign in again. */
    fun tokenUnreadable(): Boolean { val raw = s("refresh"); return raw.startsWith("enc1:") && Secure.dec(raw.substring(5)).isEmpty() }
    var email: String get() = s("email"); set(v) = ps("email", v)
    var autoBackup: Boolean get() = b("auto_backup", true); set(v) = pb("auto_backup", v)
    var lastBackup: Long get() = l("last_backup"); set(v) = pl("last_backup", v)
    var backupMsg: String get() = s("backup_msg"); set(v) = ps("backup_msg", v)
    var lastBackupTry: Long get() = l("last_backup_try"); set(v) = pl("last_backup_try", v)
    var pkce: String get() = s("pkce"); set(v) = ps("pkce", v)

    private fun fmt(c: Calendar) = SimpleDateFormat("yyyyMMdd", Locale.US).format(c.time)
    private fun today() = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
    fun pausedToday() = pauseDay == today()
    fun setPausedToday(on: Boolean) { pauseDay = if (on) today() else "" }

    private fun dayMap(): MutableMap<String, Int> {
        val m = LinkedHashMap<String, Int>()
        for (e in daysCsv.split(",")) { val kv = e.split(":"); if (kv.size == 2) kv[1].toIntOrNull()?.let { m[kv[0]] = it } }
        return m
    }
    fun recordDone(accMsAtDone: Long) {
        val m = dayMap(); val t = today(); m[t] = (m[t] ?: 0) + 1
        val keep = m.entries.sortedBy { it.key }.takeLast(60)
        daysCsv = keep.joinToString(",") { it.key + ":" + it.value }
        totalPages = totalPages + 1; doneCount = doneCount + 1; sumMs = sumMs + accMsAtDone
    }
    /** clears reading statistics only; current page, book progress and settings stay */
    fun resetStats() { daysCsv = ""; totalPages = 0; doneCount = 0; sumMs = 0L; laterCount = 0; bookPages = 0; ayatRead = 0; pagesRead = 0; khatmas = 0 }
    fun pagesOn(c: Calendar): Int = dayMap()[fmt(c)] ?: 0
    fun streak(): Int {
        val m = dayMap(); val c = Calendar.getInstance()
        if ((m[fmt(c)] ?: 0) == 0) c.add(Calendar.DAY_OF_YEAR, -1)
        var n = 0
        while ((m[fmt(c)] ?: 0) > 0) { n++; c.add(Calendar.DAY_OF_YEAR, -1) }
        return n
    }

    fun exportJson(): String {
        val o = JSONObject()
        o.put("v", 2); o.put("target_min", targetMin); o.put("page", page); o.put("snooze_min", snoozeMin)
        o.put("days", daysCsv); o.put("total", totalPages); o.put("later", laterCount); o.put("sum_ms", sumMs); o.put("done_cnt", doneCount)
        o.put("city", city); o.put("country", country); o.put("p_before", pBefore); o.put("p_after", pAfter); o.put("prayer_on", prayerOn)
        o.put("auto_backup", autoBackup); o.put("mode", mode); o.put("max_day", maxPerDay); o.put("quiet_on", quietOn); o.put("quiet_from", quietFrom); o.put("quiet_to", quietTo); o.put("smart_video", smartVideo); o.put("books_prayer", booksPrayer)
        o.put("pin_from", pinFrom); o.put("pin_to", pinTo); o.put("pin_until", pinUntil); o.put("mark_page", markPage); o.put("mushaf_text", mushafText); o.put("mushaf_font", mushafFont); o.put("mushaf_count", mushafCount); o.put("ayat_read", ayatRead); o.put("pages_read", pagesRead); o.put("khatmas", khatmas); o.put("half_screen", halfScreen); o.put("periodic", periodic); o.put("usage_on", usageOn); o.put("period_min", periodMin); o.put("qmode", qmode); o.put("vcount", vcount); o.put("vidx", vidx)
        o.put("marks_json", marksJson); o.put("colls_json", collsJson); o.put("mushaf_view", mushafView)
        o.put("after_mode", afterMode); o.put("dhikr_text", dhikrText); o.put("dhikr_target", dhikrTarget); o.put("dhikr_done", dhikrDone); o.put("page_gate_sec", pageGateSec)
        o.put("mushaf_theme", mushafTheme); o.put("mushaf_spacing", mushafSpacing); o.put("mushaf_keep_on", mushafKeepOn)
        o.put("books_font", booksFont); o.put("books_theme", booksTheme); o.put("books_spacing", booksSpacing); o.put("books_keep_on", booksKeepOn)
        try { o.put("books", org.json.JSONArray(booksJson)); o.put("cur_book_title", org.json.JSONArray(booksJson).let { a -> (0 until a.length()).map { a.getJSONObject(it) }.firstOrNull { it.optString("id") == curBook }?.optString("title") ?: "" }) } catch (_: Throwable) {}
        return o.toString()
    }
    fun importJson(t: String) {
        val o = JSONObject(t)
        if (o.optInt("v", 1) > 2) throw IllegalArgumentException("newer backup version")
        if (o.has("pin_from")) { pinFrom = o.getInt("pin_from"); pinTo = o.optInt("pin_to", pinFrom); pinUntil = o.optLong("pin_until", 0L) }
        if (o.has("usage_on")) usageOn = o.getBoolean("usage_on")
        if (o.has("mark_page")) markPage = o.getInt("mark_page")
        if (o.has("mushaf_text")) mushafText = o.getBoolean("mushaf_text")
        if (o.has("mushaf_font")) mushafFont = o.getInt("mushaf_font")
        if (o.has("marks_json")) marksJson = o.getString("marks_json")
        if (o.has("colls_json")) collsJson = o.getString("colls_json")
        if (o.has("mushaf_view")) mushafView = o.getInt("mushaf_view")
        if (o.has("mushaf_theme")) mushafTheme = o.getInt("mushaf_theme")
        if (o.has("mushaf_spacing")) mushafSpacing = o.getInt("mushaf_spacing")
        if (o.has("mushaf_keep_on")) mushafKeepOn = o.getBoolean("mushaf_keep_on")
        if (o.has("books_font")) booksFont = o.getInt("books_font")
        if (o.has("books_theme")) booksTheme = o.getInt("books_theme")
        if (o.has("books_spacing")) booksSpacing = o.getInt("books_spacing")
        if (o.has("books_keep_on")) booksKeepOn = o.getBoolean("books_keep_on")
        if (o.has("mushaf_count")) mushafCount = o.getBoolean("mushaf_count")
        if (o.has("ayat_read")) ayatRead = o.getInt("ayat_read")
        if (o.has("pages_read")) pagesRead = o.getInt("pages_read")
        if (o.has("khatmas")) khatmas = o.getInt("khatmas")
        if (o.has("half_screen")) halfScreen = o.getBoolean("half_screen")
        if (o.has("periodic")) periodic = o.getBoolean("periodic")
        if (o.has("period_min")) periodMin = o.getInt("period_min")
        if (o.has("target_min")) targetMin = o.getInt("target_min")
        if (o.has("page")) page = o.getInt("page")
        if (o.has("snooze_min")) snoozeMin = o.getInt("snooze_min")
        if (o.has("days")) daysCsv = o.getString("days")
        if (o.has("total")) totalPages = o.getInt("total")
        if (o.has("later")) laterCount = o.getInt("later")
        if (o.has("sum_ms")) sumMs = o.getLong("sum_ms")
        if (o.has("done_cnt")) doneCount = o.getInt("done_cnt")
        if (o.has("city")) city = o.getString("city")
        if (o.has("country")) country = o.getString("country")
        if (o.has("p_before")) pBefore = o.getInt("p_before")
        if (o.has("p_after")) pAfter = o.getInt("p_after")
        if (o.has("prayer_on")) prayerOn = o.getBoolean("prayer_on")
        if (o.has("auto_backup")) autoBackup = o.getBoolean("auto_backup")
        if (o.has("mode")) mode = o.getString("mode")
        if (o.has("max_day")) maxPerDay = o.getInt("max_day")
        if (o.has("quiet_on")) quietOn = o.getBoolean("quiet_on")
        if (o.has("quiet_from")) quietFrom = o.getInt("quiet_from")
        if (o.has("quiet_to")) quietTo = o.getInt("quiet_to")
        if (o.has("smart_video")) smartVideo = o.getBoolean("smart_video")
        if (o.has("books_prayer")) booksPrayer = o.getBoolean("books_prayer")
        if (o.has("qmode")) qmode = o.getString("qmode")
        if (o.has("after_mode")) afterMode = o.getString("after_mode")
        if (o.has("dhikr_text")) dhikrText = o.getString("dhikr_text")
        if (o.has("dhikr_target")) dhikrTarget = o.getInt("dhikr_target")
        if (o.has("dhikr_done")) dhikrDone = o.getInt("dhikr_done")
        if (o.has("page_gate_sec")) pageGateSec = o.getInt("page_gate_sec")
        if (o.has("vcount")) vcount = o.getInt("vcount")
        if (o.has("vidx")) vidx = o.getInt("vidx")
        // books: files are not backed up, so only reading progress of books already on this phone (same title, type, page count) is restored
        try {
            if (o.has("books")) {
                val bk = o.getJSONArray("books"); val loc = org.json.JSONArray(booksJson)
                for (i in 0 until loc.length()) { val lb = loc.getJSONObject(i)
                    for (j in 0 until bk.length()) { val rb = bk.getJSONObject(j)
                        if (rb.optString("title") == lb.optString("title") && rb.optString("type") == lb.optString("type") && rb.optInt("count") == lb.optInt("count")) lb.put("cur", rb.optInt("cur", 1).coerceIn(1, lb.optInt("count").coerceAtLeast(1)))
                        if (o.optString("cur_book_title").isNotEmpty() && lb.optString("title") == o.optString("cur_book_title")) curBook = lb.optString("id")
                    } }
                booksJson = loc.toString()
            }
        } catch (_: Throwable) {}
        prayerData = ""; prayerTry = 0L
    }
    fun resetAll() { p.edit().clear().apply() }
}
