package com.example.data

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.mutableIntStateOf
import com.example.model.ARModule
import org.json.JSONArray
import org.json.JSONObject

/** Satu catatan pengerjaan soal (satu kali siswa memeriksa jawaban). */
data class AttemptRecord(
  val module: ARModule,
  val level: Int,
  val totalLevels: Int,
  val levelTitle: String,
  val correct: Boolean,
  val score: Int?,
  val maxScore: Int?,
  val points: Int?,
  val difficulty: String,
  val answer: String,
  val expected: String,
  val completed: Boolean,
  val mode: String,
  val timestamp: Long
)

/** Ringkasan kemajuan satu modul untuk layar Riwayat. */
data class ModuleProgressSummary(
  val module: ARModule,
  val attempts: Int,
  val correct: Int,
  val highestLevel: Int,
  val totalLevels: Int,
  val levelsCleared: Int,
  val completed: Boolean,
  val lastPlayed: Long?
) {
  val accuracyPercent: Int get() = if (attempts == 0) 0 else (correct * 100 / attempts)
}

/**
 * Penyimpanan riwayat pengerjaan secara OFFLINE di perangkat (SharedPreferences).
 * Tidak ada database online: data hanya ada di HP siswa dan ikut terhapus bila
 * data aplikasi dihapus atau aplikasi di-uninstal.
 */
object ProgressRepository {
  private const val PREFS = "transformath_riwayat"
  private const val KEY_ATTEMPTS = "attempts_v1"
  private const val MAX_RECORDS = 1000

  /** Bertambah setiap ada perubahan, agar layar Compose memuat ulang data. */
  val version = mutableIntStateOf(0)

  private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

  /** Label level sesuai istilah di masing-masing modul. */
  fun levelLabel(module: ARModule): String = when (module) {
    ARModule.KOORDINAT -> "Misi"
    ARModule.REFLEKSI -> "Tingkat"
    ARModule.TRANSLASI -> "Burung"
    ARModule.ROTASI -> "Level"
    ARModule.DILATASI -> "Soal"
    else -> "Level"
  }

  /** Jumlah level bawaan tiap modul (dipakai bila modul tidak melaporkannya). */
  private fun defaultTotalLevels(module: ARModule): Int = when (module) {
    ARModule.KOORDINAT, ARModule.REFLEKSI, ARModule.TRANSLASI, ARModule.DILATASI -> 5
    else -> 0 // Rotasi: level tidak terbatas (soal acak bertingkat)
  }

  private fun moduleFromId(id: String?): ARModule? =
    ARModule.interactiveModules.firstOrNull { it.id == id }

  /** Dipanggil dari JavaScript (thread latar belakang WebView). */
  @Synchronized
  fun record(context: Context, json: String) {
    runCatching {
      val incoming = JSONObject(json)
      val module = moduleFromId(incoming.optString("module")) ?: return
      val sanitized = JSONObject().apply {
        put("module", module.id)
        put("level", incoming.optInt("level", 0).coerceIn(0, 100_000))
        put("totalLevels", incoming.optInt("totalLevels", defaultTotalLevels(module)).coerceIn(0, 1000))
        put("levelTitle", incoming.optString("levelTitle", "").take(120))
        put("correct", incoming.optBoolean("correct", false))
        if (incoming.has("score")) put("score", incoming.optInt("score"))
        if (incoming.has("maxScore")) put("maxScore", incoming.optInt("maxScore"))
        if (incoming.has("points")) put("points", incoming.optInt("points"))
        put("difficulty", incoming.optString("difficulty", "").take(30))
        put("answer", incoming.optString("answer", "").take(80))
        put("expected", incoming.optString("expected", "").take(80))
        put("completed", incoming.optBoolean("completed", false))
        put("mode", incoming.optString("mode", "").take(20))
        put("timestamp", incoming.optLong("timestamp", System.currentTimeMillis()))
      }
      val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
      val array = runCatching { JSONArray(prefs.getString(KEY_ATTEMPTS, "[]")) }.getOrElse { JSONArray() }
      array.put(sanitized)
      val trimmed = if (array.length() > MAX_RECORDS) {
        JSONArray().also { out ->
          for (i in array.length() - MAX_RECORDS until array.length()) out.put(array.get(i))
        }
      } else {
        array
      }
      prefs.edit().putString(KEY_ATTEMPTS, trimmed.toString()).apply()
      mainHandler.post { version.intValue += 1 }
    }
  }

  fun loadAll(context: Context): List<AttemptRecord> {
    val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    val array = runCatching { JSONArray(prefs.getString(KEY_ATTEMPTS, "[]")) }.getOrElse { JSONArray() }
    val result = ArrayList<AttemptRecord>(array.length())
    for (i in 0 until array.length()) {
      val o = array.optJSONObject(i) ?: continue
      val module = moduleFromId(o.optString("module")) ?: continue
      result += AttemptRecord(
        module = module,
        level = o.optInt("level", 0),
        totalLevels = o.optInt("totalLevels", 0),
        levelTitle = o.optString("levelTitle", ""),
        correct = o.optBoolean("correct", false),
        score = if (o.has("score")) o.optInt("score") else null,
        maxScore = if (o.has("maxScore")) o.optInt("maxScore") else null,
        points = if (o.has("points")) o.optInt("points") else null,
        difficulty = o.optString("difficulty", ""),
        answer = o.optString("answer", ""),
        expected = o.optString("expected", ""),
        completed = o.optBoolean("completed", false),
        mode = o.optString("mode", ""),
        timestamp = o.optLong("timestamp", 0L)
      )
    }
    return result.sortedByDescending { it.timestamp }
  }

  fun summarize(records: List<AttemptRecord>): List<ModuleProgressSummary> =
    ARModule.interactiveModules.map { module ->
      val list = records.filter { it.module == module }
      val total = list.maxOfOrNull { it.totalLevels }?.takeIf { it > 0 } ?: defaultTotalLevels(module)
      ModuleProgressSummary(
        module = module,
        attempts = list.size,
        correct = list.count { it.correct },
        highestLevel = list.maxOfOrNull { it.level } ?: 0,
        totalLevels = total,
        levelsCleared = list.filter { it.correct }.map { it.level }.distinct().size,
        completed = list.any { it.completed },
        lastPlayed = list.maxOfOrNull { it.timestamp }
      )
    }

  fun clear(context: Context) {
    context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
      .edit().remove(KEY_ATTEMPTS).apply()
    version.intValue += 1
  }
}
