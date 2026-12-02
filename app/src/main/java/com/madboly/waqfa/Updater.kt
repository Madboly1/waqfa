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
        return Info(j.getInt("versionCode"), j.optString("versionName"), j.getString("apkUrl"), j.optString("sha256"))
    }

    /** Android itself refuses an update signed with a different key. On top of that: https only, and the SHA-256 is checked when version.json carries one. */
    fun install(ctx: Context, url: String, sha256: String = "") {
        if (!url.startsWith("https://")) throw IllegalStateException("update link is not https")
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
            if (!hashMatches(md.digest(), sha256)) throw IllegalStateException("hash mismatch")
            val pend = PendingIntent.getBroadcast(ctx, sid, Intent(ctx, InstallReceiver::class.java), PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            s.commit(pend.intentSender); committed = true
        } finally {
            if (!committed) try { s.abandon() } catch (_: Throwable) {}
            try { s.close() } catch (_: Throwable) {}
            c.disconnect()
        }
    }

    /** an empty expected hash means the channel gave none, so nothing to compare */
    fun hashMatches(digest: ByteArray, expectedHex: String): Boolean {
        val e = expectedHex.trim().lowercase()
        if (e.isEmpty()) return true
        return digest.joinToString("") { "%02x".format(it) } == e
    }
}
