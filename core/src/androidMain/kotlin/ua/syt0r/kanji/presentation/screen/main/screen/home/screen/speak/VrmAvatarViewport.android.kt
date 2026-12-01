package ua.syt0r.kanji.presentation.screen.main.screen.home.screen.speak

import android.annotation.SuppressLint
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import ua.syt0r.kanji.core.speak.SpeakCameraFraming
import ua.syt0r.kanji.core.speak.SpeakCharacter
import java.io.File
import java.io.FileInputStream
import java.util.Locale

private class VrmWebViewStateHolder {
    var webView: WebView? = null
    var isPageLoaded: Boolean = false
    var loadedModelKey: String? = null
    var latestModelPath: String = ""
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
    var pageReady by remember { mutableStateOf(false) }

    holder.latestModelPath = modelFilePath

    val modelUrl = remember(character.id, modelFilePath) {
        val fileStamp = runCatching { File(modelFilePath).lastModified() }.getOrDefault(0L)
        "https://local.vrm.shiro/models/${character.id}.vrm?t=$fileStamp"
    }

    val bridge = remember {
        object {
            @JavascriptInterface
            fun onVrmLoaded() {
                mainHandler.post { currentOnLoaded() }
            }

            @JavascriptInterface
            fun onVrmError(message: String?) {
                mainHandler.post {
                    currentOnError(message?.takeIf { it.isNotBlank() } ?: "Gagal memuat model VRM.")
                }
            }
        }
    }

