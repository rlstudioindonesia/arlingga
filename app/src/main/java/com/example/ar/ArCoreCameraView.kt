package com.example.ar

import android.content.Context
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Surface
import android.view.TextureView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.ar.core.Anchor
import com.google.ar.core.Config
import com.google.ar.core.Coordinates2d
import com.google.ar.core.Frame
import com.google.ar.core.Plane
import com.google.ar.core.Point
import com.google.ar.core.Pose
import com.google.ar.core.Session
import com.google.ar.core.Trackable
import com.google.ar.core.TrackingState
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

/**
 * Kamera AR berbasis ARCore (6DoF).
 *
 * Menampilkan gambar kamera di TextureView (agar bisa berada di belakang
 * WebView transparen) dan melacak posisi HP + bidang lantai. Setiap frame
 * pose kamera, proyeksi dan jangkar lantai ditulis ke [ArCoreState] untuk
 * dibaca modul AR web. Bila ARCore gagal, [onFailed] dipanggil dan aplikasi
 * kembali memakai kamera biasa + giroskop.
 */
@Composable
fun ArCoreCameraView(modifier: Modifier = Modifier, onFailed: () -> Unit) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val renderer = remember { ArCoreRenderer(context.applicationContext, onFailed) }

  AndroidView(
    modifier = modifier,
    factory = { ctx ->
      TextureView(ctx).apply {
        renderer.displayRotation = { display?.rotation ?: Surface.ROTATION_0 }
        surfaceTextureListener = renderer
      }
    }
  )

  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_PAUSE -> renderer.paused = true
        Lifecycle.Event.ON_RESUME -> renderer.paused = false
        else -> {}
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
      renderer.stop()
    }
  }
}

