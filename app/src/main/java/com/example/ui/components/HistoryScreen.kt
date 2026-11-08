package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.HighlightOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.AttemptRecord
import com.example.data.ModuleProgressSummary
import com.example.data.ProgressRepository
import com.example.model.ARModule
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val HNavy = Color(0xFF0A3277)
private val HNavyDeep = Color(0xFF06204F)
private val HBlue = Color(0xFF155FD6)
private val HSoft = Color(0xFFE6F1FF)
private val HText = Color(0xFF0A2463)
private val HMuted = Color(0xFF5E7194)
private val HYellow = Color(0xFFFFC233)
private val HGreen = Color(0xFF16A34A)
private val HRed = Color(0xFFDC2626)

/**
 * Layar Riwayat Pengerjaan: ringkasan kemajuan tiap modul AR dan daftar setiap
 * jawaban yang pernah diperiksa. Semua data dibaca dari penyimpanan OFFLINE di HP.
 */
@Composable
fun HistoryScreen(onDismiss: () -> Unit) {
  val context = LocalContext.current
  val version by ProgressRepository.version
  val records = remember(version) { ProgressRepository.loadAll(context) }
  val summaries = remember(records) { ProgressRepository.summarize(records) }
  var filter by remember { mutableStateOf<ARModule?>(null) }
  var confirmClear by remember { mutableStateOf(false) }
  val shown = if (filter == null) records else records.filter { it.module == filter }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .background(HSoft)
        .testTag("history_screen")
    ) {
      // Header
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .background(HNavy)
          .statusBarsPadding()
          .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Box(
          modifier = Modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.14f))
            .clickable(onClick = onDismiss)
            .testTag("btn_history_back"),
          contentAlignment = Alignment.Center
        ) {
          Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali", tint = Color.White)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
          Text("Riwayat Pengerjaan", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
          Text(
            "Tersimpan offline di HP ini • ${records.size} jawaban",
            color = Color.White.copy(alpha = 0.8f),
            fontSize = 11.5.sp
          )
        }
        if (records.isNotEmpty()) {
          Box(
            modifier = Modifier
              .size(42.dp)
              .clip(CircleShape)
              .background(Color.White.copy(alpha = 0.14f))
              .clickable { confirmClear = true }
              .testTag("btn_history_clear"),
            contentAlignment = Alignment.Center
          ) {
            Icon(Icons.Default.DeleteOutline, contentDescription = "Hapus riwayat", tint = Color.White)
          }
        }
      }

      LazyColumn(
        modifier = Modifier
          .fillMaxWidth()
          .weight(1f),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
          start = 14.dp, end = 14.dp, top = 14.dp, bottom = 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        item {
          Text("Kemajuan per Modul", color = HText, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
        }
        items(summaries, key = { "sum_${it.module.id}" }) { summary ->
          ModuleSummaryCard(
            summary = summary,
            selected = filter == summary.module,
            onClick = { filter = if (filter == summary.module) null else summary.module }
          )
        }

        item {
          Spacer(Modifier.height(4.dp))
          Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
              text = "Daftar Jawaban",
              color = HText,
              fontSize = 15.sp,
              fontWeight = FontWeight.ExtraBold,
              modifier = Modifier.weight(1f)
            )
          }
          Spacer(Modifier.height(6.dp))
          FilterChips(selected = filter, onSelect = { filter = it })
        }

        if (shown.isEmpty()) {
          item {
            EmptyHistory()
          }
        } else {
          items(shown, key = { "${it.timestamp}_${it.module.id}_${it.level}" }) { record ->
            AttemptRow(record)
          }
        }
      }

      Text(
        text = "Riwayat hanya disimpan di perangkat ini, tidak dikirim ke internet.",
        color = HMuted,
        fontSize = 10.5.sp,
        modifier = Modifier
          .fillMaxWidth()
          .background(Color.White)
          .navigationBarsPadding()
          .padding(horizontal = 14.dp, vertical = 8.dp)
      )
    }
  }

  if (confirmClear) {
    AlertDialog(
      onDismissRequest = { confirmClear = false },
      title = { Text("Hapus semua riwayat?", fontWeight = FontWeight.Bold) },
      text = {
        Text("Seluruh catatan pengerjaan di HP ini akan dihapus dan tidak dapat dikembalikan.")
      },
      confirmButton = {
        Button(
          onClick = {
            ProgressRepository.clear(context)
            confirmClear = false
          },
          colors = ButtonDefaults.buttonColors(containerColor = HRed)
        ) { Text("Hapus", color = Color.White, fontWeight = FontWeight.Bold) }
      },
      dismissButton = {
        TextButton(onClick = { confirmClear = false }) { Text("Batal") }
      }
    )
  }
}

