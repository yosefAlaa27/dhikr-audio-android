package com.dhikr.audio.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

/**
 * Manages user-added custom Dhikr audio files (imported from device storage or recorded in-app).
 * Files are stored privately inside `filesDir/custom_adhkar/` so no external storage permission
 * is ever needed across Android 5.0 (API 21) through Android 15 (API 35).
 */
class CustomDhikrStore(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val audioDir = File(appContext.filesDir, DIR_NAME).apply { mkdirs() }

    fun getCustomItems(): List<DhikrItem> {
        val raw = prefs.getString(KEY_CUSTOM_ITEMS, null) ?: return emptyList()
        val result = mutableListOf<DhikrItem>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id")
                val title = obj.optString("title")
                val path = obj.optString("path")
                val written = obj.optString("writtenText", "")
                val subtitle = obj.optString("subtitle", "ذكر مخصص")
                val hasAudioFile = path.isNotBlank() && File(path).exists()
                val hasWritten = written.isNotBlank()
                if (id.isNotBlank() && title.isNotBlank() && (hasAudioFile || hasWritten)) {
                    result.add(
                        DhikrItem(
                            id = id,
                            title = title,
                            subtitle = subtitle,
                            rawResId = null,
                            customFilePath = if (hasAudioFile) path else null,
                            writtenText = if (hasWritten) written else null,
                            defaultSelected = false
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed reading custom adhkar JSON", e)
        }
        return result
    }

    fun createRecordingTargetFile(): File {
        audioDir.mkdirs()
        return File(audioDir, "rec_${System.currentTimeMillis()}.m4a")
    }

    fun saveRecordedItem(title: String, file: File): DhikrItem {
        val id = "custom_${System.currentTimeMillis()}"
        val item = DhikrItem(
            id = id,
            title = title.trim(),
            subtitle = "تسجيل صوتي مخصص",
            rawResId = null,
            customFilePath = file.absolutePath,
            defaultSelected = false
        )
        val updated = listOf(item) + getCustomItems()
        persist(updated)
        return item
    }

    fun importFromUri(uri: Uri, title: String): DhikrItem? {
        return try {
            audioDir.mkdirs()
            val ext = guessExtension(uri)
            val id = "custom_${System.currentTimeMillis()}"
            val target = File(audioDir, "$id.$ext")
            appContext.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(target).use { output ->
                    input.copyTo(output)
                }
            } ?: return null

            if (target.length() < 512L) {
                target.delete()
                return null
            }

            val item = DhikrItem(
                id = id,
                title = title.trim(),
                subtitle = "ملف صوتي مضاف من الجهاز",
                rawResId = null,
                customFilePath = target.absolutePath,
                defaultSelected = false
            )
            val updated = listOf(item) + getCustomItems()
            persist(updated)
            item
        } catch (e: Exception) {
            Log.e(TAG, "Failed importing custom audio URI", e)
            null
        }
    }

    fun saveWrittenItem(text: String): DhikrItem {
        val clean = text.trim()
        val id = "written_${System.currentTimeMillis()}"
        val item = DhikrItem(
            id = id,
            title = clean,
            subtitle = "ذكر / دعاء مكتوب",
            rawResId = null,
            customFilePath = null,
            writtenText = clean,
            defaultSelected = false
        )
        val updated = listOf(item) + getCustomItems()
        persist(updated)
        return item
    }

    fun deleteCustomItem(id: String): Boolean {
        val current = getCustomItems()
        val target = current.firstOrNull { it.id == id } ?: return false
        target.customFilePath?.let { path ->
            try {
                File(path).delete()
            } catch (_: Exception) {
            }
        }
        persist(current.filterNot { it.id == id })
        return true
    }

    fun queryDisplayName(uri: Uri): String {
        try {
            appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val rawName = cursor.getString(0) ?: return ""
                        return rawName.substringBeforeLast('.').trim()
                    }
                }
        } catch (_: Exception) {
        }
        return ""
    }

    private fun guessExtension(uri: Uri): String {
        val mime = appContext.contentResolver.getType(uri)?.lowercase() ?: ""
        return when {
            mime.contains("mpeg") || mime.contains("mp3") -> "mp3"
            mime.contains("mp4") || mime.contains("m4a") || mime.contains("aac") -> "m4a"
            mime.contains("ogg") -> "ogg"
            mime.contains("wav") -> "wav"
            else -> "mp3"
        }
    }

    private fun persist(items: List<DhikrItem>) {
        val arr = JSONArray()
        for (it in items) {
            val obj = JSONObject()
            obj.put("id", it.id)
            obj.put("title", it.title)
            obj.put("subtitle", it.subtitle)
            obj.put("path", it.customFilePath ?: "")
            obj.put("writtenText", it.writtenText ?: "")
            arr.put(obj)
        }
        prefs.edit().putString(KEY_CUSTOM_ITEMS, arr.toString()).apply()
    }

    companion object {
        private const val TAG = "CustomDhikrStore"
        private const val PREFS_NAME = "dhikr_audio_prefs"
        private const val KEY_CUSTOM_ITEMS = "custom_dhikr_items_json"
        private const val DIR_NAME = "custom_adhkar"
    }
}
