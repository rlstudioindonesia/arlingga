package com.example

import com.example.model.ARModule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ARModuleTest {

  @Test
  fun `test all modules have valid paths and icons`() {
    val modules = ARModule.entries
    assertEquals(7, modules.size)
    assertEquals(5, ARModule.interactiveModules.size)

    for (module in modules) {
      assertNotNull(module.id)
      assertNotNull(module.title)
      assertNotNull(module.path)
      assertNotNull(module.icon)
    }

    assertFalse(ARModule.HUB.isWebXRModule)
    assertFalse(ARModule.BARCODE.isWebXRModule)
    assertTrue(ARModule.KOORDINAT.isWebXRModule)
  }

  @Test
  fun `test fromUrl identifies correct module from path`() {
    assertEquals(
      ARModule.KOORDINAT,
      ARModule.fromUrl("https://appassets.androidplatform.net/assets/public/bird/index.html")
    )
    assertEquals(
      ARModule.REFLEKSI,
      ARModule.fromUrl("https://appassets.androidplatform.net/assets/public/refleksi/index.html")
    )
    assertEquals(
      ARModule.TRANSLASI,
      ARModule.fromUrl("https://appassets.androidplatform.net/assets/public/translasi/index.html")
    )
    assertEquals(
      ARModule.ROTASI,
      ARModule.fromUrl("https://appassets.androidplatform.net/assets/public/rotasi/index.html")
    )
    assertEquals(
      ARModule.DILATASI,
      ARModule.fromUrl("https://appassets.androidplatform.net/assets/public/dilatasi/index.html")
    )
    assertEquals(
      ARModule.HUB,
      ARModule.fromUrl("https://appassets.androidplatform.net/assets/public/index.html")
    )
  }

  @Test
  fun `test fromBarcodeText matches sample payloads and keywords`() {
    for (mod in ARModule.interactiveModules) {
      assertEquals(mod, ARModule.fromBarcodeText(mod.sampleBarcodePayload))
    }
    assertEquals(ARModule.KOORDINAT, ARModule.fromBarcodeText("https://q.me-qr.com/vddptx5z"))
    assertEquals(ARModule.KOORDINAT, ARModule.fromBarcodeText("https://q.me-qr.com/vddptx5z/"))
    assertEquals(ARModule.TRANSLASI, ARModule.fromBarcodeText("https://q.me-qr.com/009xctrp"))
    assertEquals(ARModule.TRANSLASI, ARModule.fromBarcodeText("https://q.me-qr.com/009xctrp/"))
    assertEquals(ARModule.REFLEKSI, ARModule.fromBarcodeText("https://q.me-qr.com/duq2p78r"))
    assertEquals(ARModule.REFLEKSI, ARModule.fromBarcodeText("https://q.me-qr.com/duq2p78r/"))
    assertEquals(ARModule.ROTASI, ARModule.fromBarcodeText("https://q.me-qr.com/woxy6ce8"))
    assertEquals(ARModule.ROTASI, ARModule.fromBarcodeText("https://q.me-qr.com/woxy6ce8/"))
    assertEquals(ARModule.DILATASI, ARModule.fromBarcodeText("https://q.me-qr.com/1cub3u0s"))
    assertEquals(ARModule.DILATASI, ARModule.fromBarcodeText("https://q.me-qr.com/1cub3u0s/"))
    assertNull(ARModule.fromBarcodeText(""))
    assertNull(ARModule.fromBarcodeText("https://example.com"))
  }
}
