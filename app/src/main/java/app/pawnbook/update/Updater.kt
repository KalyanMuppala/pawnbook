package app.pawnbook.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import app.pawnbook.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.coroutineContext

data class UpdateInfo(val versionCode: Int, val versionName: String, val notes: String, val apkUrl: String)

/**
 * Self-update for the GitHub build: reads version.json from the latest GitHub release, downloads the APK and
 * hands it to Android's installer. Android only installs it if it is signed with the same key as this app.
 */
object Updater {
    private const val BASE = "https://github.com/KalyanMuppala/pawnbook/releases/latest/download"
    const val VERSION_URL = "$BASE/version.json"
    const val APK_URL = "$BASE/PawnBook.apk"

    val available: Boolean get() = BuildConfig.SELF_UPDATE

    /** Parses version.json; pure, unit-tested. */
    fun parse(body: String): UpdateInfo? {
        val o = runCatching { Json.parseToJsonElement(body) as? JsonObject }.getOrNull() ?: return null
        val code = (o["versionCode"] as? JsonPrimitive)?.intOrNull ?: return null
        return UpdateInfo(
            versionCode = code,
            versionName = (o["versionName"] as? JsonPrimitive)?.contentOrNull ?: code.toString(),
            notes = (o["notes"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
            apkUrl = (o["apk"] as? JsonPrimitive)?.contentOrNull ?: APK_URL,
        )
    }

    /** The newer version if there is one, null if this one is current. Throws on network problems. */
    suspend fun check(currentCode: Int = BuildConfig.VERSION_CODE): UpdateInfo? = withContext(Dispatchers.IO) {
        val c = open(VERSION_URL)
        try {
            if (c.responseCode !in 200..299) error("GitHub answered ${c.responseCode}")
            val info = parse(c.inputStream.bufferedReader().use { it.readText() }) ?: error("Couldn't read the update info")
            info.takeIf { it.versionCode > currentCode }
        } finally {
            c.disconnect()
        }
    }

    suspend fun download(context: Context, info: UpdateInfo, onProgress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        val part = File(dir, "PawnBook.apk.part")
        val c = open(info.apkUrl, readTimeoutMs = 60_000)
        try {
            if (c.responseCode !in 200..299) error("Download failed (${c.responseCode})")
            val total = c.contentLengthLong
            var done = 0L
            c.inputStream.use { input ->
                part.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        coroutineContext.ensureActive()
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        if (total > 0) onProgress(done.toFloat() / total)
                    }
                }
            }
        } finally {
            c.disconnect()
        }
        // Make sure it really is PawnBook before offering to install it.
        val pkg = context.packageManager.getPackageArchiveInfo(part.path, 0)
        if (pkg?.packageName != context.packageName) { part.delete(); error("The downloaded file isn't a PawnBook update") }
        File(dir, "PawnBook-${info.versionName}.apk").also { part.renameTo(it) }
    }

    /** Opens Android's installer, or first the "allow from this source" screen if PawnBook isn't allowed yet. */
    fun install(context: Context, apk: File): Boolean {
        if (Build.VERSION.SDK_INT >= 26 && !context.packageManager.canRequestPackageInstalls()) {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            return false
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", apk)
        context.startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        return true
    }

    private fun open(url: String, readTimeoutMs: Int = 15_000): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true // github.com -> release-assets.githubusercontent.com
            connectTimeout = 10_000
            readTimeout = readTimeoutMs
            setRequestProperty("User-Agent", "PawnBook/${BuildConfig.VERSION_NAME} (Android)")
            setRequestProperty("Cache-Control", "no-cache")
        }
}
