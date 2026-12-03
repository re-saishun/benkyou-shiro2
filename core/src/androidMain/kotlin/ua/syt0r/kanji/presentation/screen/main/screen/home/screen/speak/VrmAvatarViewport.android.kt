package ua.syt0r.kanji.presentation.screen.main.screen.home.screen.speak

import android.annotation.SuppressLint
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay
import ua.syt0r.kanji.core.speak.SpeakCameraFraming
import ua.syt0r.kanji.core.speak.SpeakCharacter
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.util.Locale

private const val TAG = "VrmAvatarViewport"

private class VrmWebViewStateHolder {
    @Volatile
    var latestModelPath: String = ""
    var webView: WebView? = null
    var loadedModelKey: String? = null
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
actual fun VrmAvatarViewport(
    character: SpeakCharacter,
    modelFilePath: String,
    framing: SpeakCameraFraming,
    audioVolume: Float,
    isSpeaking: Boolean,
    isListening: Boolean,
    emotion: String,
    mood: Int,
    isCallLive: Boolean,
    onModelLoaded: () -> Unit,
    onModelError: (String) -> Unit,
    onCharacterTouched: (String) -> Unit,
    modifier: Modifier
) {
    val context = LocalContext.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val currentOnLoaded by rememberUpdatedState(onModelLoaded)
    val currentOnError by rememberUpdatedState(onModelError)
    val currentOnTouched by rememberUpdatedState(onCharacterTouched)
    val holder = remember { VrmWebViewStateHolder() }

    var engineReady by remember { mutableStateOf(false) }
    var modelFinishedLoading by remember { mutableStateOf(false) }
    var hasReportedError by remember { mutableStateOf(false) }

    holder.latestModelPath = modelFilePath

    val modelUrl = remember(character.id, modelFilePath) {
        val fileStamp = runCatching { File(modelFilePath).lastModified() }.getOrDefault(0L)
        "https://local.vrm.shiro/models/${character.id}.vrm?t=$fileStamp"
    }

    val bridge = remember {
        object {
            @JavascriptInterface
            fun onEngineReady() {
                mainHandler.post {
                    engineReady = true
                }
            }

            @JavascriptInterface
            fun onVrmLoaded() {
                mainHandler.post {
                    modelFinishedLoading = true
                    hasReportedError = false
                    currentOnLoaded()
                }
            }

            @JavascriptInterface
            fun onVrmError(message: String?) {
                mainHandler.post {
                    hasReportedError = true
                    val err = message?.takeIf { it.isNotBlank() } ?: "Gagal memuat model VRM."
                    Log.e(TAG, "VRM JS error: $err")
                    currentOnError(err)
                }
            }

            @JavascriptInterface
            fun onCharacterTouched(region: String?) {
                mainHandler.post {
                    currentOnTouched(region ?: "body")
                }
            }
        }
    }

    val webView = remember {
        WebView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setLayerType(View.LAYER_TYPE_HARDWARE, null)
            setBackgroundColor(Color.TRANSPARENT)
            setOnTouchListener { v, event ->
                when (event.actionMasked) {
                    android.view.MotionEvent.ACTION_DOWN,
                    android.view.MotionEvent.ACTION_MOVE,
                    android.view.MotionEvent.ACTION_POINTER_DOWN -> {
                        v.parent?.requestDisallowInterceptTouchEvent(true)
                    }
                }
                false
            }
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                allowFileAccess = false
                allowContentAccess = false
                cacheMode = WebSettings.LOAD_DEFAULT
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                mediaPlaybackRequiresUserGesture = false
            }
            addJavascriptInterface(bridge, "ShiroVrmBridge")
            webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                    consoleMessage?.let {
                        Log.d(TAG, "[JS:${it.messageLevel()}] ${it.message()} (${it.lineNumber()})")
                    }
                    return true
                }
            }
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?
                ): WebResourceResponse? {
                    val reqUrl = request?.url ?: return super.shouldInterceptRequest(view, request)
                    if (reqUrl.host == "local.vrm.shiro" && reqUrl.path?.startsWith("/models/") == true) {
                        if (request.method.equals("OPTIONS", ignoreCase = true)) {
                            return WebResourceResponse(
                                "text/plain",
                                "UTF-8",
                                200,
                                "OK",
                                mapOf(
                                    "Access-Control-Allow-Origin" to "*",
                                    "Access-Control-Allow-Methods" to "GET, OPTIONS",
                                    "Access-Control-Allow-Headers" to "*"
                                ),
                                ByteArrayInputStream(ByteArray(0))
                            )
                        }
                        val file = File(holder.latestModelPath)
                        if (file.exists() && file.isFile) {
                            return runCatching {
                                WebResourceResponse(
                                    "model/gltf-binary",
                                    null,
                                    200,
                                    "OK",
                                    mapOf(
                                        "Access-Control-Allow-Origin" to "*",
                                        "Content-Length" to file.length().toString(),
                                        "Cache-Control" to "no-store"
                                    ),
                                    FileInputStream(file)
                                )
                            }.getOrNull()
                        }
                    }
                    return super.shouldInterceptRequest(view, request)
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?
                ) {
                    super.onReceivedError(view, request, error)
                    if (request?.isForMainFrame == true) {
                        val desc = error?.description?.toString() ?: "WebView error"
                        Log.e(TAG, "WebView main frame error: $desc")
                    }
                }
            }
            holder.webView = this
            loadDataWithBaseURL(
                "https://local.vrm.shiro/",
                VRM_VIEWER_HTML,
                "text/html",
                "UTF-8",
                null
            )
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            holder.webView = null
            runCatching {
                webView.removeJavascriptInterface("ShiroVrmBridge")
                webView.stopLoading()
                webView.destroy()
            }
        }
    }

    // Watchdog in case 3D engine CDN scripts fail to download or WebGL hangs
    LaunchedEffect(modelUrl, engineReady, modelFinishedLoading, hasReportedError) {
        if (!modelFinishedLoading && !hasReportedError) {
            delay(20_000L)
            if (!modelFinishedLoading && !hasReportedError) {
                val reason = if (!engineReady) {
                    "Gagal memuat engine 3D (periksa koneksi internet)."
                } else {
                    "Waktu muat model VRM habis."
                }
                currentOnError(reason)
            }
        }
    }

    LaunchedEffect(engineReady, modelUrl) {
        if (engineReady && modelFilePath.isNotBlank() && holder.loadedModelKey != modelUrl) {
            holder.loadedModelKey = modelUrl
            modelFinishedLoading = false
            hasReportedError = false
            val js = "window.loadVrmModel(${jsQuote(modelUrl)}, ${jsQuote(framing.jsValue)});"
            webView.evaluateJavascript(js, null)
        }
    }

    LaunchedEffect(engineReady, framing) {
        if (engineReady) {
            webView.evaluateJavascript("window.setCameraFraming(${jsQuote(framing.jsValue)});", null)
        }
    }

    LaunchedEffect(engineReady, audioVolume, isSpeaking, isListening, emotion, mood, isCallLive) {
        if (engineReady) {
            val volStr = String.format(Locale.US, "%.4f", audioVolume.coerceIn(0f, 1f))
            val js = "window.updateAvatarState($volStr, $isSpeaking, $isListening, ${jsQuote(emotion)}, $mood, $isCallLive);"
            webView.evaluateJavascript(js, null)
        }
    }

    AndroidView(
        factory = { webView },
        update = { view ->
            if (view.layoutParams == null ||
                view.layoutParams.width != ViewGroup.LayoutParams.MATCH_PARENT ||
                view.layoutParams.height != ViewGroup.LayoutParams.MATCH_PARENT
            ) {
                view.layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            }
        },
        modifier = modifier
    )
}