    val webView = remember {
        WebView(context).apply {
            setBackgroundColor(Color.TRANSPARENT)
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                allowFileAccess = false
                allowContentAccess = false
                cacheMode = WebSettings.LOAD_DEFAULT
                mediaPlaybackRequiresUserGesture = false
            }
            addJavascriptInterface(bridge, "ShiroVrmBridge")
            webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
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
                                        "Cache-Control" to "no-store"
                                    ),
                                    FileInputStream(file)
                                )
                            }.getOrNull()
                        }
                    }
                    return super.shouldInterceptRequest(view, request)
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    holder.isPageLoaded = true
                    pageReady = true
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

    LaunchedEffect(pageReady, modelUrl) {
        if (pageReady && modelFilePath.isNotBlank() && holder.loadedModelKey != modelUrl) {
            holder.loadedModelKey = modelUrl
            val js = "window.loadVrmModel && window.loadVrmModel(${jsQuote(modelUrl)}, ${jsQuote(framing.jsValue)});"
            webView.evaluateJavascript(js, null)
        }
    }

    LaunchedEffect(pageReady, framing) {
        if (pageReady) {
            webView.evaluateJavascript("window.setCameraFraming && window.setCameraFraming(${jsQuote(framing.jsValue)});", null)
        }
    }

    LaunchedEffect(pageReady, audioVolume, isSpeaking, isListening, emotion, mood, isCallLive) {
        if (pageReady) {
            val volStr = String.format(Locale.US, "%.4f", audioVolume.coerceIn(0f, 1f))
            val js = "window.updateAvatarState && window.updateAvatarState($volStr, $isSpeaking, $isListening, ${jsQuote(emotion)}, $mood, $isCallLive);"
            webView.evaluateJavascript(js, null)
        }
    }

    AndroidView(
        factory = { webView },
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

    const renderer = new THREE.WebGLRenderer({ alpha: true, antialias: true, powerPreference: 'high-performance' });
    renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));
    renderer.setSize(window.innerWidth, window.innerHeight);
    renderer.outputColorSpace = THREE.SRGBColorSpace;
    document.body.appendChild(renderer.domElement);

    const scene = new THREE.Scene();
    const camera = new THREE.PerspectiveCamera(28, window.innerWidth / window.innerHeight, 0.1, 30.0);
    camera.position.set(0, 1.35, 1.5);

    const hemiLight = new THREE.HemisphereLight(0xfff8f2, 0xbec7d6, 1.35);
    scene.add(hemiLight);

    const dirLight = new THREE.DirectionalLight(0xffffff, 1.55);
    dirLight.position.set(0.8, 1.8, 1.6);
    scene.add(dirLight);

    const rimLight = new THREE.DirectionalLight(0xdce8ff, 0.55);
    rimLight.position.set(-1.2, 1.2, -1.2);
    scene.add(rimLight);

    const loader = new GLTFLoader();
    loader.register((parser) => new VRMLoaderPlugin(parser));

    let currentVrm = null;
    let currentFraming = 'waist';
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
      const node = vrm.humanoid?.getNormalizedBoneNode(boneName);
      if (!node) return fallbackY;
      const v = new THREE.Vector3();
      node.getWorldPosition(v);
      return v.y;
    }

    function applyCameraFraming(framing, immediate = false) {
      currentFraming = framing || 'waist';
      if (!currentVrm) return;

      currentVrm.scene.updateMatrixWorld(true);
      const box = new THREE.Box3().setFromObject(currentVrm.scene);
      const height = Math.max(box.max.y - box.min.y, 1.0);
      const headY = computeBoneWorldY(currentVrm, 'head', box.min.y + height * 0.88);
      const chestY = computeBoneWorldY(currentVrm, 'upperChest', computeBoneWorldY(currentVrm, 'chest', box.min.y + height * 0.72));
      const hipsY = computeBoneWorldY(currentVrm, 'hips', box.min.y + height * 0.52);

      const fovRad = THREE.MathUtils.degToRad(camera.fov);
      const aspect = Math.max(window.innerWidth / Math.max(window.innerHeight, 1), 0.5);
      const aspectAdjust = aspect < 0.85 ? (0.85 / aspect) * 0.15 + 1.0 : 1.0;

      if (currentFraming === 'bust') {
        const focusY = (headY * 0.65 + chestY * 0.35) + 0.02;
        const span = Math.max((headY - chestY) * 2.5, 0.44);
        const dist = (span / (2 * Math.tan(fovRad / 2))) * aspectAdjust;
        targetLookAt.set(0, focusY, 0);
        targetCameraPos.set(0, focusY + 0.03, Math.max(dist, 0.85));
      } else if (currentFraming === 'full') {
        const centerY = (box.min.y + box.max.y) * 0.5 + 0.03;
        const dist = ((height * 1.16) / (2 * Math.tan(fovRad / 2))) * aspectAdjust;
        targetLookAt.set(0, centerY, 0);
        targetCameraPos.set(0, centerY + 0.05, Math.max(dist, 2.5));
      } else {
        // waist ("Pundak-Perut" / waist-up)
        const focusY = (headY * 0.45 + hipsY * 0.55) + 0.10;
        const span = Math.max((headY - hipsY) * 1.55, 0.85);
        const dist = (span / (2 * Math.tan(fovRad / 2))) * aspectAdjust;
        targetLookAt.set(0, focusY, 0);
        targetCameraPos.set(0, focusY + 0.04, Math.max(dist, 1.45));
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
      VRMUtils.deepDispose(currentVrm.scene);
      currentVrm = null;
    }

    window.loadVrmModel = function(url, framing) {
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
            VRMUtils.removeUnnecessaryVertices(gltf.scene);
            VRMUtils.removeUnnecessaryJoints(gltf.scene);

            vrm.scene.traverse((obj) => {
              obj.frustumCulled = false;
            });

            currentVrm = vrm;
            scene.add(vrm.scene);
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

    window.setCameraFraming = function(framing) {
      applyCameraFraming(framing, false);
    };

    window.updateAvatarState = function(volume, isSpeaking, isListening, emotion, mood, isCallLive) {
      avatarState.volume = Number(volume) || 0;
      avatarState.isSpeaking = Boolean(isSpeaking);
      avatarState.isListening = Boolean(isListening);
      avatarState.emotion = String(emotion || 'neutral').toLowerCase();
      avatarState.mood = Number(mood) || 0;
      avatarState.isCallLive = Boolean(isCallLive);
    };

    window.addEventListener('resize', () => {
      const w = Math.max(window.innerWidth, 1);
      const h = Math.max(window.innerHeight, 1);
      camera.aspect = w / h;
      camera.updateProjectionMatrix();
      renderer.setSize(w, h);
      applyCameraFraming(currentFraming, false);
    });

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

        // 3. Emotion + Mood expression mapping (never breaks blink or lip sync)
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
          tgtHappy = 0.45; // keep mouth clear for aa lip sync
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

        // Head motion by emotion / speaking / listening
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
          // Attentive slight lean and occasional nod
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

        // Relaxed arms with subtle gesture when speaking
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
