package com.revanthmukka.bambuflow.data

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Self-updates from GitHub Releases: the newest release's .apk asset, checked against its sha256 digest. */
object Updater {
    const val REPO = "revumukka/BambuFlow-Android"

    data class Release(val version: String, val apkUrl: String, val sha256: String?, val notes: String)

    fun latest(): Release? = runCatching {
        val c = URL("https://api.github.com/repos/$REPO/releases/latest").openConnection() as HttpURLConnection
        c.setRequestProperty("Accept", "application/vnd.github+json")
        c.connectTimeout = 8_000; c.readTimeout = 10_000
        try {
            if (c.responseCode != 200) return null
            val j = JSONObject(c.inputStream.bufferedReader().readText())
            val assets = j.getJSONArray("assets")
            val apk = (0 until assets.length()).map { assets.getJSONObject(it) }
                .firstOrNull { it.getString("name").endsWith(".apk") } ?: return null
            Release(
                version = j.getString("tag_name").removePrefix("v"),
                apkUrl = apk.getString("browser_download_url"),
                sha256 = apk.optString("digest").removePrefix("sha256:").takeIf { it.length == 64 },
                notes = j.optString("body"),
            )
        } finally {
            c.disconnect()
        }
    }.getOrNull()

    internal fun isNewer(remote: String, local: String): Boolean {
        val r = parts(remote); val l = parts(local)
        for (i in 0 until maxOf(r.size, l.size)) {
            val a = r.getOrElse(i) { 0 }; val b = l.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        return false
    }

    private fun parts(v: String) = v.split('.', '-').mapNotNull { it.toIntOrNull() }

    /** Downloads to cache/updates; returns null if the download fails or the checksum doesn't match. */
    fun download(context: Context, r: Release): File? = runCatching {
        val dir = File(context.cacheDir, "updates").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        val file = File(dir, "bambuflow-${r.version}.apk")
        val md = MessageDigest.getInstance("SHA-256")
        val c = URL(r.apkUrl).openConnection() as HttpURLConnection // GitHub redirects https→https; followed automatically
        c.connectTimeout = 10_000; c.readTimeout = 30_000
        try {
            c.inputStream.use { input ->
                file.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf); if (n < 0) break
                        md.update(buf, 0, n); out.write(buf, 0, n)
                    }
                }
            }
        } finally {
            c.disconnect()
        }
        val hex = md.digest().joinToString("") { "%02x".format(it) }
        if (r.sha256 != null && !hex.equals(r.sha256, ignoreCase = true)) { file.delete(); null } else file
    }.getOrNull()

    fun install(context: Context, apk: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", apk)
        context.startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