private class ArCoreRenderer(
  private val context: Context,
  private val onFailed: () -> Unit
) : TextureView.SurfaceTextureListener {

  @Volatile var paused = false
  @Volatile var displayRotation: () -> Int = { Surface.ROTATION_0 }
  @Volatile private var width = 0
  @Volatile private var height = 0
  @Volatile private var running = false
  private var thread: Thread? = null
  private val main = Handler(Looper.getMainLooper())

  override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
    width = w; height = h
    stop()
    running = true
    thread = Thread({ loop(st) }, "ArCoreRender").also { it.start() }
  }

  override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {
    width = w; height = h
  }

  override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
    stop()
    return true
  }

  override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}

  fun stop() {
    running = false
    val t = thread
    thread = null
    if (t != null && t !== Thread.currentThread()) {
      try { t.join(1500) } catch (_: InterruptedException) {}
    }
    ArCoreState.clear()
  }

  private fun fail(msg: String, t: Throwable? = null) {
    Log.w(TAG, "ARCore tidak dapat dipakai: $msg", t)
    ArCoreState.clear()
    main.post { onFailed() }
  }

  // ------------------------------------------------------------------ loop

  private fun loop(st: SurfaceTexture) {
    val egl = EglWindow()
    if (!egl.create(st)) { egl.release(); fail("EGL gagal"); return }
    var session: Session? = null
    var anchor: Anchor? = null
    var anchorId = 0
    try {
      val bg = CameraBackground()
      bg.create()
      session = try {
        Session(context)
      } catch (t: Throwable) {
        fail("sesi tidak dapat dibuat", t); return
      }
      val config = Config(session)
      config.setPlaneFindingMode(Config.PlaneFindingMode.HORIZONTAL)
      config.setUpdateMode(Config.UpdateMode.BLOCKING)
      config.setFocusMode(Config.FocusMode.AUTO)
      config.setLightEstimationMode(Config.LightEstimationMode.DISABLED)
      session.configure(config)
      session.setCameraTextureName(bg.textureId)

      var resumed = false
      var lastW = 0; var lastH = 0; var lastRot = -1
      var frameNo = 0L
      val view = FloatArray(16)
      val proj = FloatArray(16)
      val probe = FloorProbe()

      while (running) {
        if (paused) {
          if (resumed) { session.pause(); resumed = false; ArCoreState.running = false }
          Thread.sleep(50)
          continue
        }
        if (!resumed) {
          try {
            session.resume()
            resumed = true
          } catch (t: Throwable) {
            fail("kamera ARCore tidak tersedia", t); return
          }
        }
        val w = width; val h = height; val rot = displayRotation()
        if (w != lastW || h != lastH || rot != lastRot) {
          session.setDisplayGeometry(rot, w, h)
          GLES20.glViewport(0, 0, w, h)
          lastW = w; lastH = h; lastRot = rot
        }

        val frame: Frame = try { session.update() } catch (t: Throwable) {
          Log.w(TAG, "update gagal", t); Thread.sleep(16); continue
        }
        bg.draw(frame)
        frameNo++

        if (ArCoreState.resetRequested) {
          ArCoreState.resetRequested = false
          anchor?.detach(); anchor = null
        }
        val cur = anchor
        if (cur != null && cur.trackingState == TrackingState.STOPPED) {
          cur.detach(); anchor = null
        }

        val camera = frame.camera
        val tracking = camera.trackingState == TrackingState.TRACKING
        if (tracking) {
          // Ketuk 2x dari web: pindahkan objek ke titik lantai yang diketuk
          ArCoreState.pendingHit?.let { p ->
            ArCoreState.pendingHit = null
            hitFloor(frame, p[0] * w, p[1] * h)?.let { a ->
              anchor?.detach(); anchor = a; anchorId++
            }
          }
          // Belum ada jangkar: siswa memilih sendiri bidang datarnya. Titik
          // bidik di tengah layar diperiksa ARCore setiap 2 frame; hasilnya
          // (posisi + status bidang) digambar web sebagai lingkaran mendatar.
          if (anchor == null) {
            if (frameNo % 2L == 0L) probe.update(session, frame, w * 0.5f, h * 0.5f)
          } else {
            probe.clear()
          }
          camera.getDisplayOrientedPose().toMatrix(view, 0)
          camera.getProjectionMatrix(proj, 0, 0.05f, 50f)
        }
        if (!tracking) probe.clear()
        ArCoreState.frameJson = buildJson(tracking, view, proj, anchor, anchorId, probe)
        ArCoreState.running = true
        egl.swap()
      }
    } catch (t: Throwable) {
      if (running) fail("kesalahan ARCore", t)
    } finally {
      ArCoreState.running = false
      try { anchor?.detach() } catch (_: Throwable) {}
      try { session?.pause() } catch (_: Throwable) {}
      try { session?.close() } catch (_: Throwable) {}
      egl.release()
    }
  }

  private fun hitFloor(frame: Frame, x: Float, y: Float): Anchor? {
    for (hit in frame.hitTest(x, y)) {
      if (isFlatFloor(hit.trackable, hit.hitPose, hit.distance)) return hit.createAnchor()
    }
    return null
  }

  private fun buildJson(
    tracking: Boolean, v: FloatArray, p: FloatArray, a: Anchor?, aid: Int, probe: FloorProbe
  ): String {
    val sb = StringBuilder(720)
    sb.append("{\"tr\":").append(if (tracking) 1 else 0)
    if (tracking) {
      sb.append(",\"v\":"); appendArr(sb, v)
      sb.append(",\"p\":"); appendArr(sb, p)
    }
    if (tracking && a != null && a.trackingState != TrackingState.STOPPED) {
      val pose = a.pose
      sb.append(",\"a\":[").append(pose.tx()).append(',').append(pose.ty()).append(',').append(pose.tz()).append(']')
    } else {
      sb.append(",\"a\":null")
      // Titik bidik penempatan: rs 0 = belum ada bidang, 1 = ada permukaan
      // tetapi belum dipastikan datar, 2 = bidang datar siap dipakai.
      val r = probe.pos
      if (tracking && r != null) {
        sb.append(",\"r\":[").append(r[0]).append(',').append(r[1]).append(',').append(r[2]).append(']')
      }
      sb.append(",\"rs\":").append(if (tracking) probe.state else 0)
      sb.append(",\"np\":").append(if (tracking) probe.planes else 0)
    }
    sb.append(",\"aid\":").append(aid).append('}')
    return sb.toString()
  }

  private fun appendArr(sb: StringBuilder, m: FloatArray) {
    sb.append('[')
    for (i in m.indices) {
      if (i > 0) sb.append(',')
      val f = m[i]
      sb.append(if (f.isFinite()) f else 0f)
    }
    sb.append(']')
  }

  companion object { private const val TAG = "ArCore" }
}

