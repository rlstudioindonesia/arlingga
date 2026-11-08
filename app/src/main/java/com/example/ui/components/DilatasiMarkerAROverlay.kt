package com.example.ui.components

import android.annotation.SuppressLint
import android.view.View
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebViewAssetLoader
import com.example.model.ARModule
import com.example.ui.screens.ARCameraScript
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference

private const val ASSET_MARKER_BASE_URL = "https://appassets.androidplatform.net/assets/"

private val MARKER_CORS_HEADERS = mapOf(
  "Access-Control-Allow-Origin" to "*",
  "Access-Control-Allow-Methods" to "GET, HEAD, OPTIONS",
  "Cache-Control" to "no-cache"
)

/**
 * Renders the exact Three.js 3D AR scene & UI (`public/<module>/index.html?marker=1`)
 * transparently over the live camera feed and anchors it to the scanned QR code coordinates
 * `(qrNormalizedX, qrNormalizedY, qrNormalizedScale)` without navigating away from the scanner.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun DilatasiMarkerAROverlay(
  isVisible: Boolean,
  targetModule: ARModule = ARModule.ROTASI,
  qrNormalizedX: Float,
  qrNormalizedY: Float,
  qrNormalizedScale: Float,
  isQrLiveTracked: Boolean,
  onRescan: () -> Unit,
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  var webViewRef by remember { mutableStateOf<WebView?>(null) }
  var isPageReady by remember { mutableStateOf(false) }
  var lastLoadedUrl by remember { mutableStateOf("") }
  val activeModRef = remember { AtomicReference(targetModule) }
  activeModRef.set(targetModule)

  val targetUrl = "$ASSET_MARKER_BASE_URL${targetModule.path}?marker=1"

  val assetLoader = remember {
    WebViewAssetLoader.Builder()
      .setDomain("appassets.androidplatform.net")
      .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context))
      .build()
  }

  fun syncMarkerPose(wv: WebView?) {
    if (wv == null || !isPageReady) return
    val js = String.format(
      Locale.US,
      "if (window.__openARCamera) { window.__openARCamera(true); } " +
        "if (window.__setQRMarkerPose) { window.__setQRMarkerPose(%.4f, %.4f, %.4f); }",
      qrNormalizedX,
      qrNormalizedY,
      qrNormalizedScale
    )
    wv.evaluateJavascript(js, null)
  }

  LaunchedEffect(isVisible, isPageReady, targetModule, qrNormalizedX, qrNormalizedY, qrNormalizedScale) {
    if (isVisible && isPageReady) {
      syncMarkerPose(webViewRef)
    }
  }

  DisposableEffect(Unit) {
    onDispose {
      webViewRef?.let { wv ->
        try {
          (wv.parent as? ViewGroup)?.removeView(wv)
          wv.destroy()
        } catch (_: Exception) {}
      }
      webViewRef = null
    }
  }

  AndroidView(
    modifier = modifier
      .alpha(if (isVisible) 1f else 0f)
      .testTag("dilatasi_qr_ar_canvas"),
    factory = { ctx ->
      WebView(ctx).apply {
        layoutParams = ViewGroup.LayoutParams(
          ViewGroup.LayoutParams.MATCH_PARENT,
          ViewGroup.LayoutParams.MATCH_PARENT
        )
        setBackgroundColor(android.graphics.Color.TRANSPARENT)
        setLayerType(View.LAYER_TYPE_NONE, null)
        visibility = if (isVisible) View.VISIBLE else View.INVISIBLE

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

        webViewClient = object : WebViewClient() {
          override fun shouldInterceptRequest(
            view: WebView?,
            request: WebResourceRequest?
          ): WebResourceResponse? {
            val uri = request?.url ?: return null
            val path = uri.path ?: return null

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
                    resolveMarkerMimeType(assetRelative),
                    "UTF-8",
                    200,
                    "OK",
                    MARKER_CORS_HEADERS,
                    stream
                  )
                }
              }
              val defaultResponse = assetLoader.shouldInterceptRequest(uri)
              if (defaultResponse != null) {
                defaultResponse.responseHeaders =
                  (defaultResponse.responseHeaders ?: emptyMap()) + MARKER_CORS_HEADERS
                return defaultResponse
              }
            }

            val cleanPath = path.trimStart('/')
            val activeId = activeModRef.get().id
            val candidates = listOf(
              "public/$activeId/$cleanPath",
              "public/$cleanPath"
            )
            for (candidate in candidates) {
              val stream = runCatching { ctx.assets.open(candidate) }.getOrNull()
              if (stream != null) {
                return WebResourceResponse(
                  resolveMarkerMimeType(cleanPath),
                  "UTF-8",
                  200,
                  "OK",
                  MARKER_CORS_HEADERS,
                  stream
                )
              }
            }
            return null
          }

          override fun onPageFinished(view: WebView?, url: String?) {
            super.onPageFinished(view, url)
            if (url != null && url != "about:blank") {
              try {
                view?.onResume()
                view?.resumeTimers()
              } catch (_: Exception) {}
              val script = ARCameraScript.getScript(ctx)
              if (script.isNotBlank()) {
                view?.evaluateJavascript(script, null)
              }
              isPageReady = true
              syncMarkerPose(view)
            }
          }
        }

        webChromeClient = object : WebChromeClient() {
          override fun onPermissionRequest(request: PermissionRequest?) {
            request?.let { req ->
              post {
                try {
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
            return super.onConsoleMessage(consoleMessage)
          }
        }

        webViewRef = this
        if (isVisible) {
          lastLoadedUrl = targetUrl
          loadUrl(targetUrl)
        }
      }
    },
    update = { webView ->
      webView.visibility = if (isVisible) View.VISIBLE else View.INVISIBLE
      if (isVisible) {
        try {
          webView.onResume()
          webView.resumeTimers()
        } catch (_: Exception) {}
        if (lastLoadedUrl != targetUrl) {
          isPageReady = false
          lastLoadedUrl = targetUrl
          webView.loadUrl(targetUrl)
        } else {
          syncMarkerPose(webView)
        }
      } else if (lastLoadedUrl.isNotEmpty()) {
        isPageReady = false
        lastLoadedUrl = ""
        webView.loadUrl("about:blank")
      }
    }
  )
}

private fun resolveMarkerMimeType(path: String): String {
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
