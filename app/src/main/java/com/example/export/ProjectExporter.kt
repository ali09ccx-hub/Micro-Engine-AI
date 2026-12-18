package com.example.export

import android.content.Context
import android.util.Base64
import com.example.model.HorrorProject
import org.json.JSONObject
import java.io.File
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object ProjectExporter {

    private val MODULAR_RUNTIME_ASSETS = listOf(
        "runtime/performance.js",
        "runtime/graphics.js",
        "runtime/audio.js",
        "runtime/engine-runtime.js",
        "vendor/three.min.js",
        "vendor/OrbitControls.js",
        "vendor/TransformControls.js",
        "vendor/GLTFExporter.js",
        "vendor/GLTFLoader.js"
    )

    private fun readAssetBytes(context: Context?, assetRelativePath: String): ByteArray? {
        if (context != null) {
            runCatching {
                context.assets.open(assetRelativePath).use { return it.readBytes() }
            }
        }
        // Fallback for JVM / Robolectric unit tests when assets directory is read from workspace
        val candidates = listOf(
            File("src/main/assets/$assetRelativePath"),
            File("app/src/main/assets/$assetRelativePath")
        )
        for (f in candidates) {
            if (f.exists() && f.isFile) {
                return f.readBytes()
            }
        }
        return null
    }

    /**
     * Generates a structured, offline-capable multi-file web/game package:
     * - index.html (modular entry)
     * - runtime/ (engine-runtime.js, performance.js, graphics.js, audio.js)
     * - vendor/ (offline Three.js r128 suite)
     * - config/ (game-config.json, orientation.txt)
     * - assets/ (extracted GLB binary assets + manifest README)
     */
    fun buildModularWebFiles(project: HorrorProject, context: Context? = null): Map<String, ByteArray> {
        val files = linkedMapOf<String, ByteArray>()
        val projectJsonStr = project.toJson().toString(2)
        val safeEmbeddedJson = project.toJson().toString().replace("</script>", "<\\/script>")

        files["index.html"] = buildModularIndexHtml(project, safeEmbeddedJson).toByteArray(Charsets.UTF_8)
        files["config/game-config.json"] = projectJsonStr.toByteArray(Charsets.UTF_8)
        files["config/orientation.txt"] = project.exportOrientation.wireName.toByteArray(Charsets.UTF_8)

        for (rel in MODULAR_RUNTIME_ASSETS) {
            val bytes = readAssetBytes(context, rel)
            if (bytes != null) {
                files[rel] = bytes
            }
        }

        val assetInventory = StringBuilder()
        assetInventory.appendLine("# أصول المشروع (${project.projectName})")
        project.objects.forEach { obj ->
            if (obj.glbDataBase64.isNotBlank()) {
                runCatching {
                    val glbBytes = Base64.decode(obj.glbDataBase64, Base64.DEFAULT)
                    if (glbBytes.isNotEmpty()) {
                        files["assets/${obj.id}.glb"] = glbBytes
                        assetInventory.appendLine("- assets/${obj.id}.glb (${obj.name})")
                    }
                }
            }
            if (obj.audioUrl.isNotBlank()) {
                assetInventory.appendLine("- audio: ${obj.audioUrl} (${obj.name})")
            }
        }
        files["assets/README.txt"] = assetInventory.toString().toByteArray(Charsets.UTF_8)

        return files
    }

    private fun buildModularIndexHtml(project: HorrorProject, embeddedJson: String): String {
        val safeTitle = escapeHtml(project.projectName)
        val orientationHint = project.exportOrientation.wireName
        return """<!DOCTYPE html>
<html lang="ar" dir="rtl" data-orientation="$orientationHint">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no, viewport-fit=cover" />
  <title>$safeTitle</title>
  <style>
    * { box-sizing: border-box; user-select: none; -webkit-user-select: none; }
    html, body {
      margin: 0; padding: 0; width: 100%; height: 100%;
      overflow: hidden; background: #0c1220; color: #f3efea;
      font-family: system-ui, -apple-system, sans-serif;
    }
    #viewport-wrap { position: relative; width: 100%; height: 100%; overflow: hidden; background: #0c1220; }
    canvas { display: block; width: 100% !important; height: 100% !important; touch-action: none; }
    canvas.ps1-pixelated { image-rendering: pixelated; image-rendering: crisp-edges; }
    #crt-scanlines {
      position: absolute; inset: 0; pointer-events: none; z-index: 6;
      background:
        repeating-linear-gradient(0deg, rgba(0,0,0,0.16) 0px, rgba(0,0,0,0.16) 1px, transparent 1px, transparent 3px),
        radial-gradient(circle at center, transparent 52%, rgba(0,0,0,0.68) 100%);
      display: none;
    }
    #jumpscare-flash { position: absolute; inset: 0; pointer-events: none; z-index: 25; background: rgba(210,18,28,0.55); opacity: 0; transition: opacity 0.12s ease-out; }
    #hud-status { position: absolute; top: 10px; right: 10px; z-index: 12; background: rgba(12,14,20,0.82); border: 1px solid rgba(255,255,255,0.16); border-radius: 8px; padding: 5px 10px; font-size: 11px; color: #d5dbe8; pointer-events: none; }
    #quest-hud { position: absolute; top: 44px; right: 10px; z-index: 12; background: rgba(10,14,22,0.84); border: 1px solid rgba(0,230,118,0.35); border-radius: 10px; padding: 8px 12px; font-size: 11px; color: #f3efea; pointer-events: none; display: none; max-width: 240px; line-height: 1.45; }
    #subtitle-box { position: absolute; bottom: 88px; left: 50%; transform: translateX(-50%); z-index: 18; max-width: 86%; padding: 8px 16px; border-radius: 8px; background: rgba(8,10,14,0.88); border: 1px solid #00E676; color: #f3efea; font-size: 14px; font-weight: 700; text-align: center; display: none; pointer-events: none; }
    #play-controls { position: absolute; inset: 0; z-index: 14; pointer-events: none; display: none; }
    #look-zone { position: absolute; inset: 0; z-index: 1; pointer-events: auto; touch-action: none; }
    #joystick-zone { position: absolute; bottom: 18px; left: 18px; width: 112px; height: 112px; z-index: 3; border-radius: 50%; border: 2px solid rgba(243,239,234,0.34); background: rgba(15,18,26,0.48); pointer-events: auto; touch-action: none; }
    #joystick-knob { position: absolute; left: 50%; top: 50%; width: 42px; height: 42px; margin-left: -21px; margin-top: -21px; border-radius: 50%; background: rgba(0,230,118,0.88); border: 2px solid #fff; pointer-events: none; }
    #play-actions { position: absolute; bottom: 20px; right: 16px; display: flex; gap: 8px; z-index: 3; pointer-events: auto; flex-wrap: wrap; justify-content: flex-end; }
    .hud-btn { min-width: 48px; min-height: 48px; padding: 0 12px; border-radius: 12px; border: 1px solid rgba(255,255,255,0.22); background: rgba(14,16,24,0.86); color: #f3efea; font-size: 12px; font-weight: 700; cursor: pointer; display: inline-flex; align-items: center; justify-content: center; }
    .hud-btn.active { border-color: #ffb300; color: #ffb300; }
    #crosshair { position: absolute; left: 50%; top: 50%; width: 8px; height: 8px; margin-left: -4px; margin-top: -4px; border-radius: 50%; background: rgba(255,255,255,0.75); pointer-events: none; z-index: 11; display: none; }
    #menu-overlay { position: absolute; inset: 0; z-index: 30; display: flex; align-items: center; justify-content: center; padding: 20px; backdrop-filter: blur(5px); }
    .menu-card { width: min(360px, 92%); border-radius: 14px; padding: 20px; border: 2px solid #00E676; text-align: center; box-shadow: 0 20px 50px rgba(0,0,0,0.75); }
    .menu-title { font-size: 24px; font-weight: 800; margin: 0 0 6px; }
    .menu-sub { font-size: 13px; opacity: 0.82; margin: 0 0 18px; }
    .menu-btns { display: flex; flex-direction: column; gap: 10px; }
    .menu-btn { min-height: 48px; border: none; border-radius: 10px; padding: 10px 16px; font-size: 14px; font-weight: 700; cursor: pointer; }
    #custom-html-slot { position: absolute; inset: 0; pointer-events: none; z-index: 16; }
  </style>
</head>
<body>
<div id="viewport-wrap">
  <div id="crt-scanlines"></div>
  <div id="jumpscare-flash"></div>
  <div id="hud-status">$safeTitle</div>
  <div id="quest-hud"></div>
  <div id="crosshair"></div>
  <div id="subtitle-box"></div>
  <div id="custom-html-slot">${project.customHtmlSnippet}</div>

  <div id="play-controls">
    <div id="look-zone"></div>
    <div id="joystick-zone"><div id="joystick-knob"></div></div>
    <div id="play-actions">
      <button id="btn-jump" class="hud-btn" type="button">قفز</button>
      <button id="btn-flashlight" class="hud-btn active" type="button">كشاف</button>
      <button id="btn-interact" class="hud-btn" type="button">${escapeHtml(project.playerControls.actionButtonLabel)}</button>
      <button id="btn-pause" class="hud-btn" type="button">إيقاف</button>
    </div>
  </div>

  <div id="menu-overlay">
    <div class="menu-card" id="menu-card">
      <h2 class="menu-title" id="menu-title"></h2>
      <p class="menu-sub" id="menu-sub"></p>
      <div class="menu-btns" id="menu-btns"></div>
    </div>
  </div>
</div>

<script id="micro-engine-config" type="application/json">$embeddedJson</script>
<script src="./vendor/three.min.js"></script>
<script src="./vendor/OrbitControls.js"></script>
<script src="./vendor/TransformControls.js"></script>
<script src="./vendor/GLTFExporter.js"></script>
<script src="./vendor/GLTFLoader.js"></script>
<script src="./runtime/performance.js"></script>
<script src="./runtime/graphics.js"></script>
<script src="./runtime/audio.js"></script>
<script src="./runtime/engine-runtime.js"></script>
<script>
(function() {
  var cfg = {};
  try {
    cfg = JSON.parse(document.getElementById('micro-engine-config').textContent);
  } catch (e) {}
  if (window.MicroEngineRuntime) {
    window.MicroEngineRuntime.boot({ standalone: true, initialProject: cfg });
  }
})();
</script>
</body>
</html>"""
    }

    fun buildStandaloneHtml(project: HorrorProject): String {
        val projectJson = project.toJson().toString()
            .replace("</script>", "<\\/script>")
        return """<!DOCTYPE html>
<html lang="ar" dir="rtl">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
  <title>${escapeHtml(project.projectName)}</title>
  <style>
    * { box-sizing: border-box; user-select: none; -webkit-user-select: none; }
    html, body { margin: 0; padding: 0; width: 100%; height: 100%; overflow: hidden; background: #0c1220; color: #f3efea; font-family: system-ui, sans-serif; }
    canvas { display: block; width: 100% !important; height: 100% !important; touch-action: none; }
    #menu-overlay { position: fixed; inset: 0; display: flex; align-items: center; justify-content: center; z-index: 30; backdrop-filter: blur(5px); padding: 18px; }
    .card { width: min(360px, 92%); padding: 22px; border-radius: 14px; border: 2px solid #00E676; text-align: center; box-shadow: 0 20px 50px rgba(0,0,0,0.75); }
    .btn { width: 100%; min-height: 48px; margin-top: 10px; border: none; border-radius: 10px; font-weight: 700; font-size: 15px; cursor: pointer; }
    #subtitle { position: fixed; bottom: 92px; left: 50%; transform: translateX(-50%); background: rgba(0,0,0,0.88); border: 1px solid #00E676; padding: 8px 16px; border-radius: 8px; display: none; z-index: 25; font-weight: 700; text-align: center; max-width: 86%; }
    #hud { position: fixed; top: 10px; right: 10px; background: rgba(10,12,16,0.76); padding: 6px 12px; border-radius: 8px; font-size: 11px; z-index: 12; pointer-events: none; }
    #play-controls { position: fixed; inset: 0; z-index: 14; pointer-events: none; display: none; }
    #look-zone { position: absolute; inset: 0; z-index: 1; pointer-events: auto; touch-action: none; }
    #joystick-zone { position: absolute; bottom: 18px; left: 18px; width: 112px; height: 112px; z-index: 3; border-radius: 50%; border: 2px solid rgba(243,239,234,0.32); background: rgba(15,18,26,0.48); pointer-events: auto; touch-action: none; }
    #joystick-knob { position: absolute; left: 50%; top: 50%; width: 42px; height: 42px; margin-left: -21px; margin-top: -21px; border-radius: 50%; background: rgba(0,230,118,0.88); border: 2px solid #fff; pointer-events: none; }
    #play-actions { position: absolute; bottom: 20px; right: 16px; display: flex; gap: 8px; z-index: 3; pointer-events: auto; }
    .hud-btn { min-width: 48px; min-height: 48px; padding: 0 12px; border-radius: 12px; border: 1px solid rgba(255,255,255,0.22); background: rgba(14,16,24,0.86); color: #f3efea; font-size: 12px; font-weight: 700; cursor: pointer; }
    .hud-btn.active { border-color: #ffb300; color: #ffb300; }
    #jumpscare-flash { position: fixed; inset: 0; pointer-events: none; z-index: 24; background: rgba(210,18,28,0.55); opacity: 0; transition: opacity 0.12s ease-out; }
    #custom-slot { position: fixed; inset: 0; pointer-events: none; z-index: 16; }
  </style>
</head>
<body>
  <div id="hud">${escapeHtml(project.projectName)}</div>
  <div id="jumpscare-flash"></div>
  <div id="subtitle"></div>
  <div id="custom-slot">${project.customHtmlSnippet}</div>
  <div id="play-controls">
    <div id="look-zone"></div>
    <div id="joystick-zone"><div id="joystick-knob"></div></div>
    <div id="play-actions">
      <button id="btn-jump" class="hud-btn" type="button">قفز</button>
      <button id="btn-flash" class="hud-btn active" type="button">كشاف</button>
      <button id="btn-act" class="hud-btn" type="button">${escapeHtml(project.playerControls.actionButtonLabel)}</button>
      <button id="btn-pause" class="hud-btn" type="button">إيقاف</button>
    </div>
  </div>
  <div id="menu-overlay"><div class="card" id="menu-card"></div></div>
  <script id="micro-engine-data" type="application/json">$projectJson</script>
  <script>
    const PROJECT = JSON.parse(document.getElementById('micro-engine-data').textContent);
    const overlay = document.getElementById('menu-overlay'), card = document.getElementById('menu-card');
    const playControls = document.getElementById('play-controls'), subtitleEl = document.getElementById('subtitle');
    const flashEl = document.getElementById('jumpscare-flash');
    let playing = false, activeMenu = 'mainMenu', flashlightOn = !!(PROJECT.playerControls && PROJECT.playerControls.enableFlashlight), subTimer = null;

    function loadScript(src, ms) {
      return new Promise((res, rej) => {
        const s = document.createElement('script'); let done = false;
        const t = setTimeout(() => { if (!done) { done = true; rej(); } }, ms);
        s.src = src; s.onload = () => { if (!done) { done = true; clearTimeout(t); res(); } };
        s.onerror = () => { if (!done) { done = true; clearTimeout(t); rej(); } };
        document.head.appendChild(s);
      });
    }
    function showSub(txt) {
      if (!txt) return;
      subtitleEl.textContent = txt; subtitleEl.style.display = 'block';
      clearTimeout(subTimer); subTimer = setTimeout(() => { subtitleEl.style.display = 'none'; }, 3200);
    }
    Promise.resolve()
      .then(() => loadScript('./vendor/three.min.js', 2000).catch(() => loadScript('https://cdn.jsdelivr.net/npm/three@0.128.0/build/three.min.js', 3500)))
      .then(() => { if (window.THREE) runThree(); else runOfflineCanvas(); })
      .catch(() => runOfflineCanvas());

    function bindTouchAndKeys(onFlash, onJump, onAct, onPause, onMove, onLook, onTap) {
      const keys = new Set();
      window.addEventListener('keydown', e => {
        keys.add(e.code);
        if (e.code === 'KeyF') onFlash();
        if (e.code === 'Space') onJump();
        if (e.code === 'KeyE') onAct();
        if (e.code === 'Escape') onPause();
      });
      window.addEventListener('keyup', e => keys.delete(e.code));

      const jz = document.getElementById('joystick-zone'), jk = document.getElementById('joystick-knob');
      let jid = null;
      function updJ(cx, cy) {
        const r = jz.getBoundingClientRect(), maxR = r.width / 2 - 18;
        let dx = cx - (r.left + r.width / 2), dy = cy - (r.top + r.height / 2);
        const d = Math.hypot(dx, dy); if (d > maxR) { dx = (dx / d) * maxR; dy = (dy / d) * maxR; }
        jk.style.transform = 'translate(' + dx + 'px,' + dy + 'px)';
        onMove(dx / maxR, dy / maxR);
      }
      jz.addEventListener('pointerdown', e => { jid = e.pointerId; jz.setPointerCapture(e.pointerId); updJ(e.clientX, e.clientY); });
      jz.addEventListener('pointermove', e => { if (e.pointerId === jid) updJ(e.clientX, e.clientY); });
      jz.addEventListener('pointerup', e => { if (e.pointerId === jid) { jid = null; onMove(0, 0); jk.style.transform = 'translate(0,0)'; } });

      const lz = document.getElementById('look-zone');
      let lid = null, st = null, lst = null;
      lz.addEventListener('pointerdown', e => { lid = e.pointerId; lz.setPointerCapture(e.pointerId); st = { x: e.clientX, y: e.clientY }; lst = { x: e.clientX, y: e.clientY }; });
      lz.addEventListener('pointermove', e => { if (e.pointerId === lid && lst) { onLook((e.clientX - lst.x) * 0.0055, (e.clientY - lst.y) * 0.0055); lst = { x: e.clientX, y: e.clientY }; } });
      lz.addEventListener('pointerup', e => {
        if (e.pointerId === lid) {
          if (st && Math.hypot(e.clientX - st.x, e.clientY - st.y) <= 14 && onTap) onTap(e.clientX, e.clientY);
          lid = null; st = null; lst = null;
        }
      });

      document.getElementById('btn-jump').onclick = onJump;
      document.getElementById('btn-flash').onclick = () => { const on = onFlash(); document.getElementById('btn-flash').classList.toggle('active', on); };
      document.getElementById('btn-act').onclick = onAct;
      document.getElementById('btn-pause').onclick = onPause;
      return keys;
    }

    function runThree() {
      const renderer = new THREE.WebGLRenderer({ antialias: true });
      renderer.shadowMap.enabled = true;
      const scale = PROJECT.ps1Settings.enabled ? Math.max(0.28, PROJECT.ps1Settings.pixelScale || 0.55) : 1;
      renderer.setPixelRatio((window.devicePixelRatio || 1) * scale);
      renderer.setSize(window.innerWidth, window.innerHeight, false);
      document.body.insertBefore(renderer.domElement, document.body.firstChild);

      const scene = new THREE.Scene();
      const env = PROJECT.environment || {};
      scene.background = new THREE.Color(env.skyColor || PROJECT.ps1Settings.fogColor || '#74B9FF');
      if (env.fogEnabled || (PROJECT.ps1Settings.enabled && PROJECT.ps1Settings.fogDensity > 0.03)) {
        scene.fog = new THREE.FogExp2(PROJECT.ps1Settings.fogColor || '#07090E', PROJECT.ps1Settings.fogDensity || 0.04);
      }
      scene.add(new THREE.HemisphereLight(env.skyColor || '#DFF0FF', '#3B4D36', 0.65));
      const sun = new THREE.DirectionalLight(env.sunColor || '#FFF8E7', env.sunIntensity || 1.45);
      sun.position.set(10, 18, 12); sun.castShadow = true;
      scene.add(sun);

      const camera = new THREE.PerspectiveCamera(70, window.innerWidth / window.innerHeight, 0.1, 180);
      camera.position.set(0, 1.65, 4);
      const flash = new THREE.SpotLight(PROJECT.ps1Settings.flashlightColor || '#FFF2D6', PROJECT.ps1Settings.flashlightIntensity || 3.2, 28, Math.PI / 5, 0.42);
      flash.visible = flashlightOn;
      const target = new THREE.Object3D(); target.position.set(0, 0, -5);
      camera.add(flash); camera.add(target); flash.target = target;
      scene.add(camera);

      const map = new Map(), texLoader = new THREE.TextureLoader(), texCache = new Map();
      function getTex(u) {
        if (!u) return null; if (texCache.has(u)) return texCache.get(u);
        const t = texLoader.load(u); texCache.set(u, t); return t;
      }
      function geo(t) {
        if (t === 'cylinder') return new THREE.CylinderGeometry(0.5, 0.5, 1, 14);
        if (t === 'sphere') return new THREE.SphereGeometry(0.5, 14, 12);
        if (t === 'cone') return new THREE.ConeGeometry(0.5, 1, 12);
        if (t === 'plane') return new THREE.PlaneGeometry(1, 1);
        if (t === 'torus') return new THREE.TorusGeometry(0.45, 0.16, 8, 16);
        return new THREE.BoxGeometry(1, 1, 1);
      }
      PROJECT.objects.forEach((o) => {
        let node;
        if (o.type === 'point_light' || o.type === 'spot_light') {
          node = new THREE.Group();
          const l = new THREE.PointLight(o.color || '#FF2A2A', o.lightIntensity || 2.5, o.lightDistance || 14);
          node.add(l); node.userData.lightRef = l;
        } else if (o.type === 'custom_group' && o.parts) {
          node = new THREE.Group();
          o.parts.forEach(p => {
            const pt = getTex(p.textureDataUrl || o.textureDataUrl);
            const m = new THREE.Mesh(geo(p.primitive), new THREE.MeshStandardMaterial({ color: pt ? '#FFFFFF' : p.color, map: pt, emissive: p.emissive || '#000', emissiveIntensity: p.emissiveIntensity || 0, roughness: p.roughness ?? 0.6, metalness: p.metalness ?? 0.1 }));
            m.position.set(p.position.x, p.position.y, p.position.z); m.rotation.set(p.rotation.x, p.rotation.y, p.rotation.z); m.scale.set(p.scale.x, p.scale.y, p.scale.z);
            m.castShadow = true; m.receiveShadow = true; node.add(m);
          });
        } else {
          const tx = getTex(o.textureDataUrl);
          const mat = new THREE.MeshStandardMaterial({ color: tx ? '#FFFFFF' : (o.color || '#5C6470'), map: tx, emissive: o.emissive || '#000', emissiveIntensity: o.emissiveIntensity || 0, roughness: o.roughness ?? 0.62, metalness: o.metalness ?? 0.12, side: o.type === 'plane' ? THREE.DoubleSide : THREE.FrontSide });
          node = new THREE.Mesh(geo(o.type), mat);
          node.castShadow = o.castShadow !== false; node.receiveShadow = o.receiveShadow !== false;
        }
        node.position.set(o.position.x, o.position.y, o.position.z);
        node.rotation.set(o.rotation.x, o.rotation.y, o.rotation.z);
        node.scale.set(o.scale.x, o.scale.y, o.scale.z);
        node.userData.objectId = o.id; node.userData.objectName = o.name || o.id;
        scene.add(node); map.set(o.id, node);
      });

      let yaw = 0, pitch = 0, move = { x: 0, y: 0 }, shake = 0, velY = 0, posY = 0;
      const fired = new Set(), ray = new THREE.Raycaster(), ptr = new THREE.Vector2();

      function showMenu(k) {
        activeMenu = k; playing = !k;
        overlay.style.display = k ? 'flex' : 'none';
        playControls.style.display = playing ? 'block' : 'none';
        if (!k) return;
        const m = PROJECT.menus[k];
        card.style.background = m.bgColor; card.style.borderColor = m.accentColor; card.style.color = m.textColor;
        card.innerHTML = '<h2>' + m.title + '</h2><p>' + m.subtitle + '</p>';
        m.buttons.forEach(b => {
          const btn = document.createElement('button'); btn.className = 'btn'; btn.textContent = b.label;
          btn.style.background = b.bgColor; btn.style.color = b.textColor;
          btn.onclick = () => {
            if (b.action === 'START_GAME' || b.action === 'RESUME_GAME') showMenu(null);
            else if (b.action === 'OPEN_SETTINGS') showMenu('settingsMenu');
            else if (b.action === 'BACK_MAIN') showMenu('mainMenu');
            else if (b.action === 'TOGGLE_FLASHLIGHT') { flashlightOn = !flashlightOn; flash.visible = flashlightOn; }
          };
          card.appendChild(btn);
        });
      }
      showMenu('mainMenu');

      const keys = bindTouchAndKeys(
        () => { flashlightOn = !flashlightOn; flash.visible = flashlightOn; return flashlightOn; },
        () => { if (posY <= 0.01) velY = (PROJECT.playerControls && PROJECT.playerControls.jumpForce) || 6.5; },
        () => showSub('تفاعل!'),
        () => { showMenu(playing ? 'pauseMenu' : null); },
        (dx, dy) => { move.x = dx; move.y = dy; },
        (dyaw, dpitch) => { yaw -= dyaw; pitch = Math.max(-1.2, Math.min(1.2, pitch - dpitch)); },
        null
      );

      let last = performance.now();
      function loop() {
        requestAnimationFrame(loop);
        const now = performance.now(), dt = Math.min(0.05, (now - last) / 1000); last = now;
        if (playing) {
          let kx = 0, ky = 0;
          if (keys.has('KeyW') || keys.has('ArrowUp')) ky -= 1;
          if (keys.has('KeyS') || keys.has('ArrowDown')) ky += 1;
          if (keys.has('KeyA') || keys.has('ArrowLeft')) kx -= 1;
          if (keys.has('KeyD') || keys.has('ArrowRight')) kx += 1;
          const spd = (PROJECT.playerControls && PROJECT.playerControls.moveSpeed) || 5.2;
          camera.rotation.order = 'YXZ'; camera.rotation.y = yaw; camera.rotation.x = pitch;
          const f = new THREE.Vector3(-Math.sin(yaw), 0, -Math.cos(yaw)), r = new THREE.Vector3(Math.cos(yaw), 0, -Math.sin(yaw));
          camera.position.addScaledVector(f, -(move.y + ky) * spd * dt);
          camera.position.addScaledVector(r, (move.x + kx) * spd * dt);
          if (posY > 0 || velY > 0) {
            velY -= 16 * dt; posY += velY * dt;
            if (posY <= 0) { posY = 0; velY = 0; }
          }
          camera.position.y = posY + 1.65;
        }
        renderer.render(scene, camera);
      }
      loop();
    }

    function runOfflineCanvas() {
      const c = document.createElement('canvas'); document.body.insertBefore(c, document.body.firstChild);
      const ctx = c.getContext('2d'); let yaw = 0, pitch = 0, pos = { x: 0, y: 1.65, z: 4 }, move = { x: 0, y: 0 };
      const imgs = new Map();
      function resize() { c.width = Math.max(120, Math.floor(window.innerWidth * 0.65)); c.height = Math.max(120, Math.floor(window.innerHeight * 0.65)); }
      window.addEventListener('resize', resize); resize();
      function showMenu(k) {
        activeMenu = k; playing = !k; overlay.style.display = k ? 'flex' : 'none'; playControls.style.display = playing ? 'block' : 'none';
        if (!k) return; const m = PROJECT.menus[k];
        card.style.background = m.bgColor; card.style.borderColor = m.accentColor; card.style.color = m.textColor;
        card.innerHTML = '<h2>' + m.title + '</h2><p>' + m.subtitle + '</p>';
        m.buttons.forEach(b => {
          const btn = document.createElement('button'); btn.className = 'btn'; btn.textContent = b.label; btn.style.background = b.bgColor; btn.style.color = b.textColor;
          btn.onclick = () => { if (b.action === 'START_GAME' || b.action === 'RESUME_GAME') showMenu(null); else if (b.action === 'OPEN_SETTINGS') showMenu('settingsMenu'); else if (b.action === 'BACK_MAIN') showMenu('mainMenu'); };
          card.appendChild(btn);
        });
      }
      showMenu('mainMenu');
      bindTouchAndKeys(() => { flashlightOn = !flashlightOn; return flashlightOn; }, () => {}, () => showSub('تفاعل!'), () => showMenu(playing ? 'pauseMenu' : null), (dx, dy) => { move.x = dx; move.y = dy; }, (dy, dp) => { yaw -= dy; pitch = Math.max(-0.8, Math.min(0.8, pitch - dp)); }, null);
      function proj(px, py, pz) {
        const dx = px - pos.x, dy = py - pos.y, dz = pz - pos.z;
        const rx = dx * Math.cos(-yaw) - dz * Math.sin(-yaw), rz = dx * Math.sin(-yaw) + dz * Math.cos(-yaw);
        const ry = dy * Math.cos(-pitch) - rz * Math.sin(-pitch), fz = dy * Math.sin(-pitch) + rz * Math.cos(-pitch);
        if (fz >= -0.2) return null; const fov = Math.min(c.width, c.height) * 0.9;
        return { x: c.width / 2 + (rx / -fz) * fov, y: c.height / 2 - (ry / -fz) * fov, d: -fz, s: fov / -fz };
      }
      function tick() {
        requestAnimationFrame(tick);
        ctx.fillStyle = (PROJECT.environment && PROJECT.environment.skyColor) || PROJECT.ps1Settings.fogColor || '#74B9FF';
        ctx.fillRect(0, 0, c.width, c.height);
        if (playing) {
          pos.x += (-Math.sin(yaw) * -move.y + Math.cos(yaw) * move.x) * 0.08;
          pos.z += (-Math.cos(yaw) * -move.y - Math.sin(yaw) * move.x) * 0.08;
        }
        PROJECT.objects.map(o => ({ o, p: proj(o.position.x, o.position.y, o.position.z) })).filter(x => x.p).sort((a, b) => b.p.d - a.p.d).forEach(({ o, p }) => {
          const rw = Math.max(10, o.scale.x * p.s * 0.78), rh = Math.max(10, o.scale.y * p.s * 0.78);
          if (o.textureDataUrl) {
            if (!imgs.has(o.textureDataUrl)) { const im = new Image(); im.src = o.textureDataUrl; imgs.set(o.textureDataUrl, im); }
            const im = imgs.get(o.textureDataUrl); if (im.complete && im.naturalWidth > 0) { ctx.drawImage(im, p.x - rw / 2, p.y - rh / 2, rw, rh); return; }
          }
          ctx.fillStyle = o.color || '#5C6470'; ctx.fillRect(p.x - rw / 2, p.y - rh / 2, rw, rh);
        });
      }
      tick();
    }
  </script>
</body>
</html>"""
    }

    fun writeFivePlatformZip(
        project: HorrorProject,
        outputStream: OutputStream,
        context: Context? = null
    ) {
        val safeSlug = project.projectName
            .lowercase()
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .ifBlank { "micro-engine-game" }
        val appId = "com.microengine.${safeSlug.replace("-", "")}"

        ZipOutputStream(outputStream).use { zip ->
            fun addBytes(path: String, bytes: ByteArray) {
                zip.putNextEntry(ZipEntry(path))
                zip.write(bytes)
                zip.closeEntry()
            }

            fun addTextFile(path: String, content: String) {
                addBytes(path, content.toByteArray(Charsets.UTF_8))
            }

            // 1. Modular Offline Game Project under www/
            val modularFiles = buildModularWebFiles(project, context)
            modularFiles.forEach { (relPath, bytes) ->
                addBytes("www/$relPath", bytes)
            }
            addTextFile("www/api/project.json", project.toJson().toString(2))

            // 2. package.json
            addTextFile(
                "package.json",
                JSONObject().apply {
                    put("name", safeSlug)
                    put("version", "2.0.0")
                    put("private", true)
                    put("scripts", JSONObject().apply {
                        put("cap:sync", "npx cap sync")
                        put("tauri:build", "npx tauri build")
                    })
                    put("dependencies", JSONObject().apply {
                        put("@capacitor/core", "^6.1.0")
                        put("@capacitor/android", "^6.1.0")
                        put("@capacitor/ios", "^6.1.0")
                    })
                    put("devDependencies", JSONObject().apply {
                        put("@capacitor/cli", "^6.1.0")
                        put("@tauri-apps/cli", "^2.0.0")
                    })
                }.toString(2)
            )

            // 3. Capacitor Config (Android APK + iOS IPA)
            addTextFile(
                "capacitor.config.json",
                JSONObject().apply {
                    put("appId", appId)
                    put("appName", project.projectName)
                    put("webDir", "www")
                    put("bundledWebRuntime", false)
                    put("orientation", project.exportOrientation.wireName)
                    put("android", JSONObject().apply {
                        put("backgroundColor", "#0C1220")
                    })
                    put("ios", JSONObject().apply {
                        put("contentInset", "always")
                    })
                }.toString(2)
            )

            // 4. Tauri Config (Windows EXE + Linux AppImage + macOS DMG)
            addTextFile(
                "src-tauri/tauri.conf.json",
                """{
  "productName": "${escapeHtml(project.projectName)}",
  "version": "2.0.0",
  "identifier": "$appId",
  "build": {
    "frontendDist": "../www"
  },
  "app": {
    "windows": [
      {
        "title": "${escapeHtml(project.projectName)}",
        "width": 1280,
        "height": 720,
        "fullscreen": false
      }
    ]
  },
  "bundle": {
    "active": true,
    "targets": ["msi", "nsis", "appimage", "dmg"]
  }
}"""
            )

            addTextFile(
                "src-tauri/Cargo.toml",
                """[package]
name = "$safeSlug"
version = "2.0.0"
edition = "2021"

[build-dependencies]
tauri-build = { version = "2", features = [] }

[dependencies]
tauri = { version = "2", features = [] }
"""
            )

            addTextFile(
                "src-tauri/src/main.rs",
                """#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]
fn main() {
    tauri::Builder::default()
        .run(tauri::generate_context!())
        .expect("error while running tauri application");
}
"""
            )

            // 5. GitHub Actions 5-Platform Cloud Build Workflow
            addTextFile(
                ".github/workflows/build.yml",
                """name: Micro Engine 5-Platform Build

on:
  push:
    branches: [ main ]
  workflow_dispatch:

jobs:
  build-desktop-tauri:
    strategy:
      fail-fast: false
      matrix:
        include:
          - platform: ubuntu-latest
            target: appimage
          - platform: windows-latest
            target: nsis
          - platform: macos-latest
            target: dmg
    runs-on: ${'$'}{{ matrix.platform }}
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-node@v4
        with:
          node-version: 20
      - uses: dtolnay/rust-toolchain@stable
      - name: Install Linux deps
        if: matrix.platform == 'ubuntu-latest'
        run: sudo apt-get update && sudo apt-get install -y libwebkit2gtk-4.1-dev librsvg2-dev patchelf
      - run: npm install
      - uses: tauri-apps/tauri-action@v0
        env:
          GITHUB_TOKEN: ${'$'}{{ secrets.GITHUB_TOKEN }}
        with:
          args: --bundles ${'$'}{{ matrix.target }}

  build-android-apk:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-node@v4
        with:
          node-version: 20
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: 17
      - run: npm install && npx cap add android && npx cap sync android
      - run: cd android && ./gradlew assembleDebug
      - uses: actions/upload-artifact@v4
        with:
          name: android-apk
          path: android/app/build/outputs/apk/debug/*.apk

  build-ios-ipa:
    runs-on: macos-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-node@v4
        with:
          node-version: 20
      - run: npm install && npx cap add ios && npx cap sync ios
      - run: xcodebuild -workspace ios/App/App.xcworkspace -scheme App -configuration Release -archivePath build/App.xcarchive archive CODE_SIGN_ALLOWED=NO
      - uses: actions/upload-artifact@v4
        with:
          name: ios-xcarchive
          path: build/App.xcarchive
"""
            )

            addTextFile(
                "README.md",
                """# ${project.projectName} (micro engine Structured Export)

تم تصدير مشروع متكامل ومنظم ويعمل دون إنترنت عبر **micro engine**:
- `www/index.html` — ملف التشغيل الرئيسي للعبة
- `www/runtime/engine-runtime.js` — نواة المحرك والحركة والفيزياء والمنطق
- `www/runtime/performance.js` — نظام تحسين الأداء الموحد والتشخيص
- `www/runtime/graphics.js` — نظام الرسومات والخامات PBR ومستويات LOD
- `www/runtime/audio.js` — نظام الصوتيات المكاني
- `www/vendor/` — مكتبات Three.js مدمجة للعمل دون إنترنت
- `www/config/game-config.json` & `www/config/orientation.txt` — الإعدادات واتجاه الشاشة (${project.exportOrientation.labelAr})
- `www/assets/` — ملفات الأصول والمجسمات المستخرجة
- `capacitor.config.json` & `src-tauri/` & `.github/workflows/build.yml` — التصدير السحابي للأنظمة الخمسة
"""
            )
        }
    }

    private fun escapeHtml(input: String): String =
        input.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
}
