package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun HelpDialog(
  onDismiss: () -> Unit,
  onOpenPrivacyPolicy: () -> Unit = {}
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    modifier = Modifier.testTag("dialog_help"),
    title = {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
          modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF38BDF8).copy(alpha = 0.2f)),
          contentAlignment = Alignment.Center
        ) {
          Icon(
            imageVector = Icons.Default.ViewInAr,
            contentDescription = null,
            tint = Color(0xFF38BDF8),
            modifier = Modifier.size(22.dp)
          )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(
          text = "Panduan & Informasi Transformath",
          fontWeight = FontWeight.Bold,
          fontSize = 17.sp,
          color = Color.White
        )
      }
    },
    text = {
      Column(modifier = Modifier.fillMaxWidth()) {
        Text(
          text = "Aplikasi ini memadukan matematika spasial 3D dengan WebXR & kamera interaktif:",
          fontSize = 12.sp,
          color = Color(0xFFCBD5E1),
          lineHeight = 16.sp
        )
        Spacer(modifier = Modifier.height(10.dp))

        HelpDialogItem(
          icon = "🦅",
          title = "Eksplorasi Koordinat AR",
          desc = "Arahkan kamera ke meja datar, kunci titik permukaan, lalu tuntun Burung Bubu menuju koordinat tebing target."
        )
        HelpDialogItem(
          icon = "🪞",
          title = "Refleksi Cermin AR",
          desc = "Pecahkan rumus pencerminan geometri SMP (Sumbu-X, Sumbu-Y, x=h, y=k, y=x) untuk merakit gerbang kristal futuristik 3D."
        )
        HelpDialogItem(
          icon = "🌍",
          title = "Translasi Gempa AR",
          desc = "Evakuasi anak burung dari patahan gempa ke sarang aman dengan vektor translasi T(a, b)."
        )
        HelpDialogItem(
          icon = "🔄",
          title = "Rotasi AR (Jungle Rescue)",
          desc = "Putar posisi hewan 90°, 180°, atau 270° berlawanan arah jarum jam dengan pusat O(0,0) untuk menyelamatkannya dari predator."
        )
        HelpDialogItem(
          icon = "🐘",
          title = "Dilatasi AR (Gajah)",
          desc = "Pelajari konsep perbesaran dan pengecilan geometri P'(k·x, k·y) dengan model 3D gajah interaktif di lantai dunia nyata."
        )

        Spacer(modifier = Modifier.height(8.dp))
        Text(
          text = "💡 Tips Kontrol:\n• Tarik 1 jari untuk rotasi kamera 3D • Cubit (pinch) untuk zoom\n• Di mode AR, gerakkan HP untuk melihat dari berbagai sudut",
          fontSize = 10.5.sp,
          color = Color(0xFFFBBF24),
          lineHeight = 14.sp,
          fontWeight = FontWeight.Medium
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text = "🔒 Privasi Terjamin:\nKamera diproses on-device secara realtime tanpa penyimpanan rekaman atau pelacakan data pribadi.",
          fontSize = 10.5.sp,
          color = Color(0xFF34D399),
          lineHeight = 14.sp
        )
      }
    },
    confirmButton = {
      Button(
        onClick = onDismiss,
        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF38BDF8)),
        modifier = Modifier.testTag("btn_close_help")
      ) {
        Text("Mengerti", color = Color(0xFF0F172A), fontWeight = FontWeight.Bold)
      }
    },
    dismissButton = {
      TextButton(
        onClick = {
          onDismiss()
          onOpenPrivacyPolicy()
        },
        modifier = Modifier.testTag("btn_help_open_privacy_policy")
      ) {
        Icon(
          imageVector = Icons.Default.Shield,
          contentDescription = null,
          tint = Color(0xFF38BDF8),
          modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text("Kebijakan Privasi", color = Color(0xFF38BDF8), fontSize = 12.sp, fontWeight = FontWeight.Bold)
      }
    },
    containerColor = Color(0xFF1E293B)
  )
}

@Composable
fun HelpDialogItem(icon: String, title: String, desc: String) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 4.dp),
    verticalAlignment = Alignment.Top
  ) {
    Text(text = icon, fontSize = 16.sp, modifier = Modifier.padding(top = 2.dp))
    Spacer(modifier = Modifier.width(8.dp))
    Column {
      Text(text = title, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
      Text(text = desc, fontSize = 11.sp, color = Color(0xFF94A3B8), lineHeight = 14.sp)
    }
  }
}
