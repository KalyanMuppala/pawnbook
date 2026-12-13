package app.pawnbook.util

import android.content.Context
import android.net.Uri
import app.pawnbook.data.BackupData
import app.pawnbook.data.Repository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** A backup is a single .zip: data.json plus a photos folder. Import replaces everything. */
object Backup {
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true; encodeDefaults = true }

    suspend fun export(context: Context, repo: Repository, target: Uri): Int = withContext(Dispatchers.IO) {
        val data = repo.exportAll()
        var photoCount = 0
        context.contentResolver.openOutputStream(target)!!.use { raw ->
            ZipOutputStream(raw.buffered()).use { zip ->
                zip.putNextEntry(ZipEntry("data.json"))
                zip.write(json.encodeToString(data).toByteArray())
                zip.closeEntry()
                photoDir(context).listFiles()?.forEach { f ->
                    zip.putNextEntry(ZipEntry("photos/${f.name}"))
                    f.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                    photoCount++
                }
            }
        }
        data.loans.size
    }

    suspend fun import(context: Context, repo: Repository, source: Uri): Int = withContext(Dispatchers.IO) {
        var data: BackupData? = null
        val staging = File(context.cacheDir, "restore").apply { deleteRecursively(); mkdirs() }
        context.contentResolver.openInputStream(source)!!.use { raw ->
            ZipInputStream(raw.buffered()).use { zip ->
                var e = zip.nextEntry
                while (e != null) {
                    when {
                        e.name == "data.json" -> data = json.decodeFromString(BackupData.serializer(), zip.readBytes().decodeToString())
                        e.name.startsWith("photos/") && !e.isDirectory -> {
                            // Flatten and sanitise the name to prevent zip-slip.
                            val safe = File(e.name).name
                            File(staging, safe).outputStream().use { zip.copyTo(it) }
                        }
                    }
                    zip.closeEntry()
                    e = zip.nextEntry
                }
            }
        }
        val d = data ?: error("This file is not a PawnBook backup")
        repo.replaceAll(d)
        staging.listFiles()?.forEach { it.copyTo(photoFile(context, it.name), overwrite = true) }
        staging.deleteRecursively()
        d.loans.size
    }
}
