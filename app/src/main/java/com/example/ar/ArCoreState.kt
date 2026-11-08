package com.example.ar

import android.content.Context
import com.google.ar.core.ArCoreApk

/**
 * Status ARCore yang dibagi antara thread render kamera ARCore dan
 * jembatan JavaScript (AndroidARBridge) yang dibaca modul AR web.
 *
 * Modul web membaca [frameJson] setiap frame untuk menaruh kamera 3D sesuai
 * pose HP di dunia nyata, sehingga objek menempel di lantai (6DoF).
 */
object ArCoreState {
  /** true bila sesi ARCore berjalan dan menampilkan kamera. */
  @Volatile var running: Boolean = false

  /** Data frame terakhir: {"tr":0|1,"v":[16],"p":[16],"a":[x,y,z]|null,"aid":n}. */
  @Volatile var frameJson: String = ""

  /** Permintaan ketuk-2x dari web: koordinat layar ternormalisasi (0..1). */
  @Volatile var pendingHit: FloatArray? = null

  /** Permintaan melepas jangkar (objek dicari ulang di lantai). */
  @Volatile var resetRequested: Boolean = false

  /**
   * Cek ketersediaan ARCore tanpa memicu instalasi (aplikasi offline).
   * Mengembalikan null bila hasilnya belum pasti (masih dicek).
   */
  fun availability(context: Context): Boolean? {
    return try {
      val a = ArCoreApk.getInstance().checkAvailability(context)
      if (a.isTransient) null else a == ArCoreApk.Availability.SUPPORTED_INSTALLED
    } catch (_: Throwable) {
      false
    }
  }

  fun clear() {
    running = false
    frameJson = ""
    pendingHit = null
    resetRequested = false
  }
}
