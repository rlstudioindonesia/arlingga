package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.ARModule

@Composable
fun BottomModuleBar(
  selectedModule: ARModule,
  onSelectModule: (ARModule) -> Unit
) {
  val scrollState = rememberScrollState()

  Surface(
    color = Color(0xFF0F2350),
    tonalElevation = 8.dp,
    shadowElevation = 8.dp,
    modifier = Modifier
      .fillMaxWidth()
      .navigationBarsPadding()
      .testTag("bottom_module_bar")
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .height(64.dp)
        .horizontalScroll(scrollState)
        .padding(horizontal = 8.dp, vertical = 6.dp),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      ARModule.interactiveModules.forEach { module ->
        val selected = selectedModule == module
        val accentColor = Color(module.accentColorHex)

        Box(
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) Color(0xFF334155) else Color.Transparent)
            .clickable { onSelectModule(module) }
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .testTag("nav_${module.id}"),
          contentAlignment = Alignment.Center
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            Text(
              text = module.icon,
              fontSize = if (selected) 20.sp else 16.sp
            )
            Column {
              Text(
                text = module.title.replace(" AR", ""),
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) accentColor else Color(0xFF94A3B8),
                maxLines = 1
              )
              if (selected) {
                Text(
                  text = module.subtitle,
                  fontSize = 9.sp,
                  color = Color(0xFFCBD5E1),
                  maxLines = 1
                )
              }
            }
          }
        }
      }
    }
  }
}