@Composable
private fun ModuleSummaryCard(
  summary: ModuleProgressSummary,
  selected: Boolean,
  onClick: () -> Unit
) {
  val label = ProgressRepository.levelLabel(summary.module)
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(18.dp))
      .background(Color.White)
      .border(if (selected) 2.dp else 1.dp, if (selected) HBlue else Color(0xFFD6E0EF), RoundedCornerShape(18.dp))
      .clickable(onClick = onClick)
      .padding(12.dp)
      .testTag("history_summary_${summary.module.id}")
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Box(
        modifier = Modifier
          .size(40.dp)
          .clip(RoundedCornerShape(12.dp))
          .background(HSoft),
        contentAlignment = Alignment.Center
      ) { Text(summary.module.icon, fontSize = 20.sp) }
      Spacer(Modifier.width(10.dp))
      Column(Modifier.weight(1f)) {
        Text(summary.module.title, color = HText, fontSize = 14.5.sp, fontWeight = FontWeight.ExtraBold)
        Text(
          text = when {
            summary.attempts == 0 -> "Belum dikerjakan"
            summary.totalLevels > 0 -> "$label tertinggi: ${summary.highestLevel} dari ${summary.totalLevels}"
            else -> "$label tertinggi: ${summary.highestLevel}"
          },
          color = HMuted,
          fontSize = 11.5.sp
        )
      }
      if (summary.completed) {
        Row(
          modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(HYellow)
            .padding(horizontal = 8.dp, vertical = 3.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = HNavyDeep, modifier = Modifier.size(14.dp))
          Spacer(Modifier.width(3.dp))
          Text("Selesai", color = HNavyDeep, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
        }
      }
    }

    if (summary.attempts > 0) {
      Spacer(Modifier.height(10.dp))
      val progress = if (summary.totalLevels > 0) {
        (summary.levelsCleared.toFloat() / summary.totalLevels).coerceIn(0f, 1f)
      } else {
        summary.accuracyPercent / 100f
      }
      LinearProgressIndicator(
        progress = { progress },
        modifier = Modifier
          .fillMaxWidth()
          .height(8.dp)
          .clip(RoundedCornerShape(50)),
        color = HBlue,
        trackColor = Color(0xFFDCEBFF)
      )
      Spacer(Modifier.height(8.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        StatPill("${summary.attempts}x dicoba")
        StatPill("${summary.correct} benar")
        StatPill("Ketepatan ${summary.accuracyPercent}%")
        if (summary.totalLevels > 0) StatPill("${summary.levelsCleared}/${summary.totalLevels} $label lulus")
      }
    }
  }
}

@Composable
private fun StatPill(text: String) {
  Text(
    text = text,
    color = HNavy,
    fontSize = 10.sp,
    fontWeight = FontWeight.Bold,
    maxLines = 1,
    modifier = Modifier
      .clip(RoundedCornerShape(50))
      .background(Color(0xFFEEF5FF))
      .padding(horizontal = 7.dp, vertical = 3.dp)
  )
}

