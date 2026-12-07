package com.netgician.gardenplan

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings as AndroidSettings
import android.widget.Toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/*
 * Updates come from this repo's GitHub Releases. The release asset is named garden-plan.apk
 * and the tag is vX.Y.Z. Nothing else in the app touches the network.
 */
object Updater {
    const val REPO = "netgician/garden-plan"
    private const val LATEST = "https://api.github.com/repos/$REPO/releases/latest"
    const val ASSET = "garden-plan.apk"

    /** v1.2.3 -> 10203. Matches versionCode in app/build.gradle.kts. */
    fun versionCode(tag: String): Int? {
        val parts = tag.trim().removePrefix("v").split(".")
        if (parts.size != 3) return null
        val n = parts.map { it.toIntOrNull() ?: return null }
        if (n[0] !in 0..20000 || n[1] !in 0..99 || n[2] !in 0..99) return null
        return n[0] * 10000 + n[1] * 100 + n[2]
    }

    fun parseLatest(json: String): UpdateInfo? {
        val o = Json.parseToJsonElement(json).jsonObject
        val tag = o["tag_name"]?.jsonPrimitive?.content ?: return null
        val code = versionCode(tag) ?: return null
        val url = o["assets"]?.jsonArray?.firstNotNullOfOrNull { a ->
            val ao = a as? JsonObject ?: return@firstNotNullOfOrNull null
            if (ao["name"]?.jsonPrimitive?.content == ASSET) ao["browser_download_url"]?.jsonPrimitive?.content else null
        } ?: return null
        return UpdateInfo(tag, code, url)
    }

    /** A saved "update available" notice only counts while it is newer than the installed build. */
    fun stillNewer(saved: UpdateInfo?, installedCode: Int): UpdateInfo? =
        saved?.takeIf { it.versionCode > installedCode }

    /** Returns the newest release if it is newer than this build, null if up to date. Throws on network errors. */
    suspend fun check(installedCode: Int): UpdateInfo? = withContext(Dispatchers.IO) {
        val conn = (URL(LATEST).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000; readTimeout = 15_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "GardenPlan-Android")
        }
        try {
            when (conn.responseCode) {
                404 -> null // no releases yet
                200 -> parseLatest(conn.inputStream.bufferedReader().use { it.readText() })?.takeIf { it.versionCode > installedCode }
                else -> throw java.io.IOException("GitHub answered ${conn.responseCode}")
            }
        } finally {
            conn.disconnect()
        }
    }

    suspend fun download(context: Context, url: String, onProgress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val out = File(context.cacheDir, ASSET)
        var conn = URL(url).openConnection() as HttpURLConnection
        conn.instanceFollowRedirects = true
        conn.setRequestProperty("User-Agent", "GardenPlan-Android")
        // GitHub sends release downloads through a redirect to another host.
        var hops = 0
        while (conn.responseCode in 301..308 && hops < 5) {
            val next = conn.getHeaderField("Location")
            conn.disconnect()
            conn = URL(next).openConnection() as HttpURLConnection
            conn.setRequestProperty("User-Agent", "GardenPlan-Android")
            hops++
        }
        if (conn.responseCode != 200) throw java.io.IOException("Download failed (${conn.responseCode})")
        val total = conn.contentLengthLong
        conn.inputStream.use { input ->
            out.outputStream().use { output ->
                val buf = ByteArray(64 * 1024)
                var done = 0L
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    output.write(buf, 0, n)
                    done += n
                    if (total > 0) onProgress(done.toFloat() / total)
                }
            }
        }
        conn.disconnect()
        out
    }

    fun canInstall(context: Context): Boolean = context.packageManager.canRequestPackageInstalls()

    fun openInstallPermission(context: Context) {
        context.startActivity(
            Intent(AndroidSettings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    fun install(context: Context, apk: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            session.openWrite("base.apk", 0, apk.length()).use { out ->
                apk.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            val intent = Intent(context, InstallReceiver::class.java)
            val pi = PendingIntent.getBroadcast(context, 3, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
            session.commit(pi.intentSender)
        }
    }
}

class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
                context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            PackageInstaller.STATUS_SUCCESS -> Unit
            else -> {
                val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "Update didn't install."
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            }
        }
    }
}
