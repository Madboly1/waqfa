package com.madboly.waqfa

import android.content.Context
import android.content.ContextWrapper
import android.content.res.AssetManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.File
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReviewFixesTest {
    private fun ctx(): Context = ApplicationProvider.getApplicationContext()

    // ---- Verses: a failed read is never cached
    private class BrokenAssets(base: Context) : ContextWrapper(base) {
        override fun getApplicationContext(): Context = this
        override fun getAssets(): AssetManager = throw IllegalStateException("assets unavailable")
    }

    private fun resetVerses() {
        for (n in listOf("all", "starts")) Verses::class.java.getDeclaredField(n).apply { isAccessible = true }.set(Verses, null)
    }

    @Test fun versesFailureIsNotCached() {
        resetVerses()
        assertEquals(0, Verses.load(BrokenAssets(ctx())).size)
        assertEquals(0, Verses.startOf(BrokenAssets(ctx()), 5))
        val ok = Verses.load(ctx())
        assertEquals(6236, ok.size)
        assertTrue(Verses.startOf(ctx(), 10) > 0)
    }

    // ---- Prayer.merge
    private fun line(k: String, d: String) = "$k;$d;300,720,900,1100,1200"

    @Test fun prayerMergeKeepsOnlyThisCityAndDropsOldDays() {
        val now = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 10, 12, 0) }
        val old = listOf(line("Cairo|Egypt", "05-12-2026"), line("Cairo|Egypt", "09-12-2026"), line("Cairo|Egypt", "02-01-2027"), line("Paris|France", "10-12-2026")).joinToString("\n")
        val fresh = (10..12).map { line("Cairo|Egypt", "%02d-12-2026".format(it)) }
        val out = Prayer.merge(old, "Cairo|Egypt", "12-2026", fresh, now).split("\n")
        // old December lines replaced by fresh ones, January kept, other city gone, 05-12 gone, 09-12 (yesterday) replaced too
        assertEquals(listOf("10-12-2026", "11-12-2026", "12-12-2026", "02-01-2027"), out.map { it.split(";")[1] })
        assertTrue(out.none { it.startsWith("Paris") })
    }

    @Test fun prayerMergeNeverExceedsWhatIsNeededAcrossMonths() {
        val now = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 30, 12, 0) }
        val dec = (29..31).map { line("C|E", "%02d-12-2026".format(it)) }
        val jan = (1..31).map { line("C|E", "%02d-01-2027".format(it)) }
        val out = Prayer.merge(dec.joinToString("\n"), "C|E", "01-2027", jan, now).split("\n")
        assertEquals(34, out.size)
        assertEquals("29-12-2026", out.first().split(";")[1])
        assertEquals("31-01-2027", out.last().split(";")[1])
    }

    // ---- Library.copyLimited
    @Test fun copyLimitedStopsAndDeletesOversizeFile() {
        val f = File.createTempFile("lim", ".raw")
        assertFalse(Library.copyLimited(ByteArrayInputStream(ByteArray(5000)), f, 1000))
        assertFalse(f.exists())
    }

    @Test fun copyLimitedKeepsFileWithinLimit() {
        val f = File.createTempFile("lim", ".raw")
        assertTrue(Library.copyLimited(ByteArrayInputStream(ByteArray(1000)), f, 1000))
        assertEquals(1000L, f.length()); f.delete()
    }

    @Test fun copyLimitedDeletesPartialFileOnReadError() {
        val f = File.createTempFile("lim", ".raw")
        val bad = object : java.io.InputStream() {
            var n = 0
            override fun read(): Int = if (n++ < 10) 1 else throw java.io.IOException("boom")
            override fun read(b: ByteArray, off: Int, len: Int): Int { if (n++ < 1) { b[off] = 1; return 1 } else throw java.io.IOException("boom") }
        }
        try { Library.copyLimited(bad, f, 1000); throw AssertionError("should throw") } catch (_: java.io.IOException) {}
        assertFalse(f.exists())
    }

    // ---- Updater: the hash is required
    @Test fun updaterHashIsEnforced() {
        val d = java.security.MessageDigest.getInstance("SHA-256").digest("abc".toByteArray())
        val hex = d.joinToString("") { "%02x".format(it) }
        assertTrue(Updater.hashMatches(d, hex))
        assertTrue(Updater.hashMatches(d, " " + hex.uppercase() + " "))
        assertFalse(Updater.hashMatches(d, ""))
        assertFalse(Updater.hashMatches(d, "abc"))
        assertFalse(Updater.hashMatches(d, "00" + hex.substring(2)))
        assertFalse(Updater.validHash(""))
        assertTrue(Updater.validHash(hex))
    }

    @Test fun updaterReadsApkSha256ThenFallsBack() {
        val h1 = "a".repeat(64); val h2 = "b".repeat(64)
        assertEquals(h1, Updater.hashField(org.json.JSONObject("{\"apkSha256\":\"$h1\",\"sha256\":\"$h2\"}")))
        assertEquals(h2, Updater.hashField(org.json.JSONObject("{\"sha256\":\"$h2\"}")))
        assertEquals("", Updater.hashField(org.json.JSONObject("{\"versionCode\":1}")))
    }

    // ---- Token: never saved in plain text
    @Test fun tokenIsRefusedWhenEncryptionFails() {
        // the JVM has no Android Keystore, so encryption fails here, as it can on a broken phone
        val st = Store(ctx())
        assertFalse(st.saveRefreshToken("secret-refresh-token"))
        assertEquals("", st.refreshToken)
        val prefs = ctx().getSharedPreferences("waqfa", Context.MODE_PRIVATE)
        assertFalse(prefs.all.values.any { it.toString().contains("secret-refresh-token") })
        assertEquals("", prefs.getString("refresh", ""))
    }

    @Test fun failedSaveClearsAnOldToken() {
        val prefs = ctx().getSharedPreferences("waqfa", Context.MODE_PRIVATE)
        prefs.edit().putString("refresh", "enc1:AAAA").commit()
        val st = Store(ctx())
        st.refreshToken = "new-token"
        assertEquals("", prefs.getString("refresh", "x"))
        assertFalse(prefs.all.values.any { it.toString().contains("new-token") })
    }

    @Test fun unreadableTokenIsReportedNotWiped() {
        val prefs = ctx().getSharedPreferences("waqfa", Context.MODE_PRIVATE)
        prefs.edit().putString("refresh", "enc1:AAAAAAAAAAAAAAAAAAAAAAAA").commit()
        val st = Store(ctx())
        assertTrue(st.tokenUnreadable())
        assertEquals("", st.refreshToken)
        assertEquals("enc1:AAAAAAAAAAAAAAAAAAAAAAAA", prefs.getString("refresh", ""))
        prefs.edit().putString("refresh", "").commit()
        assertFalse(Store(ctx()).tokenUnreadable())
    }
}
