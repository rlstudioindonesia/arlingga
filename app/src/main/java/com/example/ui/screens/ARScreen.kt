package com.example.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.view.View
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.webkit.WebViewAssetLoader
import com.example.data.ProgressRepository
import com.example.model.ARModule
import com.example.util.OfflineFontResolver
import com.example.ui.components.ARLoadingScreen
import com.example.ui.components.CameraPermissionBanner
import com.example.ui.components.FloatingCameraFAB
import com.example.ui.components.HelpDialog
import com.example.ui.components.ArModeChooserDialog
import com.example.ui.components.HistoryScreen
import com.example.ui.components.HomeHubScreen
import com.example.ui.components.NativeARCameraPreview
import com.example.ar.ArCoreCameraView
import com.example.ar.ArCoreState
import com.example.ui.components.PrivacyPolicyDialog
import com.example.ui.components.TopBar
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.delay

private const val ASSET_BASE_URL = "https://appassets.androidplatform.net/assets/"

private val CORS_HEADERS = mapOf(
  "Access-Control-Allow-Origin" to "*",
  "Access-Control-Allow-Methods" to "GET, HEAD, OPTIONS",
  "Cache-Control" to "no-cache"
)

class AndroidARBridge(
  private val onCameraStatusChanged: (Boolean) -> Unit,
  private val onRequestCameraPermission: () -> Unit,
  private val onRecordProgress: (String) -> Unit = {},
  private val onNavigateHome: () -> Unit = {},
  private val onToggleCamera: () -> Unit = {},
  private val onOpenHelp: () -> Unit = {},
  private val appControls: Boolean = false,
  private val onChooseARMode: () -> Unit = {}
) {
  /** Tombol "Mode AR" di header modul: tampilkan pilihan AR Kamera / Pindai QR. */
  @JavascriptInterface
  fun chooseARMode() {
    onChooseARMode()
  }

  /** Tombol di header seragam modul AR (web) memanggil aksi aplikasi ini. */
  @JavascriptInterface
  fun navigateHome() {
    onNavigateHome()
  }

  @JavascriptInterface
  fun toggleCamera() {
    onToggleCamera()
  }

  @JavascriptInterface
  fun openHelp() {
    onOpenHelp()
  }

  /** Dipakai header web untuk menampilkan tombol aplikasi (kembali/kamera/panduan). */
  @JavascriptInterface
  fun hasAppControls(): Boolean = appControls

  /** Riwayat pengerjaan dari modul AR (disimpan offline di perangkat). */
  @JavascriptInterface
  fun recordProgress(json: String) {
    onRecordProgress(json)
  }

  @JavascriptInterface
  fun onCameraStatus(active: Boolean) {
    onCameraStatusChanged(active)
  }

  @JavascriptInterface
  fun requestCameraPermission() {
    onRequestCameraPermission()
  }

  // --- ARCore (6DoF): dibaca ar-polyfill.js setiap frame ---
  @JavascriptInterface
  fun arcoreAvailable(): Boolean = ArCoreState.running

  @JavascriptInterface
  fun arcoreFrame(): String = ArCoreState.frameJson

  /** Ketuk 2x di layar: pindahkan objek ke titik lantai itu (koordinat 0..1). */
  @JavascriptInterface
  fun arcoreRequestHit(x: Double, y: Double) {
    ArCoreState.pendingHit = floatArrayOf(x.toFloat(), y.toFloat())
  }

  @JavascriptInterface
  fun arcoreResetAnchor() {
    ArCoreState.resetRequested = true
  }

  @JavascriptInterface
  fun onCameraError(errorMessage: String) {
    android.util.Log.w("ARScan", "Camera JS notice: $errorMessage")
  }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ARScreen() {
  val context = LocalContext.current
  var currentModule by remember { mutableStateOf(ARModule.HUB) }
  // Thread-safe reference for WebView background IO thread in shouldInterceptRequest
  val activeModuleRef = remember { AtomicReference(ARModule.HUB) }
  var lastLoadedPath by remember { mutableStateOf("") }
  var webViewRef by remember { mutableStateOf<WebView?>(null) }
  var webViewGeneration by remember { mutableIntStateOf(0) }
  var isLoading by remember { mutableStateOf(false) }
  var isInitialSplash by remember { mutableStateOf(true) }
  var isLoadError by remember { mutableStateOf(false) }
  var showHelpDialog by remember { mutableStateOf(false) }
  var showPrivacyPolicy by remember { mutableStateOf(false) }
  var showHistory by remember { mutableStateOf(false) }
  // Pilihan mode AR dari dalam modul & modul asal saat membuka pemindai QR
  var showArModeChooser by remember { mutableStateOf(false) }
  var scannerModule by remember { mutableStateOf<ARModule?>(null) }
  var showCameraNotice by remember { mutableStateOf(false) }
  var isCameraActive by remember { mutableStateOf(false) }
  // ARCore (objek menempel di lantai). null = masih dicek; gagal -> kamera biasa + giroskop
  var arCoreSupported by remember { mutableStateOf<Boolean?>(null) }
  var arCoreFailed by remember { mutableStateOf(false) }
  LaunchedEffect(Unit) {
    repeat(20) {
      val a = ArCoreState.availability(context)
      if (a != null) { arCoreSupported = a; return@LaunchedEffect }
      delay(250)
    }
    arCoreSupported = false
  }
  var pendingPermissionRequest by remember { mutableStateOf<PermissionRequest?>(null) }

  // Keep thread-safe reference synchronized with Compose state
  activeModuleRef.set(currentModule)

  var hasCameraPermission by remember {
    mutableStateOf(
      ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.CAMERA
      ) == PackageManager.PERMISSION_GRANTED
    )
  }

  fun injectCameraScript(wv: WebView?) {
    val script = ARCameraScript.getScript(context)
    if (script.isNotBlank()) {
      wv?.evaluateJavascript(script, null)
    }
  }

  fun openARCameraInternal() {
    isCameraActive = true
    webViewRef?.evaluateJavascript("window.__openARCamera && window.__openARCamera();", null)
  }

  fun closeARCameraInternal() {
    isCameraActive = false
    webViewRef?.evaluateJavascript("window.__closeARCamera && window.__closeARCamera();", null)
  }

  val permissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission()
  ) { isGranted ->
    hasCameraPermission = isGranted
    if (isGranted) {
      showCameraNotice = false
      pendingPermissionRequest?.let { req ->
        try {
          req.grant(req.resources)
        } catch (_: Exception) {}
        pendingPermissionRequest = null
      }
      if (currentModule.isWebXRModule) {
        openARCameraInternal()
      }
    } else {
      try {
        pendingPermissionRequest?.deny()
      } catch (_: Exception) {}
      pendingPermissionRequest = null
      showCameraNotice = true
      isCameraActive = false
    }
  }

  fun toggleCamera() {
    if (!hasCameraPermission) {
      permissionLauncher.launch(Manifest.permission.CAMERA)
      return
    }
    if (isCameraActive) {
      closeARCameraInternal()
    } else {
      openARCameraInternal()
    }
  }

  fun selectModule(module: ARModule) {
    isLoadError = false
    activeModuleRef.set(module)
    if (!module.isWebXRModule) {
      closeARCameraInternal()
      isLoading = false
    } else if (module != currentModule) {
      isLoading = true
    }
    currentModule = module
  }

  fun reloadCurrentModule() {
    isLoadError = false
    if (currentModule.isWebXRModule) {
      isLoading = true
      val wv = webViewRef
      if (wv != null) {
        wv.reload()
      } else {
        webViewGeneration += 1
      }
    } else {
      lastLoadedPath = ""
      webViewRef?.loadUrl("about:blank")
    }
  }

  // Show startup AR Matematika loading screen first, then reveal native HomeHubScreen
  LaunchedEffect(Unit) {
    delay(1100)
    isInitialSplash = false
  }

  // Safety net to ensure module loading indicator never hangs indefinitely
  LaunchedEffect(currentModule, webViewGeneration, isLoading) {
    if (currentModule.isWebXRModule && isLoading) {
      delay(1800)
      isLoading = false
    } else if (!currentModule.isWebXRModule) {
      isLoading = false
    }
  }

  // Assets Loader with path handler for 3D AR modules
  val assetLoader = remember {
    WebViewAssetLoader.Builder()
      .setDomain("appassets.androidplatform.net")
      .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context))
      .build()
  }

  // Manage system bars: immersive sticky fullscreen during XR scene, restore on Home
  val activity = context as? Activity
  val window = activity?.window
  DisposableEffect(currentModule) {
    if (window != null) {
      val insetsController = WindowCompat.getInsetsController(window, window.decorView)
      if (currentModule != ARModule.HUB) {
        insetsController.systemBarsBehavior =
          WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        insetsController.hide(WindowInsetsCompat.Type.systemBars())
      } else {
        insetsController.show(WindowInsetsCompat.Type.systemBars())
      }
    }
    onDispose {
      if (window != null) {
        val insetsController = WindowCompat.getInsetsController(window, window.decorView)
        insetsController.show(WindowInsetsCompat.Type.systemBars())
      }
    }
  }

  // Handle hardware Back button safely without triggering WebView reload loops
  BackHandler(enabled = true) {
    when {
      currentModule != ARModule.HUB -> {
        selectModule(ARModule.HUB)
      }
      showHistory -> {
        showHistory = false
      }
      isCameraActive -> {
        closeARCameraInternal()
      }
      else -> {
        activity?.finish()
      }
    }
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Color(0xFF0144B3))
  ) {
    Column(modifier = Modifier.fillMaxSize()) {
      // Top Control Bar: Displayed on Home Hub
      if (currentModule == ARModule.HUB) {
        TopBar(
          currentModule = currentModule,
          hasCameraPermission = hasCameraPermission,
          isCameraActive = isCameraActive,
          onNavigateHome = { selectModule(ARModule.HUB) },
          onToggleCamera = {},
          showCameraButton = false,
          onReload = { reloadCurrentModule() },
          onOpenHelp = { showHelpDialog = true }
        )
      }

      // Camera Permission Banner (shown inside AR modules if permission denied)
      if (!hasCameraPermission && currentModule.isWebXRModule) {
        CameraPermissionBanner(
          onRequestPermission = { permissionLauncher.launch(Manifest.permission.CAMERA) }
        )
      }

      // Main Content Container
      Box(
        modifier = Modifier
          .weight(1f)
          .fillMaxWidth()
      ) {
        // Native Android Camera2 Preview behind the UI/WebView when AR camera is active
        if (isCameraActive && hasCameraPermission && currentModule.isWebXRModule) {
          if (arCoreSupported == true && !arCoreFailed) {
            // ARCore: kamera + pelacakan posisi HP & lantai -> objek menempel di lantai
            ArCoreCameraView(
              modifier = Modifier.fillMaxSize(),
              onFailed = { arCoreFailed = true }
            )
          } else {
            NativeARCameraPreview(
              modifier = Modifier.fillMaxSize()
            )
          }
        }

        // Persistent 3D WebXR WebView: warm and persistent across navigation
        if (!isInitialSplash) {
          key(webViewGeneration) {
            AndroidView(
              modifier = if (currentModule.isWebXRModule) {
                Modifier
                  .fillMaxSize()
                  .testTag("ar_webview")
              } else {
                Modifier.size(0.dp)
              },
              factory = { ctx ->
                WebView(ctx).apply {
                  layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                  )
                  setBackgroundColor(android.graphics.Color.TRANSPARENT)
                  setLayerType(View.LAYER_TYPE_NONE, null)
                  // Renderer WebView diprioritaskan selama terlihat (HP RAM kecil
                  // tidak mudah mematikannya saat adegan 3D berat berjalan).
                  if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                    setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, true)
                  }

                  settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    databaseEnabled = false
                    safeBrowsingEnabled = false
                    mediaPlaybackRequiresUserGesture = false
                    allowFileAccess = true
                    allowContentAccess = true
                    useWideViewPort = true
                    loadWithOverviewMode = true
                    mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                    cacheMode = WebSettings.LOAD_NO_CACHE
                    displayZoomControls = false
                    builtInZoomControls = false
                  }

                  addJavascriptInterface(
                    AndroidARBridge(
                      onCameraStatusChanged = { active ->
                        post {
                          if (active && !hasCameraPermission) {
                            permissionLauncher.launch(Manifest.permission.CAMERA)
                          } else {
                            isCameraActive = active
                          }
                        }
                      },
                      onRequestCameraPermission = {
                        post {
                          if (!hasCameraPermission) {
                            permissionLauncher.launch(Manifest.permission.CAMERA)
                          }
                        }
                      },
                      onRecordProgress = { json -> ProgressRepository.record(ctx, json) },
                      onNavigateHome = { post { selectModule(ARModule.HUB) } },
                      onToggleCamera = { post { toggleCamera() } },
                      onOpenHelp = { post { showHelpDialog = true } },
                      appControls = true,
                      onChooseARMode = { post { showArModeChooser = true } }
                    ),
                    "AndroidBridge"
                  )

                  setDownloadListener { url, _, _, mimeType, _ ->
                    try {
                      val sendIntent = Intent(Intent.ACTION_SEND).apply {
                        type = mimeType.ifBlank { "text/plain" }
                        putExtra(Intent.EXTRA_TEXT, url)
                        putExtra(Intent.EXTRA_TITLE, "Unduh Data AR")
                      }
                      ctx.startActivity(Intent.createChooser(sendIntent, "Bagikan / Simpan"))
                    } catch (_: Exception) {}
                  }

                  webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(
                      view: WebView?,
                      request: WebResourceRequest?
                    ): WebResourceResponse? {
                      val uri = request?.url ?: return null
                      val path = uri.path ?: return null
                      OfflineFontResolver.intercept(ctx, uri)?.let { return it }
                      OfflineFontResolver.blockExternal(uri)?.let { return it }

                      // Serve explicit /assets/ paths with proper 3D/WebXR MIME & CORS headers
                      if (path.startsWith("/assets/")) {
                        val assetRelative = path.removePrefix("/assets/").trimStart('/')
                        if (
                          assetRelative.endsWith(".glb") ||
                          assetRelative.endsWith(".gltf") ||
                          assetRelative.endsWith(".bin")
                        ) {
                          val stream = runCatching { ctx.assets.open(assetRelative) }.getOrNull()
                          if (stream != null) {
                            return WebResourceResponse(
                              resolveMimeType(assetRelative),
                              "UTF-8",
                              200,
                              "OK",
                              CORS_HEADERS,
                              stream
                            )
                          }
                        }
                        val defaultResponse = assetLoader.shouldInterceptRequest(uri)
                        if (defaultResponse != null) {
                          defaultResponse.responseHeaders =
                            (defaultResponse.responseHeaders ?: emptyMap()) + CORS_HEADERS
                          return defaultResponse
                        }
                      }

                      // Fallback for root-relative asset requests
                      val cleanPath = path.trimStart('/')
                      val activeModId = activeModuleRef.get().id
                      val candidates = listOf(
                        "public/$activeModId/$cleanPath",
                        "public/$cleanPath"
                      )
                      for (candidate in candidates) {
                        val stream = runCatching { ctx.assets.open(candidate) }.getOrNull()
                        if (stream != null) {
                          return WebResourceResponse(
                            resolveMimeType(cleanPath),
                            "UTF-8",
                            200,
                            "OK",
                            CORS_HEADERS,
                            stream
                          )
                        }
                      }
                      return null
                    }

                    override fun shouldOverrideUrlLoading(
                      view: WebView?,
                      request: WebResourceRequest?
                    ): Boolean {
                      val url = request?.url?.toString() ?: return false
                      if (url.startsWith("https://appassets.androidplatform.net/")) {
                        ARModule.fromUrl(url)?.let { detected ->
                          if (detected == ARModule.HUB) {
                            selectModule(ARModule.HUB)
                            return true
                          }
                          lastLoadedPath = detected.path
                          activeModuleRef.set(detected)
                          currentModule = detected
                        }
                        return false
                      }
                      return try {
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, request.url))
                        true
                      } catch (_: Exception) {
                        false
                      }
                    }

                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                      super.onPageStarted(view, url, favicon)
                      if (url != "about:blank") {
                        isLoading = true
                        isLoadError = false
                      }
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                      super.onPageFinished(view, url)
                      isLoading = false
                      if (url != "about:blank") {
                        try {
                          view?.onResume()
                          view?.resumeTimers()
                        } catch (_: Exception) {}
                        injectCameraScript(view)
                        if (isCameraActive) {
                          view?.evaluateJavascript(
                            "window.__openARCamera && window.__openARCamera(true);",
                            null
                          )
                        }
                      }
                    }

                    override fun onReceivedError(
                      view: WebView?,
                      request: WebResourceRequest?,
                      error: WebResourceError?
                    ) {
                      super.onReceivedError(view, request, error)
                      if (request?.isForMainFrame == true) {
                        isLoading = false
                        isLoadError = true
                      }
                    }

                    override fun onRenderProcessGone(
                      view: WebView?,
                      detail: RenderProcessGoneDetail?
                    ): Boolean {
                      val crashed = detail?.didCrash() == true
                      android.util.Log.w("ARWebView", "onRenderProcessGone caught: didCrash=$crashed")
                      try {
                        view?.stopLoading()
                        (view?.parent as? ViewGroup)?.removeView(view)
                        view?.destroy()
                      } catch (_: Exception) {}
                      if (webViewRef === view) {
                        webViewRef = null
                      }
                      lastLoadedPath = ""
                      isLoading = false
                      if (webViewGeneration < 2) {
                        isLoadError = false
                        webViewGeneration += 1
                      } else {
                        isLoadError = true
                      }
                      return true
                    }
                  }

                  webChromeClient = object : WebChromeClient() {
                    override fun onPermissionRequest(request: PermissionRequest?) {
                      request?.let { req ->
                        post {
                          try {
                            // Deny VIDEO_CAPTURE and AUDIO_CAPTURE to prevent Chromium cr_VideoCapture from spinning up.
                            // The camera is previewed natively in Android behind the transparent WebView.
                            val nonMedia = req.resources.filter {
                              it != PermissionRequest.RESOURCE_VIDEO_CAPTURE &&
                                it != PermissionRequest.RESOURCE_AUDIO_CAPTURE
                            }.toTypedArray()
                            if (nonMedia.isNotEmpty()) {
                              req.grant(nonMedia)
                            } else {
                              req.deny()
                            }
                          } catch (_: Exception) {}
                        }
                      }
                    }

                    override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                      consoleMessage?.let {
                        android.util.Log.d(
                          "ARWebView",
                          "${it.message()} [${it.sourceId()}:${it.lineNumber()}]"
                        )
                      }
                      return super.onConsoleMessage(consoleMessage)
                    }
                  }

                  webViewRef = this
                  if (currentModule.isWebXRModule) {
                    val initialUrl = "$ASSET_BASE_URL${currentModule.path}"
                    lastLoadedPath = currentModule.path
                    loadUrl(initialUrl)
                  }
                }
              },
              update = { webView ->
                if (currentModule.isWebXRModule) {
                  try {
                    webView.onResume()
                    webView.resumeTimers()
                  } catch (_: Exception) {}
                  if (lastLoadedPath != currentModule.path) {
                    lastLoadedPath = currentModule.path
                    val targetUrl = "$ASSET_BASE_URL${currentModule.path}"
                    webView.loadUrl(targetUrl)
                  }
                } else {
                  if (lastLoadedPath.isNotEmpty()) {
                    lastLoadedPath = ""
                    webView.loadUrl("about:blank")
                  }
                  try {
                    webView.onPause()
                  } catch (_: Exception) {}
                }
              }
            )
          }
        }

        // Native Jetpack Compose Beranda (Home Hub)
        if (currentModule == ARModule.HUB) {
          HomeHubScreen(
            isCameraActive = isCameraActive,
            onSelectModule = { module -> selectModule(module) },
            onStartWithCamera = {},
            onOpenPrivacyPolicy = { showPrivacyPolicy = true },
            onOpenHistory = { showHistory = true },
            modifier = Modifier.fillMaxSize()
          )
        }

        // Mode AR Barcode Scanner: 3D Object Projection directly on QR Marker Point
        if (currentModule == ARModule.BARCODE) {
          ARBarcodeScannerScreen(
            hasCameraPermission = hasCameraPermission,
            onRequestPermission = { permissionLauncher.launch(Manifest.permission.CAMERA) },
            onNavigateHome = {
              // Kembali ke modul asal (bila dibuka dari tombol Mode AR modul)
              val back = scannerModule ?: ARModule.HUB
              scannerModule = null
              selectModule(back)
            },
            lockedModule = scannerModule
          )
        }

        // Kontrol modul (Kembali, Kamera AR, Panduan) kini berada di header seragam
        // di dalam halaman modul (ar-ui.js) dan memanggil AndroidBridge, sehingga
        // tidak ada lagi baris tombol melayang yang menumpuk di atas header modul.

        // Module Loading Overlay (only for 3D WebXR modules)
        if (currentModule.isWebXRModule && isLoading && !isLoadError && !isInitialSplash) {
          ARLoadingScreen(
            isInitialLaunch = false,
            moduleTitle = currentModule.title
          )
        }

        // Error Retry View (only for 3D WebXR modules)
        if (isLoadError && currentModule.isWebXRModule) {
          Box(
            modifier = Modifier
              .fillMaxSize()
              .background(Color(0xFF06204F))
              .padding(24.dp),
            contentAlignment = Alignment.Center
          ) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.Center
            ) {
              Icon(
                imageVector = Icons.Default.WarningAmber,
                contentDescription = null,
                tint = Color(0xFFF87171),
                modifier = Modifier.size(56.dp)
              )
              Spacer(modifier = Modifier.height(12.dp))
              Text(
                text = "Gagal Memuat Modul AR",
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
              )
              Spacer(modifier = Modifier.height(6.dp))
              Text(
                text = "Terjadi kendala saat merender elemen 3D. Silakan coba muat ulang atau kembali ke Beranda.",
                color = Color(0xFF94A3B8),
                fontSize = 12.sp,
                textAlign = TextAlign.Center
              )
              Spacer(modifier = Modifier.height(20.dp))
              Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                  onClick = {
                    isLoadError = false
                    isLoading = true
                    webViewGeneration += 1
                  },
                  colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF42AFFF)),
                  shape = RoundedCornerShape(10.dp),
                  modifier = Modifier.testTag("btn_retry_module")
                ) {
                  Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                  )
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Coba Lagi", color = Color(0xFF06204F), fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                  onClick = { selectModule(ARModule.HUB) },
                  shape = RoundedCornerShape(10.dp)
                ) {
                  Text("Ke Beranda", color = Color.White)
                }
              }
            }
          }
        }
      }
    }

    // Full-screen Startup Loading Screen (AR Matematika)
    AnimatedVisibility(
      visible = isInitialSplash,
      enter = fadeIn(),
      exit = fadeOut(tween(400))
    ) {
      ARLoadingScreen(
        isInitialLaunch = true,
        moduleTitle = ""
      )
    }

    // Help Dialog
    if (showHelpDialog) {
      HelpDialog(
        onDismiss = { showHelpDialog = false },
        onOpenPrivacyPolicy = { showPrivacyPolicy = true }
      )
    }

    // Pilihan mode AR (dari tombol "Mode AR" di header modul)
    if (showArModeChooser) {
      ArModeChooserDialog(
        moduleTitle = currentModule.title,
        onCamera = {
          showArModeChooser = false
          toggleCamera()
        },
        onScanQr = {
          showArModeChooser = false
          if (currentModule.isWebXRModule) {
            scannerModule = currentModule
            selectModule(ARModule.BARCODE)
          }
        },
        onDismiss = { showArModeChooser = false }
      )
    }

    // Riwayat Pengerjaan (offline)
    if (showHistory) {
      HistoryScreen(onDismiss = { showHistory = false })
    }

    // Privacy Policy Dialog
    if (showPrivacyPolicy) {
      PrivacyPolicyDialog(onDismiss = { showPrivacyPolicy = false })
    }

    // Camera Notice Dialog
    if (showCameraNotice) {
      AlertDialog(
        onDismissRequest = { showCameraNotice = false },
        title = {
          Text("Izin Kamera Diperlukan", fontWeight = FontWeight.Bold, color = Color.White)
        },
        text = {
          Text(
            "Fitur AR Kamera memerlukan izin akses kamera agar video dunia nyata dapat tampil sebagai latar belakang objek 3D matematika.",
            color = Color(0xFFCBD5E1),
            fontSize = 13.sp
          )
        },
        confirmButton = {
          Button(
            onClick = {
              showCameraNotice = false
              permissionLauncher.launch(Manifest.permission.CAMERA)
            },
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF42AFFF))
          ) {
            Text("Izinkan Kamera", color = Color(0xFF06204F), fontWeight = FontWeight.Bold)
          }
        },
        dismissButton = {
          TextButton(onClick = { showCameraNotice = false }) {
            Text("Nanti", color = Color(0xFF94A3B8))
          }
        },
        containerColor = Color(0xFF0F2350)
      )
    }
  }

  // Aplikasi ke latar belakang (tombol Home / layar dikunci): jeda WebView agar
  // adegan 3D tidak terus merender di belakang layar (hemat baterai, HP tidak
  // panas). Saat kembali, timer JS dilanjutkan (global untuk semua WebView,
  // termasuk WebView mode QR) dan WebView modul dilanjutkan bila sedang dibuka.
  val appLifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
  DisposableEffect(appLifecycleOwner) {
    val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
      val wv = webViewRef
      when (event) {
        androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> try {
          wv?.onPause()
          wv?.pauseTimers()
        } catch (_: Exception) {}
        androidx.lifecycle.Lifecycle.Event.ON_RESUME -> try {
          wv?.resumeTimers()
          if (currentModule.isWebXRModule) wv?.onResume()
        } catch (_: Exception) {}
        else -> {}
      }
    }
    appLifecycleOwner.lifecycle.addObserver(observer)
    onDispose { appLifecycleOwner.lifecycle.removeObserver(observer) }
  }

  // Lifecycle cleanup
  DisposableEffect(Unit) {
    onDispose {
      closeARCameraInternal()
      webViewRef?.let { wv ->
        try {
          (wv.parent as? ViewGroup)?.removeView(wv)
          wv.destroy()
        } catch (_: Exception) {}
      }
    }
  }
}

private fun resolveMimeType(path: String): String {
  val lower = path.lowercase()
  return when {
    lower.endsWith(".png") -> "image/png"
    lower.endsWith(".jpg") || lower.endsWith(".jpeg") -> "image/jpeg"
    lower.endsWith(".webp") -> "image/webp"
    lower.endsWith(".svg") -> "image/svg+xml"
    lower.endsWith(".ico") -> "image/x-icon"
    lower.endsWith(".json") -> "application/json"
    lower.endsWith(".js") || lower.endsWith(".mjs") -> "application/javascript"
    lower.endsWith(".css") -> "text/css"
    lower.endsWith(".html") -> "text/html"
    lower.endsWith(".glb") -> "model/gltf-binary"
    lower.endsWith(".gltf") -> "model/gltf+json"
    lower.endsWith(".bin") -> "application/octet-stream"
    lower.endsWith(".woff2") -> "font/woff2"
    lower.endsWith(".woff") -> "font/woff"
    lower.endsWith(".ttf") -> "font/ttf"
    lower.endsWith(".wasm") -> "application/wasm"
    else -> "application/octet-stream"
  }
}
