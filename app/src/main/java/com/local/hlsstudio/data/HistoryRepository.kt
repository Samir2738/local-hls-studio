package com.local.hlsstudio.data

import android.content.Context
import android.net.Uri
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.local.hlsstudio.data.model.ExportHistoryEntry
import com.local.hlsstudio.data.model.ExportedFileInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URI

private val Context.studioDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "local_hls_studio_prefs",
)

/**
 * Lightweight DataStore persistence for theme preference, HD+ unlock credits, and completed export history.
 * Avoids Room/KSP build complexity while remaining coroutine-safe and survives process death.
 */
object HistoryRepository {
    private val KEY_DARK_THEME = booleanPreferencesKey("dark_theme")
    private val KEY_EXPORT_HISTORY = stringPreferencesKey("export_history_json")
    private val KEY_NOTIFICATION_RATIONALE_SHOWN = booleanPreferencesKey("notification_rationale_shown")
    private val KEY_HD_UNLOCK_CREDITS = intPreferencesKey("hd_unlock_credits")
    private const val MAX_HISTORY_ENTRIES = 100

    fun darkThemeFlow(context: Context): Flow<Boolean> =
        context.applicationContext.studioDataStore.data.map { prefs ->
            prefs[KEY_DARK_THEME] ?: true // Dark studio mode by default
        }

    suspend fun setDarkTheme(context: Context, isDark: Boolean) {
        context.applicationContext.studioDataStore.edit { prefs ->
            prefs[KEY_DARK_THEME] = isDark
        }
    }

    fun notificationRationaleShownFlow(context: Context): Flow<Boolean> =
        context.applicationContext.studioDataStore.data.map { prefs ->
            prefs[KEY_NOTIFICATION_RATIONALE_SHOWN] ?: false
        }

    suspend fun markNotificationRationaleShown(context: Context) {
        context.applicationContext.studioDataStore.edit { prefs ->
            prefs[KEY_NOTIFICATION_RATIONALE_SHOWN] = true
        }
    }

    fun hdUnlockCreditsFlow(context: Context): Flow<Int> =
        context.applicationContext.studioDataStore.data.map { prefs ->
            (prefs[KEY_HD_UNLOCK_CREDITS] ?: 0).coerceAtLeast(0)
        }

    suspend fun grantHdUnlockCredit(context: Context) {
        context.applicationContext.studioDataStore.edit { prefs ->
            val current = (prefs[KEY_HD_UNLOCK_CREDITS] ?: 0).coerceAtLeast(0)
            prefs[KEY_HD_UNLOCK_CREDITS] = current + 1
        }
    }

    suspend fun consumeHdUnlockCredit(context: Context) {
        context.applicationContext.studioDataStore.edit { prefs ->
            val current = (prefs[KEY_HD_UNLOCK_CREDITS] ?: 0).coerceAtLeast(0)
            prefs[KEY_HD_UNLOCK_CREDITS] = (current - 1).coerceAtLeast(0)
        }
    }

    fun historyFlow(context: Context): Flow<List<ExportHistoryEntry>> =
        context.applicationContext.studioDataStore.data.map { prefs ->
            val raw = prefs[KEY_EXPORT_HISTORY].orEmpty()
            decodeHistory(raw)
        }

    suspend fun addEntry(context: Context, entry: ExportHistoryEntry) {
        context.applicationContext.studioDataStore.edit { prefs ->
            val existing = decodeHistory(prefs[KEY_EXPORT_HISTORY].orEmpty())
            val updated = (listOf(entry) + existing.filterNot { it.id == entry.id })
                .take(MAX_HISTORY_ENTRIES)
            prefs[KEY_EXPORT_HISTORY] = encodeHistory(updated)
        }
    }

    suspend fun removeEntry(context: Context, entryId: String) {
        context.applicationContext.studioDataStore.edit { prefs ->
            val existing = decodeHistory(prefs[KEY_EXPORT_HISTORY].orEmpty())
            val updated = existing.filterNot { it.id == entryId }
            prefs[KEY_EXPORT_HISTORY] = encodeHistory(updated)
        }
    }

