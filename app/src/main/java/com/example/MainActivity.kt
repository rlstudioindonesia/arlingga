package com.example

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.ui.screens.ARScreen
import com.example.ui.theme.MyApplicationTheme
import java.io.File

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    clearUnsignedWebViewVariationsSeed(applicationContext)
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      MyApplicationTheme {
        ARScreen()
      }
    }
  }

  companion object {
    @Volatile
    private var seedCleared = false

    /**
     * Removes any cached unsigned Chromium WebView variations_seed files once at process startup
     * before WebView initializes, preventing `[ERROR:variations_seed_loader.cc(37)] Seed missing signature.`
     * without touching files while the WebView renderer process is active.
     */
    fun clearUnsignedWebViewVariationsSeed(context: Context) {
      if (seedCleared) return
      seedCleared = true
      runCatching {
        val appWebViewDir = File(context.applicationInfo.dataDir, "app_webview")
        if (appWebViewDir.exists() && appWebViewDir.isDirectory) {
          listOf("variations_seed", "variations_seed_new", "variations_stamp").forEach { name ->
            val file = File(appWebViewDir, name)
            if (file.exists() && file.isFile) {
              file.delete()
            }
          }
        }
      }
    }
  }
}