/** Jarak maksimum titik lantai yang boleh dipakai (meter). */
private const val MAX_FLOOR_DISTANCE = 6f

/** Bidang mendatar menghadap ke atas, terlacak, dan titiknya di dalam bidang. */
private fun isFlatFloor(t: Trackable, pose: Pose, distance: Float): Boolean =
  t is Plane &&
    t.type == Plane.Type.HORIZONTAL_UPWARD_FACING &&
    t.trackingState == TrackingState.TRACKING &&
    t.subsumedBy == null &&
    t.isPoseInPolygon(pose) &&
    distance in 0.1f..MAX_FLOOR_DISTANCE

/**
 * Memeriksa permukaan di titik bidik (tengah layar) sebelum objek ditaruh.
 * Hanya dipakai di thread render ARCore.
 */
private class FloorProbe {
  /** Posisi titik bidik di dunia (meter) atau null bila tidak mengenai apa pun. */
  var pos: FloatArray? = null
    private set
  /** 0 = tidak ada permukaan, 1 = permukaan belum pasti datar, 2 = bidang datar. */
  var state = 0
    private set
  /** Jumlah bidang mendatar yang sudah dikenali ARCore. */
  var planes = 0
    private set

  fun update(session: Session, frame: Frame, x: Float, y: Float) {
    planes = session.getAllTrackables(Plane::class.java).count {
      it.trackingState == TrackingState.TRACKING &&
        it.subsumedBy == null &&
        it.type == Plane.Type.HORIZONTAL_UPWARD_FACING
    }
    var best: FloatArray? = null
    var bestState = 0
    for (hit in frame.hitTest(x, y)) {
      val t = hit.trackable
      val p = hit.hitPose
      if (isFlatFloor(t, p, hit.distance)) {
        best = floatArrayOf(p.tx(), p.ty(), p.tz()); bestState = 2
        break
      }
      if (best == null && hit.distance <= MAX_FLOOR_DISTANCE && (t is Plane || t is Point)) {
        best = floatArrayOf(p.tx(), p.ty(), p.tz()); bestState = 1
      }
    }
    pos = best
    state = bestState
  }

  fun clear() { pos = null; state = 0 }
}

/** Konteks EGL sederhana yang menggambar ke SurfaceTexture milik TextureView. */
private class EglWindow {
  private var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
  private var context: EGLContext = EGL14.EGL_NO_CONTEXT
  private var surface: EGLSurface = EGL14.EGL_NO_SURFACE

  fun create(st: SurfaceTexture): Boolean {
    display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
    if (display == EGL14.EGL_NO_DISPLAY) return false
    val ver = IntArray(2)
    if (!EGL14.eglInitialize(display, ver, 0, ver, 1)) return false
    val attribs = intArrayOf(
      EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8,
      EGL14.EGL_ALPHA_SIZE, 8, EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
      EGL14.EGL_NONE
    )
    val configs = arrayOfNulls<EGLConfig>(1)
    val num = IntArray(1)
    if (!EGL14.eglChooseConfig(display, attribs, 0, configs, 0, 1, num, 0) || num[0] == 0) return false
    val config = configs[0] ?: return false
    context = EGL14.eglCreateContext(
      display, config, EGL14.EGL_NO_CONTEXT,
      intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0
    )
    if (context == EGL14.EGL_NO_CONTEXT) return false
    surface = EGL14.eglCreateWindowSurface(display, config, st, intArrayOf(EGL14.EGL_NONE), 0)
    if (surface == EGL14.EGL_NO_SURFACE) return false
    return EGL14.eglMakeCurrent(display, surface, surface, context)
  }

