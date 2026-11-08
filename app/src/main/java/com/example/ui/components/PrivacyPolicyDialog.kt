package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NoPhotography
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun PrivacyPolicyDialog(onDismiss: () -> Unit) {
  val scrollState = rememberScrollState()

  AlertDialog(
    onDismissRequest = onDismiss,
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 16.dp)
      .testTag("dialog_privacy_policy"),
    title = {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
      ) {
        Box(
          modifier = Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF0284C7).copy(alpha = 0.2f)),
          contentAlignment = Alignment.Center
        ) {
          Icon(
            imageVector = Icons.Default.Shield,
            contentDescription = "Ikon Keamanan",
            tint = Color(0xFF42AFFF),
            modifier = Modifier.size(24.dp)
          )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column {
          Text(
            text = "Kebijakan Privasi",
            fontWeight = FontWeight.ExtraBold,
            fontSize = 18.sp,
            color = Color.White
          )
          Text(
            text = "Siswa SMP 13+ • Didampingi Guru & Orang Tua",
            fontSize = 11.sp,
            color = Color(0xFF94A3B8)
          )
        }
      }
    },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 420.dp)
          .verticalScroll(scrollState)
      ) {
        Text(
          text = "Transformath adalah media belajar AR Matematika untuk siswa SMP. Kami menjaga privasi siswa dan menjelaskan secara terbuka data apa saja yang digunakan aplikasi.",
          fontSize = 12.sp,
          color = Color(0xFFD6E0EF),
          lineHeight = 17.sp
        )

        Spacer(modifier = Modifier.height(14.dp))

        PrivacySectionItem(
          icon = Icons.Default.School,
          iconTint = Color(0xFFFFC233),
          title = "1. Untuk Siswa SMP (13+) dengan Pendampingan",
          description = "• Transformath ditujukan untuk siswa SMP berusia 13 tahun ke atas.\n• Digunakan dengan pendampingan guru di sekolah dan orang tua/wali di rumah saat mengerjakan latihan.\n• Siswa di bawah 13 tahun hanya boleh menggunakan dengan izin dan pendampingan langsung orang tua/wali atau guru."
        )

        Spacer(modifier = Modifier.height(10.dp))

        PrivacySectionItem(
          icon = Icons.Default.Lock,
          iconTint = Color(0xFF34D399),
          title = "2. Tanpa Akun & Tanpa Data Pribadi",
          description = "• Tidak ada pendaftaran atau login.\n• Kami TIDAK mengumpulkan nama, sekolah, email, nomor telepon, foto, lokasi GPS, kontak, maupun ID iklan."
        )

        Spacer(modifier = Modifier.height(10.dp))

        PrivacySectionItem(
          icon = Icons.Default.CameraAlt,
          iconTint = Color(0xFF42AFFF),
          title = "3. Kamera & Pemindaian QR",
          description = "• Kamera hanya untuk menampilkan AR dan memindai QR modul.\n• Semua diproses langsung di perangkat: tidak direkam, tidak disimpan, tidak diunggah.\n• Pindai dari Galeri hanya membaca satu gambar yang Anda pilih, lalu tidak disimpan.\n• Di HP yang mendukung, AR memakai Google Play Services for AR (ARCore) dari Google, yang tunduk pada Kebijakan Privasi Google."
        )

        Spacer(modifier = Modifier.height(10.dp))

        PrivacySectionItem(
          icon = Icons.Default.Security,
          iconTint = Color(0xFF8ABAFF),
          title = "4. Offline & Riwayat Pengerjaan",
          description = "• Aplikasi berjalan sepenuhnya OFFLINE: tidak ada database online, server, atau akun.\n• Semua permintaan internet dari modul AR diblokir, jadi tidak ada data yang keluar dari HP.\n• Riwayat pengerjaan (modul, level, benar/salah, skor, waktu) hanya disimpan di HP dan bisa dihapus di menu Riwayat Pengerjaan."
        )

        Spacer(modifier = Modifier.height(10.dp))

        PrivacySectionItem(
          icon = Icons.Default.School,
          iconTint = Color(0xFFFFC233),
          title = "5. Peran Guru & Orang Tua/Wali",
          description = "• Dampingi saat memberi izin kamera.\n• Pastikan area AR aman (lantai/meja lapang, jauh dari tangga atau jalan).\n• Atur waktu layar, diskusikan soal, dan pantau kemajuan lewat menu Riwayat Pengerjaan."
        )

        Spacer(modifier = Modifier.height(10.dp))

        PrivacySectionItem(
          icon = Icons.Default.Email,
          iconTint = Color(0xFF42AFFF),
          title = "6. Hak Anda & Kontak",
          description = "• Cabut izin kamera atau hapus riwayat/data lokal kapan saja lewat menu Riwayat atau Pengaturan Android, atau uninstal aplikasi.\n• Pertanyaan privasi via email:\nlinggadhani79@gmail.com"
        )

        Spacer(modifier = Modifier.height(12.dp))

        Box(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF06204F))
            .padding(8.dp)
        ) {
          Text(
            text = "Versi 4.1 • Berlaku sejak 9 November 2026\nKebijakan lengkap tersedia di menu Kebijakan Privasi Beranda",
            fontSize = 10.sp,
            color = Color(0xFF94A3B8),
            lineHeight = 14.sp
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = onDismiss,
        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF42AFFF)),
        modifier = Modifier.testTag("btn_close_privacy_policy")
      ) {
        Text("Tutup", color = Color(0xFF06204F), fontWeight = FontWeight.Bold)
      }
    },
    containerColor = Color(0xFF0F2350)
  )
}

@Composable
private fun PrivacySectionItem(
  icon: ImageVector,
  iconTint: Color,
  title: String,
  description: String
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 4.dp),
    verticalAlignment = Alignment.Top
  ) {
    Box(
      modifier = Modifier
        .size(28.dp)
        .clip(CircleShape)
        .background(iconTint.copy(alpha = 0.15f)),
      contentAlignment = Alignment.Center
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = iconTint,
        modifier = Modifier.size(16.dp)
      )
    }
    Spacer(modifier = Modifier.width(10.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        fontSize = 12.5.sp,
        fontWeight = FontWeight.Bold,
        color = Color.White
      )
      Spacer(modifier = Modifier.height(2.dp))
      Text(
        text = description,
        fontSize = 11.sp,
        color = Color(0xFF94A3B8),
        lineHeight = 15.sp
      )
    }
  }
}