    /**
     * Checks whether each exported file still exists on disk / in MediaStore.
     */
    suspend fun filterExistingEntries(
        context: Context,
        entries: List<ExportHistoryEntry>,
    ): Map<String, Set<String>> = withContext(Dispatchers.IO) {
        entries.associate { entry ->
            val existingNames = entry.files
                .filter { fileExists(context, it.uriString) }
                .map { it.fileName }
                .toSet()
            entry.id to existingNames
        }
    }

    /**
     * Deletes exported MediaStore/file entries associated with [entry], then removes it from history.
     */
    suspend fun deleteFilesAndEntry(context: Context, entry: ExportHistoryEntry): Int =
        withContext(Dispatchers.IO) {
            var deletedCount = 0
            for (file in entry.files) {
                val uriStr = file.uriString ?: continue
                val ok = runCatching {
                    val parsed = Uri.parse(uriStr)
                    when (parsed.scheme) {
                        "content" -> context.contentResolver.delete(parsed, null, null) > 0
                        "file" -> File(URI(uriStr)).delete()
                        else -> false
                    }
                }.getOrDefault(false)
                if (ok) deletedCount++
            }
            removeEntry(context, entry.id)
            deletedCount
        }

    private fun fileExists(context: Context, uriString: String?): Boolean {
        if (uriString.isNullOrBlank()) return false
        return runCatching {
            val uri = Uri.parse(uriString)
            when (uri.scheme) {
                "content" -> {
                    context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { true } ?: false
                }
                "file" -> File(URI(uriString)).exists()
                else -> false
            }
        }.getOrDefault(false)
    }

    internal fun encodeHistory(entries: List<ExportHistoryEntry>): String {
        val arr = JSONArray()
        for (entry in entries) {
            val obj = JSONObject()
                .put("id", entry.id)
                .put("outputId", entry.outputId)
                .put("createdAtEpochMs", entry.createdAtEpochMs)
                .put("elapsedMs", entry.elapsedMs)
                .put("outputFolder", entry.outputFolder)
                .put("hasHlsZip", entry.hasHlsZip)
                .put("totalSizeBytes", entry.totalSizeBytes)

            val qArr = JSONArray()
            entry.qualities.forEach { qArr.put(it) }
            obj.put("qualities", qArr)

            val fArr = JSONArray()
            for (f in entry.files) {
                val fo = JSONObject()
                    .put("fileName", f.fileName)
                    .put("relativeFolder", f.relativeFolder)
                    .put("sizeBytes", f.sizeBytes)
                    .put("mimeType", f.mimeType)
                    .put("uriString", f.uriString ?: JSONObject.NULL)
                fArr.put(fo)
            }
            obj.put("files", fArr)
            arr.put(obj)
        }
        return arr.toString()
    }

    internal fun decodeHistory(raw: String): List<ExportHistoryEntry> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val qualities = mutableListOf<String>()
                    val qArr = obj.optJSONArray("qualities")
                    if (qArr != null) {
                        for (q in 0 until qArr.length()) {
                            qArr.optString(q).takeIf { it.isNotBlank() }?.let(qualities::add)
                        }
                    }
                    val files = mutableListOf<ExportedFileInfo>()
                    val fArr = obj.optJSONArray("files")
                    if (fArr != null) {
                        for (f in 0 until fArr.length()) {
                            val fo = fArr.optJSONObject(f) ?: continue
                            val uriVal = if (fo.isNull("uriString")) null else fo.optString("uriString").takeIf { it.isNotBlank() }
                            files.add(
                                ExportedFileInfo(
                                    fileName = fo.optString("fileName"),
                                    relativeFolder = fo.optString("relativeFolder"),
                                    sizeBytes = fo.optLong("sizeBytes", 0L),
                                    mimeType = fo.optString("mimeType", "application/octet-stream"),
                                    uriString = uriVal,
                                ),
                            )
                        }
                    }
                    add(
                        ExportHistoryEntry(
                            id = obj.optString("id"),
                            outputId = obj.optString("outputId", "video"),
                            createdAtEpochMs = obj.optLong("createdAtEpochMs", 0L),
                            elapsedMs = obj.optLong("elapsedMs", 0L),
                            outputFolder = obj.optString("outputFolder"),
                            hasHlsZip = obj.optBoolean("hasHlsZip", false),
                            qualities = qualities,
                            totalSizeBytes = obj.optLong("totalSizeBytes", 0L),
                            files = files,
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}
