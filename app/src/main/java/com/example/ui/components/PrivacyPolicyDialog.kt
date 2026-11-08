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
            tint = Color(0xFF38BDF8),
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
            text = "Transformath • Perlindungan & Transparansi",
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
          text = "Transformath berkomitmen penuh untuk menjaga privasi dan keamanan pengguna, khususnya pelajar, pendidik, dan anak-anak. Dokumen ini menjelaskan bagaimana aplikasi beroperasi.",
          fontSize = 12.sp,
          color = Color(0xFFCBD5E1),
          lineHeight = 17.sp
        )

        Spacer(modifier = Modifier.height(14.dp))

        PrivacySectionItem(
          icon = Icons.Default.CameraAlt,
          iconTint = Color(0xFF38BDF8),
          title = "1. Akses & Pemrosesan Kamera (AR)",
          description = "• Izin CAMERA hanya digunakan untuk menampilkan feed dunia nyata sebagai latar objek 3D matematika dan mendeteksi permukaan/marker.\n• Seluruh pemrosesan citra kamera berlangsung secara langsung di perangkat (on-device realtime).\n• Kami TIDAK PERNAH merekam, menyimpan, menyiarkan, atau mengunggah rekaman kamera ke server eksternal apa pun."
        )

        Spacer(modifier = Modifier.height(10.dp))

        PrivacySectionItem(
          icon = Icons.Default.Lock,
          iconTint = Color(0xFF34D399),
          title = "2. Data Pribadi Pengguna",
          description = "• Transformath TIDAK MENGUMPULKAN data pribadi pengguna (seperti nama lengkap, nomor telepon, kontak, atau lokasi geografis presisi).\n• Aplikasi dapat digunakan sepenuhnya tanpa pendaftaran akun atau proses login eksternal."
        )

        Spacer(modifier = Modifier.height(10.dp))

        PrivacySectionItem(
          icon = Icons.Default.School,
          iconTint = Color(0xFFFBBF24),
          title = "3. Standar Ramah Pelajar & Anak",
          description = "• Dirancang khusus untuk pembelajaran matematika SMP dan umum.\n• 100% BEBAS IKLAN komersial (Ad-Free).\n• Tidak ada pelacak analitik pihak ketiga yang memprofilkan aktivitas pengguna."
        )

        Spacer(modifier = Modifier.height(10.dp))

        PrivacySectionItem(
          icon = Icons.Default.Security,
          iconTint = Color(0xFFA78BFA),
          title = "4. Penyimpanan Lokal di Perangkat",
          description = "• Pengaturan tampilan dan progres pembelajaran hanya disimpan pada penyimpanan lokal perangkat Anda.\n• Data dapat dibersihkan kapan saja oleh pengguna melalui menu pengaturan aplikasi di sistem Android."
        )

        Spacer(modifier = Modifier.height(10.dp))

        PrivacySectionItem(
          icon = Icons.Default.Email,
          iconTint = Color(0xFFF472B6),
          title = "5. Kontak Pengembang",
          description = "Jika Anda memiliki pertanyaan seputar kebijakan privasi Transformath, silakan hubungi tim pengembang via email:\nlinggadhani79@gmail.com"
        )

        Spacer(modifier = Modifier.height(12.dp))

        Box(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF0F172A))
            .padding(8.dp)
        ) {
          Text(
            text = "Versi: 3.0 • Tanggal Efektif: November 2026\nSesuai Pedoman Kebijakan Google Play Store",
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
        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF38BDF8)),
        modifier = Modifier.testTag("btn_close_privacy_policy")
      ) {
        Text("Tutup", color = Color(0xFF0F172A), fontWeight = FontWeight.Bold)
      }
    },
    containerColor = Color(0xFF1E293B)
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
