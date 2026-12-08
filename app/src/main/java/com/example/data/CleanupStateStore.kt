package com.example.data

import android.content.Context
import com.example.model.CleanableFile
import com.example.model.FileCategory
import org.json.JSONArray
import org.json.JSONObject

class CleanupStateStore(context: Context) {

  private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  data class PersistedCleanupState(
    val isActive: Boolean = false,
    val totalCount: Int = 0,
    val processedCount: Int = 0,
    val deletedCount: Int = 0,
    val deletedBytes: Long = 0L,
    val failedCount: Int = 0,
    val pendingFiles: List<CleanableFile> = emptyList(),
    val deletedIds: Set<String> = emptySet(),
    val completedMessage: String? = null,
    val errorMessage: String? = null,
    val needsFinalRescan: Boolean = false,
  ) {
    val progress: Float
      get() =
        if (totalCount > 0) (processedCount.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f)
        else 0f
  }

  @Synchronized
  fun save(state: PersistedCleanupState) {
    val array = JSONArray()
    for (file in state.pendingFiles) {
      val obj =
        JSONObject().apply {
          put("id", file.id)
          put("name", file.name)
          put("folderPath", file.folderPath)
          put("sizeBytes", file.sizeBytes)
          put("lastModifiedEpochMs", file.lastModifiedEpochMs)
          put("category", file.category.name)
          put("mimeType", file.mimeType)
          put("contentUri", file.contentUri ?: JSONObject.NULL)
          put("isScreenshot", file.isScreenshot)
          put("isWhatsAppMedia", file.isWhatsAppMedia)
        }
      array.put(obj)
    }

    val deletedArray = JSONArray()
    for (id in state.deletedIds) {
      deletedArray.put(id)
    }

    prefs
      .edit()
      .putBoolean(KEY_ACTIVE, state.isActive)
      .putInt(KEY_TOTAL, state.totalCount)
      .putInt(KEY_PROCESSED, state.processedCount)
      .putInt(KEY_DELETED_COUNT, state.deletedCount)
      .putLong(KEY_DELETED_BYTES, state.deletedBytes)
      .putInt(KEY_FAILED_COUNT, state.failedCount)
      .putString(KEY_PENDING_JSON, array.toString())
      .putString(KEY_DELETED_IDS_JSON, deletedArray.toString())
      .putString(KEY_COMPLETED_MSG, state.completedMessage)
      .putString(KEY_ERROR_MSG, state.errorMessage)
      .putBoolean(KEY_NEEDS_RESCAN, state.needsFinalRescan)
      .apply()
  }

  @Synchronized
  fun load(): PersistedCleanupState {
    val pendingRaw = prefs.getString(KEY_PENDING_JSON, null)
    val pendingList =
      if (pendingRaw.isNullOrBlank()) {
        emptyList()
      } else {
        try {
          val arr = JSONArray(pendingRaw)
          buildList(arr.length()) {
            for (i in 0 until arr.length()) {
              val obj = arr.getJSONObject(i)
              val catName = obj.optString("category", FileCategory.OTHER.name)
              val cat =
                runCatching { FileCategory.valueOf(catName) }.getOrDefault(FileCategory.OTHER)
              val rawUri =
                if (obj.isNull("contentUri")) null else obj.optString("contentUri").ifBlank { null }
              add(
                CleanableFile(
                  id = obj.getString("id"),
                  name = obj.optString("name", "Archivo"),
                  folderPath = obj.optString("folderPath", ""),
                  sizeBytes = obj.optLong("sizeBytes", 0L),
                  lastModifiedEpochMs = obj.optLong("lastModifiedEpochMs", 0L),
                  category = cat,
                  mimeType = obj.optString("mimeType", "application/octet-stream"),
                  contentUri = rawUri,
                  isScreenshot = obj.optBoolean("isScreenshot", false),
                  isWhatsAppMedia = obj.optBoolean("isWhatsAppMedia", false),
                )
              )
            }
          }
        } catch (_: Throwable) {
          emptyList()
        }
      }

    val deletedRaw = prefs.getString(KEY_DELETED_IDS_JSON, null)
    val deletedSet =
      if (deletedRaw.isNullOrBlank()) {
        emptySet()
      } else {
        try {
          val arr = JSONArray(deletedRaw)
          buildSet(arr.length()) {
            for (i in 0 until arr.length()) {
              add(arr.getString(i))
            }
          }
        } catch (_: Throwable) {
          emptySet()
        }
      }

    return PersistedCleanupState(
      isActive = prefs.getBoolean(KEY_ACTIVE, false),
      totalCount = prefs.getInt(KEY_TOTAL, 0),
      processedCount = prefs.getInt(KEY_PROCESSED, 0),
      deletedCount = prefs.getInt(KEY_DELETED_COUNT, 0),
      deletedBytes = prefs.getLong(KEY_DELETED_BYTES, 0L),
      failedCount = prefs.getInt(KEY_FAILED_COUNT, 0),
      pendingFiles = pendingList,
      deletedIds = deletedSet,
      completedMessage = prefs.getString(KEY_COMPLETED_MSG, null),
      errorMessage = prefs.getString(KEY_ERROR_MSG, null),
      needsFinalRescan = prefs.getBoolean(KEY_NEEDS_RESCAN, false),
    )
  }

  @Synchronized
  fun clearCompletedFlags() {
    prefs
      .edit()
      .putString(KEY_COMPLETED_MSG, null)
      .putString(KEY_ERROR_MSG, null)
      .putBoolean(KEY_NEEDS_RESCAN, false)
      .putString(KEY_DELETED_IDS_JSON, "[]")
      .apply()
  }

  @Synchronized
  fun clearAll() {
    prefs.edit().clear().apply()
  }

  companion object {
    private const val PREFS_NAME = "clean_anthi_cleanup_state"
    private const val KEY_ACTIVE = "is_active"
    private const val KEY_TOTAL = "total_count"
    private const val KEY_PROCESSED = "processed_count"
    private const val KEY_DELETED_COUNT = "deleted_count"
    private const val KEY_DELETED_BYTES = "deleted_bytes"
    private const val KEY_FAILED_COUNT = "failed_count"
    private const val KEY_PENDING_JSON = "pending_files_json"
    private const val KEY_DELETED_IDS_JSON = "deleted_ids_json"
    private const val KEY_COMPLETED_MSG = "completed_msg"
    private const val KEY_ERROR_MSG = "error_msg"
    private const val KEY_NEEDS_RESCAN = "needs_final_rescan"
  }
}
