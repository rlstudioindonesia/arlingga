package com.example

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.data.ProgressRepository
import com.example.model.ARModule
import com.example.util.OfflineFontResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ProgressRepositoryTest {
  private lateinit var context: Context

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    ProgressRepository.clear(context)
  }

  @Test
  fun `records attempts offline and summarizes per module`() {
    ProgressRepository.record(
      context,
      """{"module":"refleksi","level":1,"totalLevels":5,"correct":false,"score":2,"maxScore":4,"timestamp":1000}"""
    )
    ProgressRepository.record(
      context,
      """{"module":"refleksi","level":1,"totalLevels":5,"correct":true,"score":4,"maxScore":4,"timestamp":2000}"""
    )
    ProgressRepository.record(
      context,
      """{"module":"rotasi","level":3,"correct":true,"answer":"90°","expected":"90°","timestamp":3000}"""
    )

    val all = ProgressRepository.loadAll(context)
    assertEquals(3, all.size)
    // Terbaru di atas
    assertEquals(ARModule.ROTASI, all.first().module)

    val summary = ProgressRepository.summarize(all)
    val refleksi = summary.first { it.module == ARModule.REFLEKSI }
    assertEquals(2, refleksi.attempts)
    assertEquals(1, refleksi.correct)
    assertEquals(50, refleksi.accuracyPercent)
    assertEquals(1, refleksi.levelsCleared)
    assertEquals(5, refleksi.totalLevels)

    val rotasi = summary.first { it.module == ARModule.ROTASI }
    assertEquals(3, rotasi.highestLevel)

    val koordinat = summary.first { it.module == ARModule.KOORDINAT }
    assertEquals(0, koordinat.attempts)
  }

  @Test
  fun `ignores unknown modules and malformed json`() {
    ProgressRepository.record(context, """{"module":"hacker","level":1}""")
    ProgressRepository.record(context, "not json")
    assertTrue(ProgressRepository.loadAll(context).isEmpty())
  }

  @Test
  fun `clear removes all history`() {
    ProgressRepository.record(context, """{"module":"bird","level":1,"correct":true}""")
    assertFalse(ProgressRepository.loadAll(context).isEmpty())
    ProgressRepository.clear(context)
    assertTrue(ProgressRepository.loadAll(context).isEmpty())
  }

  @Test
  fun `font resolver cdn requests map to bundled assets and other hosts are blocked`() {
    val fontUri = Uri.parse(
      "https://cdn.jsdelivr.net/gh/lojjic/unicode-font-resolver@v1.0.1/packages/data/codepoint-index/plane0/0-ff.json"
    )
    assertEquals(
      "public/fonts/unicode-font-resolver/codepoint-index/plane0/0-ff.json",
      OfflineFontResolver.assetPathFor(fontUri)
    )
    assertNull(OfflineFontResolver.assetPathFor(Uri.parse("https://example.com/a.json")))

    // Aplikasi offline: host luar diblokir, aset aplikasi tidak
    assertNotNull(OfflineFontResolver.blockExternal(Uri.parse("https://firestore.googleapis.com/v1/x")))
    assertNull(
      OfflineFontResolver.blockExternal(
        Uri.parse("https://appassets.androidplatform.net/assets/public/bird/index.html")
      )
    )
  }

  @Test
  fun `bundled offline font data exists`() {
    context.assets.open("public/fonts/unicode-font-resolver/codepoint-index/plane0/0-ff.json").close()
    context.assets.open("public/fonts/unicode-font-resolver/font-files/latin/sans-serif.normal.400.woff").close()
    context.assets.open("public/fonts/material-icons/material-icons.woff2").close()
  }
}