private fun jsQuote(value: String): String {
    val escaped = value
        .replace("\\", "\\\\")
        .replace("'", "\\'")
        .replace("\n", "")
        .replace("\r", "")
    return "'$escaped'"
}

private val VRM_VIEWER_HTML = """
<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
  <style>
    html, body {
      margin: 0;
      padding: 0;
      width: 100%;
      height: 100%;
      overflow: hidden;
      background: transparent;
      touch-action: none;
    }
    canvas {
      display: block;
      width: 100%;
      height: 100%;
    }
  </style>
  <script>
    window.__pendingVrmLoad = null;
    window.__pendingFraming = null;
    window.__pendingAvatarState = null;

    window.loadVrmModel = function(url, framing) {
      window.__pendingVrmLoad = { url: url, framing: framing };
      if (window.__realLoadVrmModel) {
        window.__realLoadVrmModel(url, framing);
      }
    };

    window.setCameraFraming = function(framing) {
      window.__pendingFraming = framing;
      if (window.__realSetCameraFraming) {
        window.__realSetCameraFraming(framing);
      }
    };

    window.updateAvatarState = function(volume, isSpeaking, isListening, emotion, mood, isCallLive) {
      window.__pendingAvatarState = {
        volume: volume,
        isSpeaking: isSpeaking,
        isListening: isListening,
        emotion: emotion,
        mood: mood,
        isCallLive: isCallLive
      };
      if (window.__realUpdateAvatarState) {
        window.__realUpdateAvatarState(volume, isSpeaking, isListening, emotion, mood, isCallLive);
      }
    };

    window.addEventListener('error', function(e) {
      if (window.ShiroVrmBridge && !window.__reportedFatal) {
        var msg = e && e.message ? e.message : 'Script error';
        if (msg.indexOf('module') !== -1 || msg.indexOf('import') !== -1 || msg.indexOf('WebGL') !== -1) {
          window.__reportedFatal = true;
          window.ShiroVrmBridge.onVrmError(msg);
        }
      }
    });
  </script>
  <script type="importmap">
    {
      "imports": {
        "three": "https://cdn.jsdelivr.net/npm/three@0.169.0/build/three.module.js",
        "three/addons/": "https://cdn.jsdelivr.net/npm/three@0.169.0/examples/jsm/",
        "@pixiv/three-vrm": "https://cdn.jsdelivr.net/npm/@pixiv/three-vrm@3.1.2/lib/three-vrm.module.min.js"
      }
    }
  </script>
</head>
<body>
  <script type="module">
    import * as THREE from 'three';
    import { GLTFLoader } from 'three/addons/loaders/GLTFLoader.js';
    import { VRMLoaderPlugin, VRMUtils } from '@pixiv/three-vrm';

    function safeWidth() {
      return Math.max(window.innerWidth || document.documentElement.clientWidth || 360, 1);
    }

    function safeHeight() {
      return Math.max(window.innerHeight || document.documentElement.clientHeight || 380, 1);
    }

    let renderer;
    try {
      renderer = new THREE.WebGLRenderer({ alpha: true, antialias: true, powerPreference: 'high-performance' });
    } catch (e) {
      if (window.ShiroVrmBridge) {
        window.ShiroVrmBridge.onVrmError('WebGL tidak tersedia di perangkat ini.');
      }
      throw e;
    }

    renderer.setClearColor(0x000000, 0);
    renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));
    renderer.setSize(safeWidth(), safeHeight(), false);
    renderer.outputColorSpace = THREE.SRGBColorSpace;
    document.body.appendChild(renderer.domElement);

    const scene = new THREE.Scene();
    const camera = new THREE.PerspectiveCamera(28, safeWidth() / safeHeight(), 0.05, 50.0);
    camera.position.set(0, 1.35, 1.6);

    const hemiLight = new THREE.HemisphereLight(0xfff8f2, 0xbec7d6, 1.4);
    scene.add(hemiLight);

    const dirLight = new THREE.DirectionalLight(0xffffff, 1.6);
    dirLight.position.set(0.8, 1.8, 1.8);
    scene.add(dirLight);

    const rimLight = new THREE.DirectionalLight(0xdce8ff, 0.55);
    rimLight.position.set(-1.2, 1.2, -1.2);
    scene.add(rimLight);

    const loader = new GLTFLoader();
    loader.register((parser) => new VRMLoaderPlugin(parser));

    let currentVrm = null;
    let currentFraming = window.__pendingFraming || 'waist';
    let targetCameraPos = new THREE.Vector3(0, 1.25, 1.6);
    let targetLookAt = new THREE.Vector3(0, 1.15, 0);
    let currentLookAt = new THREE.Vector3(0, 1.15, 0);

    const avatarState = {
      volume: 0,
      isSpeaking: false,
      isListening: false,
      emotion: 'neutral',
      mood: 0,
      isCallLive: false
    };

    const smoothExpr = {
      aa: 0,
      oh: 0,
      happy: 0,
      sad: 0,
      angry: 0,
      relaxed: 0,
      surprised: 0,
      blink: 0
    };

    let armCalib = {
      lDownSign: -1,
      rDownSign: 1,
      lFwdSign: 1,
      rFwdSign: 1,
      lElbowSign: -1,
      rElbowSign: 1
    };

    const poseState = {
      speakBlend: 0,
      listenBlend: 0,
      hipsBaseY: 0,
      hasHipsBaseY: false,
      lUpperX: 0, lUpperY: 0, lUpperZ: 0,
      rUpperX: 0, rUpperY: 0, rUpperZ: 0,
      lLowerX: 0, lLowerY: 0, lLowerZ: 0,
      rLowerX: 0, rLowerY: 0, rLowerZ: 0,
      lHandX: 0, lHandY: 0, lHandZ: 0,
      rHandX: 0, rHandY: 0, rHandZ: 0,
      lShoulderZ: 0, rShoulderZ: 0
    };

    let nextBlinkTime = 2.0;
    let blinkProgress = -1;
    let baseSceneRotY = 0;
    const clock = new THREE.Clock();

    const touchCtrl = {
      targetYaw: 0,
      currentYaw: 0,
      targetPanX: 0,
      currentPanX: 0,
      targetPanY: 0,
      currentPanY: 0,
      targetZoom: 1.0,
      currentZoom: 1.0,
      reactionType: 'none',
      reactionTimer: 0,
      reactionDuration: 1.5
    };

    (function setupTouchGestures() {
      const canvas = renderer.domElement;
      let activeMode = 'none'; // 'one', 'two'
      let startX = 0, startY = 0, lastX = 0, lastY = 0;
      let startTime = 0, movedDist = 0, lastTapTime = 0;
      let prevPinchDist = 0, prevMidX = 0, prevMidY = 0;

      function touchDist(t0, t1) {
        const dx = t1.clientX - t0.clientX;
        const dy = t1.clientY - t0.clientY;
        return Math.hypot(dx, dy);
      }

      function triggerTapReaction(clientY) {
        const h = safeHeight();
        const relY = clientY / Math.max(h, 1);
        let type = 'wave';
        let dur = 1.75;
        if (relY < 0.38) {
          type = 'headpat';
          dur = 1.55;
        } else if (relY > 0.70) {
          type = 'bow';
          dur = 1.35;
        }
        touchCtrl.reactionType = type;
        touchCtrl.reactionDuration = dur;
        touchCtrl.reactionTimer = dur;
        if (window.ShiroVrmBridge && window.ShiroVrmBridge.onCharacterTouched) {
          window.ShiroVrmBridge.onCharacterTouched(type);
        }
      }

      function resetView() {
        touchCtrl.targetYaw = 0;
        touchCtrl.targetPanX = 0;
        touchCtrl.targetPanY = 0;
        touchCtrl.targetZoom = 1.0;
      }

      canvas.addEventListener('touchstart', (e) => {
        if (!currentVrm) return;
        e.preventDefault();
        if (e.touches.length === 1) {
          activeMode = 'one';
          const t = e.touches[0];
          startX = lastX = t.clientX;
          startY = lastY = t.clientY;
          startTime = performance.now();
          movedDist = 0;
        } else if (e.touches.length >= 2) {
          activeMode = 'two';
          const t0 = e.touches[0];
          const t1 = e.touches[1];
          prevPinchDist = touchDist(t0, t1);
          prevMidX = (t0.clientX + t1.clientX) * 0.5;
          prevMidY = (t0.clientY + t1.clientY) * 0.5;
          movedDist = 999;
        }
      }, { passive: false });

      canvas.addEventListener('touchmove', (e) => {
        if (!currentVrm) return;
        e.preventDefault();
        if (e.touches.length === 1 && activeMode === 'one') {
          const t = e.touches[0];
          const dx = t.clientX - lastX;
          const dy = t.clientY - lastY;
          movedDist += Math.hypot(dx, dy);
          lastX = t.clientX;
          lastY = t.clientY;

          // 1-finger drag rotates character horizontally & slides vertical framing smoothly
          touchCtrl.targetYaw += dx * 0.011;
          touchCtrl.targetPanY = THREE.MathUtils.clamp(touchCtrl.targetPanY - dy * 0.0018, -0.45, 0.45);
        } else if (e.touches.length >= 2) {
          activeMode = 'two';
          const t0 = e.touches[0];
          const t1 = e.touches[1];
          const dist = touchDist(t0, t1);
          const midX = (t0.clientX + t1.clientX) * 0.5;
          const midY = (t0.clientY + t1.clientY) * 0.5;

          if (prevPinchDist > 10) {
            const scale = dist / prevPinchDist;
            touchCtrl.targetZoom = THREE.MathUtils.clamp(touchCtrl.targetZoom * scale, 0.60, 1.85);
          }
          const mdx = midX - prevMidX;
          const mdy = midY - prevMidY;
          touchCtrl.targetPanX = THREE.MathUtils.clamp(touchCtrl.targetPanX + mdx * 0.0022, -0.45, 0.45);
          touchCtrl.targetPanY = THREE.MathUtils.clamp(touchCtrl.targetPanY - mdy * 0.0022, -0.45, 0.45);

          prevPinchDist = dist;
          prevMidX = midX;
          prevMidY = midY;
        }
      }, { passive: false });

      canvas.addEventListener('touchend', (e) => {
        if (!currentVrm) return;
        if (e.touches.length === 0 && activeMode === 'one') {
          const dt = performance.now() - startTime;
          if (movedDist < 16 && dt < 320) {
            const now = performance.now();
            if (now - lastTapTime < 280) {
              resetView();
              lastTapTime = 0;
            } else {
              lastTapTime = now;
              triggerTapReaction(lastY);
            }
          }
          activeMode = 'none';
        } else if (e.touches.length === 1) {
          activeMode = 'one';
          lastX = e.touches[0].clientX;
          lastY = e.touches[0].clientY;
        } else if (e.touches.length === 0) {
          activeMode = 'none';
        }
      }, { passive: false });

      canvas.addEventListener('touchcancel', () => {
        activeMode = 'none';
      });
    })();

    function safeSetExpr(name, value) {
      if (!currentVrm || !currentVrm.expressionManager) return;
      try {
        currentVrm.expressionManager.setValue(name, THREE.MathUtils.clamp(value, 0, 1));
      } catch (_) {}
    }

    function computeBoneWorldY(vrm, boneName, fallbackY) {
      try {
        const node = vrm.humanoid?.getNormalizedBoneNode(boneName) || vrm.humanoid?.getRawBoneNode(boneName);
        if (!node) return fallbackY;
        const v = new THREE.Vector3();
        node.getWorldPosition(v);
        if (!Number.isFinite(v.y)) return fallbackY;
        return v.y;
      } catch (_) {
        return fallbackY;
      }
    }

    function getWorldPos(node) {
      const v = new THREE.Vector3();
      node.getWorldPosition(v);
      return v;
    }

    function calibrateArmAxes(vrm) {
      const h = vrm.humanoid;
      const result = {
        lDownSign: -1,
        rDownSign: 1,
        lFwdSign: 1,
        rFwdSign: 1,
        lElbowSign: -1,
        rElbowSign: 1
      };
      if (!h) return result;

      const hips = h.getNormalizedBoneNode('hips');
      if (hips) {
        poseState.hipsBaseY = hips.position.y;
        poseState.hasHipsBaseY = Number.isFinite(hips.position.y);
      } else {
        poseState.hasHipsBaseY = false;
      }

      const sides = [
        { side: 'l', upper: h.getNormalizedBoneNode('leftUpperArm'), lower: h.getNormalizedBoneNode('leftLowerArm'), hand: h.getNormalizedBoneNode('leftHand') },
        { side: 'r', upper: h.getNormalizedBoneNode('rightUpperArm'), lower: h.getNormalizedBoneNode('rightLowerArm'), hand: h.getNormalizedBoneNode('rightHand') }
      ];

      for (const s of sides) {
        if (!s.upper) continue;
        const distNode = s.hand || s.lower;
        if (distNode) {
          // 1. Find Z rotation sign that drops arm lowest toward hips/floor
          s.upper.rotation.set(0, 0, 1.15);
          vrm.update(0);
          vrm.scene.updateMatrixWorld(true);
          const dyPos = getWorldPos(distNode).y - getWorldPos(s.upper).y;

          s.upper.rotation.set(0, 0, -1.15);
          vrm.update(0);
          vrm.scene.updateMatrixWorld(true);
          const dyNeg = getWorldPos(distNode).y - getWorldPos(s.upper).y;

          const downSign = dyPos < dyNeg ? 1 : -1;
          if (s.side === 'l') result.lDownSign = downSign;
          else result.rDownSign = downSign;

          // 2. With arm down, find X rotation sign that swings elbow/hand forward (+Z)
          if (s.lower) {
            s.upper.rotation.set(0.7, 0, downSign * 1.15);
            vrm.update(0);
            vrm.scene.updateMatrixWorld(true);
            const dzPos = getWorldPos(s.lower).z - getWorldPos(s.upper).z;

            s.upper.rotation.set(-0.7, 0, downSign * 1.15);
            vrm.update(0);
            vrm.scene.updateMatrixWorld(true);
            const dzNeg = getWorldPos(s.lower).z - getWorldPos(s.upper).z;

            const fwdSign = dzPos >= dzNeg ? 1 : -1;
            if (s.side === 'l') result.lFwdSign = fwdSign;
            else result.rFwdSign = fwdSign;
          }

          // 3. Find lowerArm Y rotation sign that bends elbow forward (+Z)
          if (s.lower && s.hand) {
            s.upper.rotation.set(0, 0, downSign * 1.18);
            s.lower.rotation.set(0, 0.85, 0);
            vrm.update(0);
            vrm.scene.updateMatrixWorld(true);
            const ezPos = getWorldPos(s.hand).z - getWorldPos(s.lower).z;

            s.lower.rotation.set(0, -0.85, 0);
            vrm.update(0);
            vrm.scene.updateMatrixWorld(true);
            const ezNeg = getWorldPos(s.hand).z - getWorldPos(s.lower).z;

            const elbowSign = ezPos >= ezNeg ? 1 : -1;
            if (s.side === 'l') result.lElbowSign = elbowSign;
            else result.rElbowSign = elbowSign;
            s.lower.rotation.set(0, 0, 0);
          }
        }
        // Apply immediate natural resting pose so bounding box framing is clean
        const dSign = s.side === 'l' ? result.lDownSign : result.rDownSign;
        const fSign = s.side === 'l' ? result.lFwdSign : result.rFwdSign;
        const eSign = s.side === 'l' ? result.lElbowSign : result.rElbowSign;
        s.upper.rotation.set(fSign * 0.06, 0, dSign * 1.24);
        if (s.lower) {
          s.lower.rotation.set(0, eSign * 0.22, 0);
        }
      }

      poseState.lUpperX = result.lFwdSign * 0.06;
      poseState.lUpperY = 0;
      poseState.lUpperZ = result.lDownSign * 1.24;
      poseState.rUpperX = result.rFwdSign * 0.06;
      poseState.rUpperY = 0;
      poseState.rUpperZ = result.rDownSign * 1.24;
      poseState.lLowerX = 0;
      poseState.lLowerY = result.lElbowSign * 0.22;
      poseState.lLowerZ = 0;
      poseState.rLowerX = 0;
      poseState.rLowerY = result.rElbowSign * 0.22;
      poseState.rLowerZ = 0;
      poseState.lHandX = 0; poseState.lHandY = 0; poseState.lHandZ = 0;
      poseState.rHandX = 0; poseState.rHandY = 0; poseState.rHandZ = 0;
      poseState.lShoulderZ = 0; poseState.rShoulderZ = 0;
      poseState.speakBlend = 0;
      poseState.listenBlend = 0;

      vrm.update(0);
      vrm.scene.updateMatrixWorld(true);
      return result;
    }

    function applyCameraFraming(framing, immediate = false) {
      currentFraming = framing || 'waist';
      if (!currentVrm) return;

      currentVrm.scene.updateMatrixWorld(true);
      const box = new THREE.Box3().setFromObject(currentVrm.scene);
      if (box.isEmpty()) {
        box.set(new THREE.Vector3(-0.4, 0, -0.3), new THREE.Vector3(0.4, 1.6, 0.3));
      }

      const centerX = Number.isFinite(box.min.x + box.max.x) ? (box.min.x + box.max.x) * 0.5 : 0;
      const centerZ = Number.isFinite(box.min.z + box.max.z) ? (box.min.z + box.max.z) * 0.5 : 0;
      const height = Math.max(box.max.y - box.min.y, 0.5);
      const headY = computeBoneWorldY(currentVrm, 'head', box.min.y + height * 0.88);
      const chestY = computeBoneWorldY(
        currentVrm,
        'upperChest',
        computeBoneWorldY(currentVrm, 'chest', box.min.y + height * 0.72)
      );
      const hipsY = computeBoneWorldY(currentVrm, 'hips', box.min.y + height * 0.52);

      const fovRad = THREE.MathUtils.degToRad(camera.fov);
      const w = safeWidth();
      const h = safeHeight();
      const aspect = Math.max(w / h, 0.5);
      const aspectAdjust = aspect < 0.85 ? (0.85 / aspect) * 0.15 + 1.0 : 1.0;

      if (currentFraming === 'bust') {
        const focusY = (headY * 0.65 + chestY * 0.35) + 0.02;
        const span = Math.max((headY - chestY) * 2.5, height * 0.28);
        const dist = (span / (2 * Math.tan(fovRad / 2))) * aspectAdjust;
        targetLookAt.set(centerX, focusY, centerZ);
        targetCameraPos.set(centerX, focusY + 0.03, centerZ + Math.max(dist, 0.75));
      } else if (currentFraming === 'full') {
        const centerY = (box.min.y + box.max.y) * 0.5 + 0.03;
        const dist = ((height * 1.18) / (2 * Math.tan(fovRad / 2))) * aspectAdjust;
        targetLookAt.set(centerX, centerY, centerZ);
        targetCameraPos.set(centerX, centerY + 0.04, centerZ + Math.max(dist, 2.2));
      } else {
        const focusY = (headY * 0.45 + hipsY * 0.55) + 0.10;
        const span = Math.max((headY - hipsY) * 1.55, height * 0.55);
        const dist = (span / (2 * Math.tan(fovRad / 2))) * aspectAdjust;
        targetLookAt.set(centerX, focusY, centerZ);
        targetCameraPos.set(centerX, focusY + 0.04, centerZ + Math.max(dist, 1.3));
      }

      if (immediate) {
        camera.position.copy(targetCameraPos);
        currentLookAt.copy(targetLookAt);
        camera.lookAt(currentLookAt);
      }
    }

    function disposeCurrentVrm() {
      if (!currentVrm) return;
      scene.remove(currentVrm.scene);
      try {
        VRMUtils.deepDispose(currentVrm.scene);
      } catch (_) {}
      currentVrm = null;
    }

    function handleResize() {
      const w = safeWidth();
      const h = safeHeight();
      camera.aspect = w / h;
      camera.updateProjectionMatrix();
      renderer.setSize(w, h, false);
      applyCameraFraming(currentFraming, false);
    }

    if (typeof ResizeObserver !== 'undefined') {
      const ro = new ResizeObserver(() => handleResize());
      ro.observe(document.body);
    }
    window.addEventListener('resize', handleResize);

    window.__realLoadVrmModel = function(url, framing) {
      currentFraming = framing || currentFraming;
      loader.load(
        url,
        (gltf) => {
          try {
            disposeCurrentVrm();
            const vrm = gltf.userData.vrm;
            if (!vrm) {
              throw new Error('Model VRM tidak memiliki metadata VRM.');
            }
            if (vrm.meta?.metaVersion === '0') {
              VRMUtils.rotateVRM0(vrm);
              baseSceneRotY = Math.PI;
            } else {
              baseSceneRotY = 0;
            }
            touchCtrl.targetYaw = 0;
            touchCtrl.currentYaw = 0;
            touchCtrl.targetPanX = 0;
            touchCtrl.currentPanX = 0;
            touchCtrl.targetPanY = 0;
            touchCtrl.currentPanY = 0;
            touchCtrl.targetZoom = 1.0;
            touchCtrl.currentZoom = 1.0;
            touchCtrl.reactionTimer = 0;

            vrm.scene.traverse((obj) => {
              obj.frustumCulled = false;
            });

            currentVrm = vrm;
            scene.add(vrm.scene);
            armCalib = calibrateArmAxes(vrm);
            handleResize();
            applyCameraFraming(currentFraming, true);

            if (window.ShiroVrmBridge) {
              window.ShiroVrmBridge.onVrmLoaded();
            }
          } catch (err) {
            if (window.ShiroVrmBridge) {
              window.ShiroVrmBridge.onVrmError(err?.message || 'Gagal memproses VRM.');
            }
          }
        },
        undefined,
        (err) => {
          if (window.ShiroVrmBridge) {
            window.ShiroVrmBridge.onVrmError(err?.message || 'Gagal membaca file VRM.');
          }
        }
      );
    };

    window.__realSetCameraFraming = function(framing) {
      touchCtrl.targetPanX = 0;
      touchCtrl.targetPanY = 0;
      touchCtrl.targetZoom = 1.0;
      touchCtrl.targetYaw = 0;
      applyCameraFraming(framing, false);
    };

    window.__realUpdateAvatarState = function(volume, isSpeaking, isListening, emotion, mood, isCallLive) {
      avatarState.volume = Number(volume) || 0;
      avatarState.isSpeaking = Boolean(isSpeaking);
      avatarState.isListening = Boolean(isListening);
      avatarState.emotion = String(emotion || 'neutral').toLowerCase();
      avatarState.mood = Number(mood) || 0;
      avatarState.isCallLive = Boolean(isCallLive);
    };

    if (window.__pendingAvatarState) {
      const s = window.__pendingAvatarState;
      window.__realUpdateAvatarState(s.volume, s.isSpeaking, s.isListening, s.emotion, s.mood, s.isCallLive);
    }
    if (window.__pendingVrmLoad) {
      window.__realLoadVrmModel(window.__pendingVrmLoad.url, window.__pendingVrmLoad.framing);
    }
    if (window.ShiroVrmBridge) {
      window.ShiroVrmBridge.onEngineReady();
    }

    function animate() {
      requestAnimationFrame(animate);
      const delta = Math.min(clock.getDelta(), 0.05);
      const t = clock.elapsedTime;

      const touchLerp = Math.min(1, delta * 10.0);
      touchCtrl.currentYaw = THREE.MathUtils.lerp(touchCtrl.currentYaw, touchCtrl.targetYaw, touchLerp);
      touchCtrl.currentPanX = THREE.MathUtils.lerp(touchCtrl.currentPanX, touchCtrl.targetPanX, touchLerp);
      touchCtrl.currentPanY = THREE.MathUtils.lerp(touchCtrl.currentPanY, touchCtrl.targetPanY, touchLerp);
      touchCtrl.currentZoom = THREE.MathUtils.lerp(touchCtrl.currentZoom, touchCtrl.targetZoom, touchLerp);

      let reactEnv = 0;
      let reactType = 'none';
      if (touchCtrl.reactionTimer > 0) {
        touchCtrl.reactionTimer = Math.max(0, touchCtrl.reactionTimer - delta);
        const progress = 1.0 - (touchCtrl.reactionTimer / Math.max(touchCtrl.reactionDuration, 0.1));
        reactEnv = Math.pow(Math.sin(THREE.MathUtils.clamp(progress, 0, 1) * Math.PI), 0.72);
        reactType = touchCtrl.reactionType;
      }

      const zoomOffsetZ = (targetCameraPos.z - targetLookAt.z) / Math.max(touchCtrl.currentZoom, 0.5);
      const desiredCam = new THREE.Vector3(
        targetCameraPos.x - touchCtrl.currentPanX,
        targetCameraPos.y - touchCtrl.currentPanY,
        targetLookAt.z + zoomOffsetZ
      );
      const desiredLook = new THREE.Vector3(
        targetLookAt.x - touchCtrl.currentPanX,
        targetLookAt.y - touchCtrl.currentPanY,
        targetLookAt.z
      );

      camera.position.lerp(desiredCam, Math.min(1, delta * 8.0));
      currentLookAt.lerp(desiredLook, Math.min(1, delta * 8.0));
      camera.lookAt(currentLookAt);

      if (currentVrm) {
        currentVrm.scene.rotation.y = baseSceneRotY + touchCtrl.currentYaw;
        const humanoid = currentVrm.humanoid;
        const moodNorm = THREE.MathUtils.clamp(avatarState.mood / 10.0, -1, 1);
        const emo = avatarState.emotion;

        // 1. Auto-blink
        if (t >= nextBlinkTime && blinkProgress < 0) {
          blinkProgress = 0;
        }
        let targetBlink = 0;
        if (blinkProgress >= 0) {
          blinkProgress += delta * 7.5;
          if (blinkProgress >= 1.0) {
            blinkProgress = -1;
            nextBlinkTime = t + 2.6 + Math.random() * 3.0;
          } else {
            targetBlink = Math.sin(blinkProgress * Math.PI);
          }
        }
        smoothExpr.blink = THREE.MathUtils.lerp(smoothExpr.blink, targetBlink, Math.min(1, delta * 24));
        safeSetExpr('blink', smoothExpr.blink);

        // 2. Lip sync driven by live audio volume (mouth closes cleanly when not speaking)
        const targetAa = avatarState.isSpeaking ? THREE.MathUtils.clamp(avatarState.volume * 1.15, 0.08, 0.92) : 0;
        const targetOh = avatarState.isSpeaking ? THREE.MathUtils.clamp(Math.sin(t * 14.0) * 0.16 * avatarState.volume, 0, 0.28) : 0;
        smoothExpr.aa = THREE.MathUtils.lerp(smoothExpr.aa, targetAa, Math.min(1, delta * 18));
        smoothExpr.oh = THREE.MathUtils.lerp(smoothExpr.oh, targetOh, Math.min(1, delta * 15));
        safeSetExpr('aa', smoothExpr.aa);
        safeSetExpr('oh', smoothExpr.oh);

        // 3. Emotion + Mood expression mapping
        let tgtHappy = Math.max(0, moodNorm * 0.22);
        let tgtRelaxed = Math.max(0, moodNorm * 0.15) + (avatarState.isCallLive ? 0.08 : 0.05);
        let tgtSad = moodNorm < -0.35 ? Math.abs(moodNorm) * 0.25 : 0;
        let tgtAngry = 0;
        let tgtSurprised = 0;

        if (emo === 'happy' || emo === 'encouraging') {
          tgtHappy = Math.max(tgtHappy, emo === 'happy' ? 0.55 : 0.42);
          tgtRelaxed = Math.max(tgtRelaxed, 0.25);
        } else if (emo === 'relaxed') {
          tgtRelaxed = Math.max(tgtRelaxed, 0.55);
          tgtHappy = Math.max(tgtHappy, 0.18);
        } else if (emo === 'surprised') {
          tgtSurprised = 0.6;
        } else if (emo === 'thinking') {
          tgtRelaxed = 0.1;
        } else if (emo === 'sad') {
          tgtSad = Math.max(tgtSad, 0.48);
        } else if (emo === 'angry') {
          tgtAngry = 0.42;
        }

        if (avatarState.isSpeaking && tgtHappy > 0.45) {
          tgtHappy = 0.45;
        }

        if (reactEnv > 0.01) {
          if (reactType === 'headpat') {
            tgtHappy = Math.max(tgtHappy, 0.85 * reactEnv);
            tgtRelaxed = Math.max(tgtRelaxed, 0.50 * reactEnv);
          } else if (reactType === 'wave') {
            tgtHappy = Math.max(tgtHappy, 0.75 * reactEnv);
          } else if (reactType === 'bow') {
            tgtSurprised = Math.max(tgtSurprised, 0.35 * reactEnv);
            tgtHappy = Math.max(tgtHappy, 0.55 * reactEnv);
          }
        }

        const exprSpeed = Math.min(1, delta * 6.0);
        smoothExpr.happy = THREE.MathUtils.lerp(smoothExpr.happy, tgtHappy, exprSpeed);
        smoothExpr.relaxed = THREE.MathUtils.lerp(smoothExpr.relaxed, tgtRelaxed, exprSpeed);
        smoothExpr.sad = THREE.MathUtils.lerp(smoothExpr.sad, tgtSad, exprSpeed);
        smoothExpr.angry = THREE.MathUtils.lerp(smoothExpr.angry, tgtAngry, exprSpeed);
        smoothExpr.surprised = THREE.MathUtils.lerp(smoothExpr.surprised, tgtSurprised, exprSpeed);

        safeSetExpr('happy', smoothExpr.happy);
        safeSetExpr('relaxed', smoothExpr.relaxed);
        safeSetExpr('sad', smoothExpr.sad);
        safeSetExpr('angry', smoothExpr.angry);
        safeSetExpr('surprised', smoothExpr.surprised);

        // 4. Expressive full upper-body, calibrated arms, hands, shoulders & head choreography
        const hips = humanoid?.getNormalizedBoneNode('hips');
        const spine = humanoid?.getNormalizedBoneNode('spine');
        const chest = humanoid?.getNormalizedBoneNode('chest');
        const upperChest = humanoid?.getNormalizedBoneNode('upperChest');
        const neck = humanoid?.getNormalizedBoneNode('neck');
        const head = humanoid?.getNormalizedBoneNode('head');
        const lShoulder = humanoid?.getNormalizedBoneNode('leftShoulder');
        const rShoulder = humanoid?.getNormalizedBoneNode('rightShoulder');
        const lUpper = humanoid?.getNormalizedBoneNode('leftUpperArm');
        const rUpper = humanoid?.getNormalizedBoneNode('rightUpperArm');
        const lLower = humanoid?.getNormalizedBoneNode('leftLowerArm');
        const rLower = humanoid?.getNormalizedBoneNode('rightLowerArm');
        const lHand = humanoid?.getNormalizedBoneNode('leftHand');
        const rHand = humanoid?.getNormalizedBoneNode('rightHand');

        poseState.speakBlend = THREE.MathUtils.lerp(
          poseState.speakBlend,
          avatarState.isSpeaking ? 1.0 : 0.0,
          Math.min(1, delta * 5.5)
        );
        poseState.listenBlend = THREE.MathUtils.lerp(
          poseState.listenBlend,
          (!avatarState.isSpeaking && avatarState.isListening) ? 1.0 : 0.0,
          Math.min(1, delta * 4.5)
        );

        const sb = poseState.speakBlend;
        const lb = poseState.listenBlend;
        const speakEnergy = THREE.MathUtils.clamp(0.35 + avatarState.volume * 0.95, 0.25, 1.15);
        const livelyMult = 1.0 + moodNorm * 0.25;

        const breath = Math.sin(t * 1.9);
        const slowSway = Math.sin(t * 0.9);
        const microSway = Math.sin(t * 1.45 + 1.1);

        // Hips & Torso subtle organic weight shift
        if (hips) {
          hips.rotation.z = THREE.MathUtils.lerp(hips.rotation.z, slowSway * 0.025, Math.min(1, delta * 5));
          hips.rotation.y = THREE.MathUtils.lerp(hips.rotation.y, Math.sin(t * 0.55) * 0.035, Math.min(1, delta * 4));
          if (poseState.hasHipsBaseY) {
            const bounce = sb * Math.abs(Math.sin(t * 4.2)) * 0.008 * speakEnergy + breath * 0.004;
            hips.position.y = THREE.MathUtils.lerp(hips.position.y, poseState.hipsBaseY + bounce, Math.min(1, delta * 6));
          }
        }

        let spinePitch = breath * 0.018 + lb * 0.045 - sb * 0.02;
        if (emo === 'sad') spinePitch += 0.05;
        if (emo === 'surprised') spinePitch -= 0.04;
        if (reactEnv > 0.01 && reactType === 'bow') {
          spinePitch += 0.16 * reactEnv;
        }

        if (spine) {
          spine.rotation.x = THREE.MathUtils.lerp(spine.rotation.x, spinePitch, Math.min(1, delta * 5.5));
          spine.rotation.z = THREE.MathUtils.lerp(spine.rotation.z, slowSway * 0.028 + sb * Math.sin(t * 2.2) * 0.022, Math.min(1, delta * 5));
          spine.rotation.y = THREE.MathUtils.lerp(spine.rotation.y, Math.sin(t * 0.7) * 0.03 + sb * Math.sin(t * 1.6) * 0.04 * speakEnergy, Math.min(1, delta * 5));
        }

        if (chest) {
          const chestPitch = breath * 0.022 + sb * Math.sin(t * 4.8) * 0.025 * speakEnergy;
          chest.rotation.x = THREE.MathUtils.lerp(chest.rotation.x, chestPitch, Math.min(1, delta * 6));
          chest.rotation.y = THREE.MathUtils.lerp(chest.rotation.y, microSway * 0.032 * livelyMult, Math.min(1, delta * 5));
        }
        if (upperChest) {
          upperChest.rotation.x = THREE.MathUtils.lerp(upperChest.rotation.x, breath * 0.016, Math.min(1, delta * 6));
        }

        // Head & Neck expressions
        let headPitch = Math.sin(t * 1.2) * 0.025 + breath * 0.012;
        let headYaw = Math.sin(t * 0.65) * 0.055;
        let headRoll = Math.sin(t * 0.85) * 0.035;

        if (emo === 'thinking') {
          headRoll += 0.11;
          headPitch -= 0.06;
          headYaw += 0.10;
        } else if (emo === 'happy' || emo === 'encouraging') {
          headRoll += Math.sin(t * 2.4) * 0.055;
          headPitch += Math.sin(t * 2.8) * 0.03;
        } else if (emo === 'surprised') {
          headPitch -= 0.09;
        } else if (emo === 'sad') {
          headPitch += 0.12;
          headRoll -= 0.04;
        }

        if (sb > 0.02) {
          headPitch += sb * Math.sin(t * 6.2) * 0.05 * speakEnergy;
          headYaw += sb * Math.sin(t * 2.4) * 0.055 * speakEnergy;
          headRoll += sb * Math.cos(t * 2.9) * 0.045 * speakEnergy;
        }
        if (lb > 0.02) {
          headPitch += lb * (0.04 + Math.max(0, Math.sin(t * 2.9)) * 0.055);
          headRoll += lb * 0.045;
        }
        if (reactEnv > 0.01) {
          if (reactType === 'headpat') {
            headRoll += 0.20 * reactEnv;
            headPitch -= 0.08 * reactEnv;
          } else if (reactType === 'wave') {
            headRoll -= 0.10 * reactEnv;
            headYaw += 0.08 * reactEnv;
          } else if (reactType === 'bow') {
            headPitch += 0.22 * reactEnv;
          }
        }

        if (neck) {
          neck.rotation.x = THREE.MathUtils.lerp(neck.rotation.x, headPitch * 0.4, Math.min(1, delta * 7));
          neck.rotation.y = THREE.MathUtils.lerp(neck.rotation.y, headYaw * 0.4, Math.min(1, delta * 7));
          neck.rotation.z = THREE.MathUtils.lerp(neck.rotation.z, headRoll * 0.35, Math.min(1, delta * 6));
        }
        if (head) {
          head.rotation.x = THREE.MathUtils.lerp(head.rotation.x, headPitch * 0.68, Math.min(1, delta * 9));
          head.rotation.y = THREE.MathUtils.lerp(head.rotation.y, headYaw * 0.68, Math.min(1, delta * 9));
          head.rotation.z = THREE.MathUtils.lerp(head.rotation.z, headRoll * 0.72, Math.min(1, delta * 7));
        }

        // Calibrated Arm, Shoulder, Forearm & Hand Gestures
        const armLerp = Math.min(1, delta * 7.0);
        const lDown = armCalib.lDownSign;
        const rDown = armCalib.rDownSign;
        const lFwd = armCalib.lFwdSign;
        const rFwd = armCalib.rFwdSign;
        const lElb = armCalib.lElbowSign;
        const rElb = armCalib.rElbowSign;

        // Resting arm posture: hanging naturally alongside torso with gentle elbow bend
        let tgtLUpperZ = lDown * (1.23 - breath * 0.025);
        let tgtRUpperZ = rDown * (1.23 - breath * 0.025);
        let tgtLUpperX = lFwd * (0.07 + slowSway * 0.03);
        let tgtRUpperX = rFwd * (0.07 - slowSway * 0.03);
        let tgtLUpperY = 0;
        let tgtRUpperY = 0;

        let tgtLLowerY = lElb * (0.24 + breath * 0.03);
        let tgtRLowerY = rElb * (0.24 + breath * 0.03);
        let tgtLLowerX = 0;
        let tgtRLowerX = 0;

        let tgtLHandZ = lDown * (-0.05 + Math.sin(t * 1.4) * 0.03);
        let tgtRHandZ = rDown * (-0.05 - Math.sin(t * 1.4) * 0.03);
        let tgtLHandX = 0;
        let tgtRHandX = 0;

        let tgtLShoulderZ = lDown * (-breath * 0.022);
        let tgtRShoulderZ = rDown * (-breath * 0.022);

        // Emotion modifiers
        if (emo === 'happy' || emo === 'encouraging') {
          tgtLUpperZ -= lDown * 0.09;
          tgtRUpperZ -= rDown * 0.09;
          tgtLLowerY = lElb * 0.45;
          tgtRLowerY = rElb * 0.45;
          tgtLShoulderZ -= lDown * 0.04;
          tgtRShoulderZ -= rDown * 0.04;
        } else if (emo === 'surprised') {
          tgtLUpperZ -= lDown * 0.16;
          tgtRUpperZ -= rDown * 0.16;
          tgtLUpperX += lFwd * 0.14;
          tgtRUpperX += rFwd * 0.14;
          tgtLLowerY = lElb * 0.65;
          tgtRLowerY = rElb * 0.65;
          tgtLShoulderZ -= lDown * 0.07;
          tgtRShoulderZ -= rDown * 0.07;
        } else if (emo === 'thinking') {
          // Right arm softly lifted toward chest/chin in thoughtful pose
          tgtRUpperZ -= rDown * 0.12;
          tgtRUpperX += rFwd * 0.36;
          tgtRLowerY = rElb * 1.15;
          tgtRHandX = 0.18;
        } else if (emo === 'sad') {
          tgtLUpperZ += lDown * 0.04;
          tgtRUpperZ += rDown * 0.04;
          tgtLShoulderZ += lDown * 0.04;
          tgtRShoulderZ += rDown * 0.04;
        }

        // Attentive listening pose (hands gently relaxed, subtle open stance)
        if (lb > 0.02) {
          tgtLLowerY += lb * lElb * 0.12;
          tgtRLowerY += lb * rElb * 0.12;
        }

        // Expressive speaking gestures: alternating natural hand & arm emphasis
        if (sb > 0.02) {
          const gWave1 = Math.sin(t * 3.1);
          const gWave2 = Math.sin(t * 2.1 + 1.4);
          const rEmphasis = THREE.MathUtils.clamp(0.55 + gWave1 * 0.45, 0.05, 1.0) * speakEnergy;
          const lEmphasis = THREE.MathUtils.clamp(0.55 - gWave1 * 0.45, 0.05, 1.0) * speakEnergy;

          // Bring upper arms softly forward & slightly open while gesturing
          tgtRUpperZ -= sb * rDown * (0.14 * rEmphasis + 0.06);
          tgtLUpperZ -= sb * lDown * (0.12 * lEmphasis + 0.05);
          tgtRUpperX += sb * rFwd * (0.28 * rEmphasis + 0.12);
          tgtLUpperX += sb * lFwd * (0.24 * lEmphasis + 0.10);
          tgtRUpperY += sb * gWave2 * 0.12 * speakEnergy;
          tgtLUpperY -= sb * gWave2 * 0.10 * speakEnergy;

          // Bend elbows & bounce forearms rhythmically with voice energy
          tgtRLowerY += sb * rElb * (0.62 + 0.38 * rEmphasis + Math.sin(t * 4.7) * 0.16 * speakEnergy);
          tgtLLowerY += sb * lElb * (0.52 + 0.34 * lEmphasis + Math.cos(t * 4.2) * 0.15 * speakEnergy);
          tgtRLowerX += sb * Math.sin(t * 3.6) * 0.12 * speakEnergy;
          tgtLLowerX -= sb * Math.sin(t * 3.2) * 0.10 * speakEnergy;

          // Expressive wrist/hand articulation
          tgtRHandZ += sb * rDown * Math.sin(t * 4.8) * 0.18 * speakEnergy;
          tgtLHandZ += sb * lDown * Math.cos(t * 4.4) * 0.16 * speakEnergy;
          tgtRHandX += sb * Math.sin(t * 3.9) * 0.14 * speakEnergy;
          tgtLHandX += sb * Math.cos(t * 3.5) * 0.12 * speakEnergy;

          // Subtle shoulder lift on stressed phrases
          tgtRShoulderZ -= sb * rDown * 0.045 * rEmphasis;
          tgtLShoulderZ -= sb * lDown * 0.035 * lEmphasis;
        }

        // Touch reaction limb choreography (headpat / friendly wave / bow)
        if (reactEnv > 0.01) {
          if (reactType === 'wave') {
            // Raise right arm into a lively wave gesture!
            tgtRUpperZ = THREE.MathUtils.lerp(tgtRUpperZ, rDown * 0.28, reactEnv);
            tgtRUpperX = THREE.MathUtils.lerp(tgtRUpperX, rFwd * 0.35, reactEnv);
            tgtRLowerY = THREE.MathUtils.lerp(tgtRLowerY, rElb * 1.15, reactEnv);
            tgtRHandZ += rDown * Math.sin(t * 11.5) * 0.36 * reactEnv;
            tgtRShoulderZ -= rDown * 0.08 * reactEnv;
          } else if (reactType === 'headpat') {
            // Happy lifted shoulders & soft open hands
            tgtRShoulderZ -= rDown * 0.07 * reactEnv;
            tgtLShoulderZ -= lDown * 0.07 * reactEnv;
            tgtRLowerY = THREE.MathUtils.lerp(tgtRLowerY, rElb * 0.65, reactEnv);
            tgtLLowerY = THREE.MathUtils.lerp(tgtLLowerY, lElb * 0.65, reactEnv);
          } else if (reactType === 'bow') {
            tgtRUpperX += rFwd * 0.14 * reactEnv;
            tgtLUpperX += lFwd * 0.14 * reactEnv;
            tgtRLowerY = THREE.MathUtils.lerp(tgtRLowerY, rElb * 0.50, reactEnv);
            tgtLLowerY = THREE.MathUtils.lerp(tgtLLowerY, lElb * 0.50, reactEnv);
          }
        }

        // Smoothly interpolate all upper-body limb targets
        poseState.lUpperX = THREE.MathUtils.lerp(poseState.lUpperX, tgtLUpperX, armLerp);
        poseState.lUpperY = THREE.MathUtils.lerp(poseState.lUpperY, tgtLUpperY, armLerp);
        poseState.lUpperZ = THREE.MathUtils.lerp(poseState.lUpperZ, tgtLUpperZ, armLerp);
        poseState.rUpperX = THREE.MathUtils.lerp(poseState.rUpperX, tgtRUpperX, armLerp);
        poseState.rUpperY = THREE.MathUtils.lerp(poseState.rUpperY, tgtRUpperY, armLerp);
        poseState.rUpperZ = THREE.MathUtils.lerp(poseState.rUpperZ, tgtRUpperZ, armLerp);

        poseState.lLowerX = THREE.MathUtils.lerp(poseState.lLowerX, tgtLLowerX, armLerp);
        poseState.lLowerY = THREE.MathUtils.lerp(poseState.lLowerY, tgtLLowerY, armLerp);
        poseState.rLowerX = THREE.MathUtils.lerp(poseState.rLowerX, tgtRLowerX, armLerp);
        poseState.rLowerY = THREE.MathUtils.lerp(poseState.rLowerY, tgtRLowerY, armLerp);

        poseState.lHandX = THREE.MathUtils.lerp(poseState.lHandX, tgtLHandX, armLerp);
        poseState.lHandZ = THREE.MathUtils.lerp(poseState.lHandZ, tgtLHandZ, armLerp);
        poseState.rHandX = THREE.MathUtils.lerp(poseState.rHandX, tgtRHandX, armLerp);
        poseState.rHandZ = THREE.MathUtils.lerp(poseState.rHandZ, tgtRHandZ, armLerp);

        poseState.lShoulderZ = THREE.MathUtils.lerp(poseState.lShoulderZ, tgtLShoulderZ, armLerp);
        poseState.rShoulderZ = THREE.MathUtils.lerp(poseState.rShoulderZ, tgtRShoulderZ, armLerp);

        if (lShoulder) lShoulder.rotation.z = poseState.lShoulderZ;
        if (rShoulder) rShoulder.rotation.z = poseState.rShoulderZ;
        if (lUpper) lUpper.rotation.set(poseState.lUpperX, poseState.lUpperY, poseState.lUpperZ);
        if (rUpper) rUpper.rotation.set(poseState.rUpperX, poseState.rUpperY, poseState.rUpperZ);
        if (lLower) lLower.rotation.set(poseState.lLowerX, poseState.lLowerY, 0);
        if (rLower) rLower.rotation.set(poseState.rLowerX, poseState.rLowerY, 0);
        if (lHand) lHand.rotation.set(poseState.lHandX, 0, poseState.lHandZ);
        if (rHand) rHand.rotation.set(poseState.rHandX, 0, poseState.rHandZ);

        currentVrm.update(delta);
      }

      renderer.render(scene, camera);
    }

    animate();
  </script>
</body>
</html>
""".trimIndent()
