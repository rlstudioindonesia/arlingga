package com.example.ui.screens

import android.content.Context

object ARCameraScript {
  @Volatile
  private var cachedScript: String? = null

  fun getScript(context: Context): String {
    cachedScript?.let { return it }
    return try {
      context.assets.open("public/ar-polyfill.js").bufferedReader().use { it.readText() }.also {
        cachedScript = it
      }
    } catch (_: Exception) {
      ""
    }
  }
}