@Composable
private fun FilterChips(selected: ARModule?, onSelect: (ARModule?) -> Unit) {
  Row(
    modifier = Modifier.horizontalScroll(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    val options: List<Pair<ARModule?, String>> =
      listOf<Pair<ARModule?, String>>(null to "Semua") +
        ARModule.interactiveModules.map { it to "${it.icon} ${it.title.removeSuffix(" AR")}" }
    options.forEach { (module, label) ->
      val active = module == selected
      Text(
        text = label,
        color = if (active) Color.White else HNavy,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
          .clip(RoundedCornerShape(50))
          .background(if (active) HBlue else Color.White)
          .border(1.dp, if (active) HBlue else Color(0xFFB9D6FF), RoundedCornerShape(50))
          .clickable { onSelect(module) }
          .padding(horizontal = 12.dp, vertical = 7.dp)
      )
    }
  }
}

@Composable
private fun AttemptRow(record: AttemptRecord) {
  val label = ProgressRepository.levelLabel(record.module)
  val dateFormat = remember { SimpleDateFormat("d MMM yyyy, HH:mm", Locale("id", "ID")) }
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(16.dp))
      .background(Color.White)
      .padding(12.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Icon(
      imageVector = if (record.correct) Icons.Default.CheckCircle else Icons.Default.HighlightOff,
      contentDescription = if (record.correct) "Benar" else "Salah",
      tint = if (record.correct) HGreen else HRed,
      modifier = Modifier.size(28.dp)
    )
    Spacer(Modifier.width(10.dp))
    Column(Modifier.weight(1f)) {
      val levelText = buildString {
        append("${record.module.icon} ${record.module.title.removeSuffix(" AR")} • $label ${record.level}")
        if (record.totalLevels > 0) append("/${record.totalLevels}")
      }
      Text(levelText, color = HText, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
      if (record.levelTitle.isNotBlank()) {
        Text(record.levelTitle, color = HMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
      val detail = listOfNotNull(
        record.answer.takeIf { it.isNotBlank() }?.let { "Jawaban: $it" },
        record.expected.takeIf { it.isNotBlank() && !record.correct }?.let { "Kunci: $it" },
        record.score?.let { s -> record.maxScore?.let { "Skor: $s/$it" } ?: "Skor: $s" },
        record.points?.let { if (it != 0) "Poin: ${if (it > 0) "+" else ""}$it" else null },
        record.difficulty.takeIf { it.isNotBlank() }?.let { "Tingkat: $it" }
      ).joinToString(" • ")
      if (detail.isNotBlank()) {
        Text(detail, color = HMuted, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
      }
      Text(
        text = dateFormat.format(Date(record.timestamp)) + modeLabel(record.mode),
        color = HMuted.copy(alpha = 0.85f),
        fontSize = 10.sp
      )
    }
    Text(
      text = if (record.correct) "Benar" else "Salah",
      color = if (record.correct) HGreen else HRed,
      fontSize = 12.sp,
      fontWeight = FontWeight.ExtraBold
    )
  }
}

private fun modeLabel(mode: String): String = when (mode) {
  "qr" -> " • Mode QR"
  "ar-besar" -> " • AR Besar"
  "kamera" -> " • Kamera AR"
  "3d" -> " • Mode 3D"
  else -> ""
}

@Composable
private fun EmptyHistory() {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(18.dp))
      .background(Color.White)
      .padding(24.dp),
    horizontalAlignment = Alignment.CenterHorizontally
  ) {
    Icon(Icons.Default.History, contentDescription = null, tint = HBlue, modifier = Modifier.size(40.dp))
    Spacer(Modifier.height(8.dp))
    Text("Belum ada riwayat", color = HText, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    Text(
      "Kerjakan soal di modul AR. Setiap jawaban yang diperiksa akan tercatat di sini.",
      color = HMuted,
      fontSize = 12.sp
    )
  }
}
