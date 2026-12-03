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
    modifier: Modifier
) {
    val context = LocalContext.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val currentOnLoaded by rememberUpdatedState(onModelLoaded)
    val currentOnError by rememberUpdatedState(onModelError)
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

    let nextBlinkTime = 2.0;
    let blinkProgress = -1;
    const clock = new THREE.Clock();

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
            }

            vrm.scene.traverse((obj) => {
              obj.frustumCulled = false;
            });

            currentVrm = vrm;
            scene.add(vrm.scene);
            vrm.update(0);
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

      camera.position.lerp(targetCameraPos, Math.min(1, delta * 6.5));
      currentLookAt.lerp(targetLookAt, Math.min(1, delta * 6.5));
      camera.lookAt(currentLookAt);

      if (currentVrm) {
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
        const targetAa = avatarState.isSpeaking ? THREE.MathUtils.clamp(avatarState.volume * 1.15, 0.05, 0.92) : 0;
        const targetOh = avatarState.isSpeaking ? THREE.MathUtils.clamp(Math.sin(t * 14.0) * 0.14 * avatarState.volume, 0, 0.25) : 0;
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

        // 4. Realistic posture, relaxed arms & emotion-aware head/body motion
        const chest = humanoid?.getNormalizedBoneNode('chest');
        const spine = humanoid?.getNormalizedBoneNode('spine');
        const neck = humanoid?.getNormalizedBoneNode('neck');
        const head = humanoid?.getNormalizedBoneNode('head');
        const lUpper = humanoid?.getNormalizedBoneNode('leftUpperArm');
        const rUpper = humanoid?.getNormalizedBoneNode('rightUpperArm');
        const lLower = humanoid?.getNormalizedBoneNode('leftLowerArm');
        const rLower = humanoid?.getNormalizedBoneNode('rightLowerArm');

        const breath = Math.sin(t * 1.8) * 0.014;
        const sway = Math.sin(t * 0.85) * 0.022;
        const livelyMult = 1.0 + moodNorm * 0.25;

        if (spine) {
          spine.rotation.x = breath * 0.6 + (avatarState.isListening ? 0.035 : 0);
          spine.rotation.z = sway * 0.5;
        }
        if (chest) {
          chest.rotation.x = breath + (avatarState.isSpeaking ? Math.sin(t * 3.8) * 0.018 * avatarState.volume : 0);
          chest.rotation.y = Math.sin(t * 0.6) * 0.025 * livelyMult;
        }

        let headPitch = Math.sin(t * 1.1) * 0.015;
        let headYaw = Math.sin(t * 0.55) * 0.035;
        let headRoll = Math.sin(t * 0.7) * 0.025;

        if (emo === 'thinking') {
          headRoll += 0.09;
          headPitch -= 0.05;
          headYaw += 0.08;
        } else if (emo === 'happy' || emo === 'encouraging') {
          headRoll += Math.sin(t * 2.1) * 0.04;
          headPitch += Math.sin(t * 2.4) * 0.02;
        } else if (emo === 'surprised') {
          headPitch -= 0.06;
        } else if (emo === 'sad') {
          headPitch += 0.09;
        }

        if (avatarState.isSpeaking) {
          const speakEnergy = THREE.MathUtils.clamp(0.25 + avatarState.volume * 0.9, 0.2, 1.0);
          headPitch += Math.sin(t * 6.5) * 0.035 * speakEnergy;
          headYaw += Math.sin(t * 2.8) * 0.03 * speakEnergy;
        } else if (avatarState.isListening) {
          headPitch += 0.04 + Math.max(0, Math.sin(t * 2.6)) * 0.035;
          headRoll += 0.03;
        }

        if (neck) {
          neck.rotation.x = THREE.MathUtils.lerp(neck.rotation.x, headPitch * 0.4, Math.min(1, delta * 6));
          neck.rotation.y = THREE.MathUtils.lerp(neck.rotation.y, headYaw * 0.4, Math.min(1, delta * 6));
        }
        if (head) {
          head.rotation.x = THREE.MathUtils.lerp(head.rotation.x, headPitch * 0.65, Math.min(1, delta * 8));
          head.rotation.y = THREE.MathUtils.lerp(head.rotation.y, headYaw * 0.65, Math.min(1, delta * 8));
          head.rotation.z = THREE.MathUtils.lerp(head.rotation.z, headRoll, Math.min(1, delta * 6));
        }

        const gesture = avatarState.isSpeaking ? Math.sin(t * 3.2) * 0.045 * (0.3 + avatarState.volume) : 0;
        if (lUpper) {
          lUpper.rotation.z = -1.18 + breath * 0.4 + gesture;
          lUpper.rotation.x = 0.06 + (avatarState.isSpeaking ? 0.05 * avatarState.volume : 0);
        }
        if (rUpper) {
          rUpper.rotation.z = 1.18 - breath * 0.4 - gesture;
          rUpper.rotation.x = 0.06 + (avatarState.isSpeaking ? 0.05 * avatarState.volume : 0);
        }
        if (lLower) {
          lLower.rotation.z = -0.10;
          lLower.rotation.y = 0.08;
        }
        if (rLower) {
          rLower.rotation.z = 0.10;
          rLower.rotation.y = -0.08;
        }

        currentVrm.update(delta);
      }

      renderer.render(scene, camera);
    }

    animate();
  </script>
</body>
</html>
""".trimIndent()
