package io.github.shivytyahoo.glidetube.utils

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Saves the diagnostics report as a text file in Downloads, for a TV with no text editor to
 * paste a copied report into. Returns the name the file was actually saved under, which the
 * system may have changed when Downloads already held a file of that name, or null when the
 * report could not be saved.
 */
object DiagnosticsReportSaver {
    private const val MIME_TYPE = "text/plain"
    private val nameFormatter = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")

    suspend fun save(
        context: Context,
        report: String,
    ): String? =
        withContext(Dispatchers.IO) {
            try {
                val name = reportFileName(LocalDateTime.now())
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    saveToDownloadsCollection(context, name, report)
                } else {
                    saveToLegacyDownloads(context, name, report)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        }

    internal fun reportFileName(now: LocalDateTime): String = "YouGlideTube_Diagnostics_" + now.format(nameFormatter) + ".txt"

    /** [name], or the first "name (n).txt" variant that [exists] does not already claim. */
    internal fun uniqueFileName(
        name: String,
        exists: (String) -> Boolean,
    ): String {
        if (!exists(name)) return name
        val base = name.removeSuffix(".txt")
        var copy = 1
        while (exists("$base ($copy).txt")) copy++
        return "$base ($copy).txt"
    }

    /** The name read back from the system, falling back to the requested one when it says nothing. */
    internal fun savedDisplayName(
        queried: String?,
        requested: String,
    ): String = queried?.takeIf { it.isNotBlank() } ?: requested

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun saveToDownloadsCollection(
        context: Context,
        name: String,
        report: String,
    ): String? {
        val resolver = context.contentResolver
        val values =
            ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                put(MediaStore.Downloads.MIME_TYPE, MIME_TYPE)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
        try {
            val stream = resolver.openOutputStream(uri) ?: return deleteAndNull(context, uri)
            stream.use { it.write(report.toByteArray(Charsets.UTF_8)) }
            val published =
                resolver.update(
                    uri,
                    ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) },
                    null,
                    null,
                )
            if (published == 0) return deleteAndNull(context, uri)
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
        return savedDisplayName(queryDisplayName(context, uri), name)
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun queryDisplayName(
        context: Context,
        uri: Uri,
    ): String? =
        context.contentResolver
            .query(uri, arrayOf(MediaStore.Downloads.DISPLAY_NAME), null, null, null)
            ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }

    private fun deleteAndNull(
        context: Context,
        uri: Uri,
    ): String? {
        context.contentResolver.delete(uri, null, null)
        return null
    }

    private fun saveToLegacyDownloads(
        context: Context,
        name: String,
        report: String,
    ): String? {
        val granted =
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
                PackageManager.PERMISSION_GRANTED
        if (!granted) return null
        val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        if (!dir.exists() && !dir.mkdirs()) return null
        val fileName = uniqueFileName(name) { File(dir, it).exists() }
        val file = File(dir, fileName)
        file.writeText(report, Charsets.UTF_8)
        MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), arrayOf(MIME_TYPE), null)
        return fileName
    }
}