  fun swap() {
    EGL14.eglSwapBuffers(display, surface)
  }

  fun release() {
    if (display == EGL14.EGL_NO_DISPLAY) return
    EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
    if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
    if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
    EGL14.eglTerminate(display)
    display = EGL14.EGL_NO_DISPLAY
  }
}

/** Menggambar gambar kamera ARCore (tekstur OES) memenuhi layar. */
private class CameraBackground {
  var textureId = 0
    private set
  private var program = 0
  private var aPos = 0
  private var aTex = 0
  private val quad: FloatBuffer = floatBuffer(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f))
  private val uv: FloatBuffer = floatBuffer(FloatArray(8))
  private var uvReady = false

  fun create() {
    val tex = IntArray(1)
    GLES20.glGenTextures(1, tex, 0)
    textureId = tex[0]
    GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId)
    GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
    GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
    GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
    GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
    program = link(VS, FS)
    aPos = GLES20.glGetAttribLocation(program, "a_Pos")
    aTex = GLES20.glGetAttribLocation(program, "a_Tex")
  }

  fun draw(frame: Frame) {
    if (frame.hasDisplayGeometryChanged() || !uvReady) {
      quad.position(0); uv.position(0)
      frame.transformCoordinates2d(
        Coordinates2d.OPENGL_NORMALIZED_DEVICE_COORDINATES, quad,
        Coordinates2d.TEXTURE_NORMALIZED, uv
      )
      uvReady = true
    }
    GLES20.glClearColor(0f, 0f, 0f, 1f)
    GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
    if (frame.timestamp == 0L) return // kamera belum mengirim gambar
    GLES20.glDisable(GLES20.GL_DEPTH_TEST)
    GLES20.glUseProgram(program)
    GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
    GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId)
    quad.position(0); uv.position(0)
    GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, 0, quad)
    GLES20.glVertexAttribPointer(aTex, 2, GLES20.GL_FLOAT, false, 0, uv)
    GLES20.glEnableVertexAttribArray(aPos)
    GLES20.glEnableVertexAttribArray(aTex)
    GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
    GLES20.glDisableVertexAttribArray(aPos)
    GLES20.glDisableVertexAttribArray(aTex)
  }

  private fun link(vs: String, fs: String): Int {
    val p = GLES20.glCreateProgram()
    GLES20.glAttachShader(p, compile(GLES20.GL_VERTEX_SHADER, vs))
    GLES20.glAttachShader(p, compile(GLES20.GL_FRAGMENT_SHADER, fs))
    GLES20.glLinkProgram(p)
    return p
  }

  private fun compile(type: Int, src: String): Int {
    val s = GLES20.glCreateShader(type)
    GLES20.glShaderSource(s, src)
    GLES20.glCompileShader(s)
    return s
  }

  companion object {
    private const val VS = """
      attribute vec4 a_Pos;
      attribute vec2 a_Tex;
      varying vec2 v_Tex;
      void main() { gl_Position = a_Pos; v_Tex = a_Tex; }
    """
    private const val FS = """
      #extension GL_OES_EGL_image_external : require
      precision mediump float;
      varying vec2 v_Tex;
      uniform samplerExternalOES u_Tex;
      void main() { gl_FragColor = texture2D(u_Tex, v_Tex); }
    """

    private fun floatBuffer(a: FloatArray): FloatBuffer =
      ByteBuffer.allocateDirect(a.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
        put(a); position(0)
      }
  }
}
