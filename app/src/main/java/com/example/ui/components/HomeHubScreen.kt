package com.example.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.ARModule
import kotlinx.coroutines.launch

private data class HubTopicItem(
  val module: ARModule,
  val quickTitle: String,
  val fullTitle: String,
  val description: String,
  val badgeText: String,
  val badgeBgColor: Color,
  val badgeTextColor: Color,
  val quickGradient: List<Color>,
  @DrawableRes val topIconRes: Int,
  @DrawableRes val listIconRes: Int
)

// Semua modul AR memakai warna tema yang sama (biru Transformath)
private val HUB_QUICK_GRADIENT = listOf(Color(0xFF2A74E8), Color(0xFF0A3277))
private val HUB_BADGE_BG = Color(0xFFDCEBFF)
private val HUB_BADGE_TEXT = Color(0xFF0F4DB5)

private val HUB_TOPICS = listOf(
  HubTopicItem(
    module = ARModule.KOORDINAT,
    quickTitle = "Eksplorasi\nKoordinat AR",
    fullTitle = "Eksplorasi Koordinat AR",
    description = "Misi penyelamatan Burung Bubuk ke puncak tebing dengan pelacakan sumbu koordinat (X, Y) di dunia nyata.",
    badgeText = "Native AR • Mode Kamera & Meja",
    badgeBgColor = HUB_BADGE_BG,
    badgeTextColor = HUB_BADGE_TEXT,
    quickGradient = HUB_QUICK_GRADIENT,
    topIconRes = R.drawable.hub_top_koordinat,
    listIconRes = R.drawable.hub_list_koordinat
  ),
  HubTopicItem(
    module = ARModule.REFLEKSI,
    quickTitle = "Refleksi\nCermin AR",
    fullTitle = "Refleksi Cermin AR",
    description = "Bangun gerbang cermin arsitektur futuristik di atas meja belajar dengan memecahkan rumus refleksi matematika SMP.",
    badgeText = "Transformasi Geometri • Skala Meja 50cm",
    badgeBgColor = HUB_BADGE_BG,
    badgeTextColor = HUB_BADGE_TEXT,
    quickGradient = HUB_QUICK_GRADIENT,
    topIconRes = R.drawable.hub_top_refleksi,
    listIconRes = R.drawable.hub_list_refleksi
  ),
  HubTopicItem(
    module = ARModule.TRANSLASI,
    quickTitle = "Translasi\nGempa AR",
    fullTitle = "Translasi Gempa AR",
    description = "Pindahkan anak burung dari zona gempa bumi ke sarang aman menggunakan kalkulasi vektor pergeseran T(a, b).",
    badgeText = "Vektor Translasi • Simulasi Bencana 3D",
    badgeBgColor = HUB_BADGE_BG,
    badgeTextColor = HUB_BADGE_TEXT,
    quickGradient = HUB_QUICK_GRADIENT,
    topIconRes = R.drawable.hub_top_translasi,
    listIconRes = R.drawable.hub_list_translasi
  ),
  HubTopicItem(
    module = ARModule.ROTASI,
    quickTitle = "Rotasi\n(Jungle Rescue)",
    fullTitle = "Rotasi AR (Jungle Rescue)",
    description = "Selamatkan hewan dari predator dengan menerapkan rotasi sudut 90°, 180°, atau 270° berlawanan arah jarum jam.",
    badgeText = "Transformasi Geometri • Mode Game",
    badgeBgColor = HUB_BADGE_BG,
    badgeTextColor = HUB_BADGE_TEXT,
    quickGradient = HUB_QUICK_GRADIENT,
    topIconRes = R.drawable.hub_top_rotasi,
    listIconRes = R.drawable.hub_list_rotasi
  ),
  HubTopicItem(
    module = ARModule.DILATASI,
    quickTitle = "Dilatasi\n(Skala 3D)",
    fullTitle = "Dilatasi AR (Skala Gajah 3D)",
    description = "Ubah ukuran perbesaran dan pengecilan objek 3D secara proporsional menggunakan faktor skala dilatasi [O, k].",
    badgeText = "Faktor Skala [O, k] • Mode Kamera Live",
    badgeBgColor = HUB_BADGE_BG,
    badgeTextColor = HUB_BADGE_TEXT,
    quickGradient = HUB_QUICK_GRADIENT,
    topIconRes = R.drawable.hub_top_dilatasi,
    listIconRes = R.drawable.hub_list_dilatasi
  )
)

