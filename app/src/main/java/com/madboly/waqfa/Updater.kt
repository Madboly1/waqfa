package com.madboly.waqfa

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object Updater {
    // Version file for the in-app update channel. The channel is not live until the update repo is published.
    const val VERSION_URL = "https://raw.githubusercontent.com/Madboly1/waqfa-updates/main/version.json"

    class Info(val code: Int, val name: String, val url: String, val sha256: String = "")

    fun check(): Info? {
        val c = URL(VERSION_URL).openConnection() as HttpURLConnection
        c.connectTimeout = 10000; c.readTimeout = 10000
        if (c.responseCode != 200) return null
        val j = JSONObject(c.inputStream.bufferedReader().readText())
        return Info(j.getInt("versionCode"), j.optString("versionName"), j.getString("apkUrl"), hashField(j))
    }

    /** Android itself refuses an update signed with a different key. On top of that: https only, and version.json must carry the APK's SHA-256, which is enforced. */
    class Rejected(val why: String) : Exception(why)

    /** `apkSha256` is the field name; an older `sha256` is still read when it is the only one */
    fun hashField(j: JSONObject): String { val a = j.optString("apkSha256").trim(); return if (a.isNotEmpty()) a else j.optString("sha256").trim() }

    fun install(ctx: Context, url: String, sha256: String) {
        if (!url.startsWith("https://")) throw Rejected("رابط التحديث غير آمن (ليس https)، لم يُثبَّت")
        if (!validHash(sha256)) throw Rejected("ملف التحديث لا يحمل بصمة تحقق، لم يُثبَّت")
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15000; c.readTimeout = 60000; c.instanceFollowRedirects = true
        if (c.responseCode != 200) { c.disconnect(); throw IllegalStateException("download HTTP " + c.responseCode) }
        val expected = c.contentLengthLong
        val pi = ctx.packageManager.packageInstaller
        val sid = pi.createSession(PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL))
        val s = pi.openSession(sid)
        var committed = false
        try {
            val md = java.security.MessageDigest.getInstance("SHA-256")
            var total = 0L
            s.openWrite("waqfa.apk", 0, -1).use { out ->
                c.inputStream.use { i ->
                    val buf = ByteArray(64 * 1024)
                    while (true) { val n = i.read(buf); if (n < 0) break; out.write(buf, 0, n); md.update(buf, 0, n); total += n }
                }
                s.fsync(out)
            }
            if (expected > 0 && total != expected) throw IllegalStateException("download incomplete")
            if (total < 1024) throw IllegalStateException("download empty")
            if (!hashMatches(md.digest(), sha256)) throw Rejected("بصمة ملف التحديث لا تطابق، لم يُثبَّت")
            val pend = PendingIntent.getBroadcast(ctx, sid, Intent(ctx, InstallReceiver::class.java), PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            s.commit(pend.intentSender); committed = true
        } finally {
            if (!committed) try { s.abandon() } catch (_: Throwable) {}
            try { s.close() } catch (_: Throwable) {}
            c.disconnect()
        }
    }

    fun validHash(hex: String): Boolean = Regex("[0-9a-fA-F]{64}").matches(hex.trim())

    /** the hash is required: a missing or malformed one never matches */
    fun hashMatches(digest: ByteArray, expectedHex: String): Boolean {
        if (!validHash(expectedHex)) return false
        return digest.joinToString("") { "%02x".format(it) } == expectedHex.trim().lowercase()
    }
}