@Composable
fun HomeHubScreen(
  isCameraActive: Boolean,
  onSelectModule: (ARModule) -> Unit,
  onStartWithCamera: () -> Unit,
  onOpenPrivacyPolicy: () -> Unit = {},
  onOpenHistory: () -> Unit = {},
  modifier: Modifier = Modifier
) {
  val scrollState = rememberScrollState()
  val coroutineScope = rememberCoroutineScope()
  // Posisi judul "Pilihan Topik" untuk tombol hero (pilih modul dulu, baru AR)
  var topicsOffsetPx by remember { mutableIntStateOf(0) }

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(
        if (isCameraActive) Color.Transparent else Color(0xFFE6F1FF)
      )
      .verticalScroll(scrollState)
      .navigationBarsPadding()
      .testTag("home_hub_screen")
  ) {
    // 1. Hero Banner ("Selamat Datang di Transformath" + "Mulai dengan Kamera AR" + "✨ Fitur Utama")
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .aspectRatio(704f / 514f)
        .background(Color(0xFF003BB5))
    ) {
      Image(
        painter = painterResource(id = R.drawable.hub_hero_banner),
        contentDescription = "Selamat Datang di Transformath",
        contentScale = ContentScale.FillWidth,
        modifier = Modifier.fillMaxSize()
      )

      // Interactive hotspot over the yellow "Mulai dengan Kamera AR >" button in the hero artwork
      Box(
        modifier = Modifier
          .align(Alignment.BottomStart)
          .fillMaxWidth(0.56f)
          .fillMaxHeight(0.38f)
          .padding(start = 12.dp, bottom = 36.dp)
          .clip(RoundedCornerShape(50))
          .clickable {
            // AR dimulai dari dalam modul (tombol Mode AR), bukan langsung
            // memindai QR di awal: arahkan siswa ke daftar modul.
            coroutineScope.launch { scrollState.animateScrollTo(topicsOffsetPx) }
          }
          .testTag("btn_hero_camera_ar")
      )
    }

    // 2. "Fitur Utama" Quick-Access Gradient Cards Row
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 10.dp, vertical = 4.dp),
      horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
      HUB_TOPICS.forEach { topic ->
        Box(
          modifier = Modifier
            .weight(1f)
            .shadow(elevation = 5.dp, shape = RoundedCornerShape(16.dp))
            .clip(RoundedCornerShape(16.dp))
            .background(Brush.verticalGradient(topic.quickGradient))
            .border(1.2.dp, Color.White.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
            .clickable { onSelectModule(topic.module) }
            .padding(horizontal = 4.dp, vertical = 8.dp)
            .testTag("quick_card_${topic.module.id}"),
          contentAlignment = Alignment.Center
        ) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
          ) {
            Image(
              painter = painterResource(id = topic.topIconRes),
              contentDescription = topic.fullTitle,
              contentScale = ContentScale.Crop,
              modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(10.dp))
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
              text = topic.quickTitle,
              color = Color.White,
              fontSize = 9.5.sp,
              fontWeight = FontWeight.ExtraBold,
              lineHeight = 11.5.sp,
              textAlign = TextAlign.Center,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(3.dp))

            Icon(
              imageVector = Icons.AutoMirrored.Filled.ArrowForward,
              contentDescription = null,
              tint = Color.White.copy(alpha = 0.95f),
              modifier = Modifier.size(13.dp)
            )
          }
        }
      }
    }

    // 2b. Riwayat Pengerjaan (tersimpan offline di perangkat)
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(start = 12.dp, end = 12.dp, top = 10.dp)
        .shadow(elevation = 3.dp, shape = RoundedCornerShape(18.dp))
        .clip(RoundedCornerShape(18.dp))
        .background(Brush.horizontalGradient(listOf(Color(0xFF0A3277), Color(0xFF155FD6))))
        .clickable(onClick = onOpenHistory)
        .padding(horizontal = 14.dp, vertical = 12.dp)
        .testTag("btn_open_history"),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Box(
        modifier = Modifier
          .size(40.dp)
          .clip(RoundedCornerShape(12.dp))
          .background(Color(0xFFFFC233)),
        contentAlignment = Alignment.Center
      ) {
        Icon(
          imageVector = Icons.Default.History,
          contentDescription = null,
          tint = Color(0xFF06204F),
          modifier = Modifier.size(22.dp)
        )
      }
      Spacer(modifier = Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "Riwayat Pengerjaan",
          color = Color.White,
          fontSize = 15.sp,
          fontWeight = FontWeight.ExtraBold
        )
        Text(
          text = "Lihat level, skor, dan jawaban tiap modul AR",
          color = Color.White.copy(alpha = 0.85f),
          fontSize = 11.5.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
      Icon(
        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
        contentDescription = "Buka Riwayat Pengerjaan",
        tint = Color.White,
        modifier = Modifier.size(22.dp)
      )
    }

    // 3. "📊 Pilihan Topik" Section Header matching the Transformath reference design
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 8.dp)
        .onGloballyPositioned { topicsOffsetPx = it.positionInParent().y.toInt() },
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        Box(
          modifier = Modifier
            .size(24.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(
              Brush.verticalGradient(listOf(Color(0xFF42AFFF), Color(0xFF0284C7)))
            ),
          contentAlignment = Alignment.Center
        ) {
          Icon(
            imageVector = Icons.Default.BarChart,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(16.dp)
          )
        }

        Text(
          text = "Pilihan Topik",
          color = if (isCameraActive) Color.White else Color(0xFF06296E),
          fontSize = 17.sp,
          fontWeight = FontWeight.ExtraBold
        )
      }

      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
          .clip(RoundedCornerShape(12.dp))
          .clickable {
            coroutineScope.launch {
              scrollState.animateScrollTo(scrollState.maxValue)
            }
          }
          .padding(horizontal = 6.dp, vertical = 4.dp)
          .testTag("btn_lihat_semua")
      ) {
        Text(
          text = "Lihat Semua",
          color = if (isCameraActive) Color(0xFF7DD3FC) else Color(0xFF0B4696),
          fontSize = 12.sp,
          fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.width(4.dp))
        Icon(
          imageVector = Icons.AutoMirrored.Filled.ArrowForward,
          contentDescription = "Lihat Semua Topik",
          tint = if (isCameraActive) Color(0xFF7DD3FC) else Color(0xFF0B4696),
          modifier = Modifier.size(14.dp)
        )
      }
    }

    // 4. Topic Cards List Container
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp)
        .clip(RoundedCornerShape(22.dp))
        .background(
          if (isCameraActive) Color(0xD90A3277) else Color(0xFFEDF5FF)
        )
        .border(
          1.5.dp,
          Color.White.copy(alpha = if (isCameraActive) 0.25f else 0.95f),
          RoundedCornerShape(22.dp)
        )
        .padding(10.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      HUB_TOPICS.forEach { topic ->
        Card(
          modifier = Modifier
            .fillMaxWidth()
            .clickable { onSelectModule(topic.module) }
            .testTag("topic_card_${topic.module.id}"),
          shape = RoundedCornerShape(18.dp),
          colors = CardDefaults.cardColors(containerColor = Color.White),
          elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Image(
              painter = painterResource(id = topic.listIconRes),
              contentDescription = topic.fullTitle,
              contentScale = ContentScale.Crop,
              modifier = Modifier
                .size(width = 74.dp, height = 72.dp)
                .clip(RoundedCornerShape(16.dp))
            )

            Column(
              modifier = Modifier
                .weight(1f)
                .padding(horizontal = 10.dp)
            ) {
              Text(
                text = topic.fullTitle,
                color = Color(0xFF06296E),
                fontSize = 14.5.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )

              Spacer(modifier = Modifier.height(3.dp))

              Text(
                text = topic.description,
                color = Color(0xFF2C5282),
                fontSize = 11.2.sp,
                fontWeight = FontWeight.Medium,
                lineHeight = 14.8.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
              )

              Spacer(modifier = Modifier.height(6.dp))

              Box(
                modifier = Modifier
                  .clip(RoundedCornerShape(50))
                  .background(topic.badgeBgColor)
                  .padding(horizontal = 9.dp, vertical = 3.dp)
              ) {
                Text(
                  text = topic.badgeText,
                  color = topic.badgeTextColor,
                  fontSize = 9.8.sp,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
              }
            }

            Icon(
              imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
              contentDescription = "Buka ${topic.fullTitle}",
              tint = Color(0xFF0B4696),
              modifier = Modifier.size(22.dp)
            )
          }
        }
      }
    }

    Spacer(modifier = Modifier.height(8.dp))

    // 5. Bottom Wave Banner matching the Transformath reference design
    Image(
      painter = painterResource(id = R.drawable.hub_footer_banner),
      contentDescription = "Transformath Wave Footer",
      contentScale = ContentScale.FillWidth,
      modifier = Modifier
        .fillMaxWidth()
        .aspectRatio(688f / 84f)
    )

    Spacer(modifier = Modifier.height(10.dp))

    // 6. Privacy Policy & Footer Information
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp),
      horizontalAlignment = Alignment.CenterHorizontally
    ) {
      Row(
        modifier = Modifier
          .clip(RoundedCornerShape(50))
          .background(Color.White.copy(alpha = if (isCameraActive) 0.15f else 0.85f))
          .border(
            1.dp,
            Color(0xFF90CAF9).copy(alpha = 0.6f),
            RoundedCornerShape(50)
          )
          .clickable(onClick = onOpenPrivacyPolicy)
          .padding(horizontal = 16.dp, vertical = 8.dp)
          .testTag("btn_home_privacy_policy"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
      ) {
        Icon(
          imageVector = Icons.Default.Shield,
          contentDescription = "Ikon Kebijakan Privasi",
          tint = Color(0xFF0052CC),
          modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text = "Kebijakan Privasi • Privacy Policy",
          color = Color(0xFF003BB5),
          fontSize = 12.sp,
          fontWeight = FontWeight.Bold
        )
      }

      Spacer(modifier = Modifier.height(8.dp))

      Text(
        text = "Transformath • 100% Edukasi • Bebas Iklan\nBerjalan offline • Kamera & riwayat diproses di perangkat.",
        color = if (isCameraActive) Color.White.copy(alpha = 0.85f) else Color(0xFF4A6572),
        fontSize = 10.5.sp,
        textAlign = TextAlign.Center,
        lineHeight = 14.sp
      )

      Spacer(modifier = Modifier.height(28.dp))
    }
  }
}
