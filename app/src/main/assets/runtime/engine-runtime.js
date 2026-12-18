/**
 * micro engine - Core Modular Game Runtime (Three.js + Offline Fallback)
 * Shared by in-app studio viewport AND standalone HTML5 / APK exports.
 */
(function(global) {
  'use strict';

  function callAndroid(method) {
    try {
      if (global.AndroidBridge && typeof global.AndroidBridge[method] === 'function') {
        var args = Array.prototype.slice.call(arguments, 1);
        global.AndroidBridge[method].apply(global.AndroidBridge, args);
      }
    } catch (e) {}
  }

  function createEngineRuntime(options) {
    options = options || {};
    var isStandalone = !!options.standalone;
    var wrap = document.getElementById('viewport-wrap') || document.body;
    var scanlines = document.getElementById('crt-scanlines');
    var hudStatus = document.getElementById('hud-status') || document.getElementById('hud');
    var crosshair = document.getElementById('crosshair');
    var playControls = document.getElementById('play-controls');
    var editNavPad = document.getElementById('edit-nav-pad');
    var menuOverlay = document.getElementById('menu-overlay');
    var subtitleBox = document.getElementById('subtitle-box') || document.getElementById('subtitle');
    var jumpscareFlash = document.getElementById('jumpscare-flash');
    var customHtmlSlot = document.getElementById('custom-html-slot') || document.getElementById('custom-slot');
    var questHud = document.getElementById('quest-hud');

    var perfOpt = global.MicroPerfOptimizer ? global.MicroPerfOptimizer.create() : null;
    var audioMgr = global.MicroAudio ? global.MicroAudio.create() : null;

    var projectState = options.initialProject || null;
    var viewportMode = isStandalone ? 'play' : 'edit';
    var activeMenuPreview = isStandalone ? 'mainMenu' : null;
    var isGamePaused = false;
    var flashlightOn = false;
    var subtitleTimer = null;
    var scoreCount = 0;

    function showSubtitle(text) {
      if (!text || !subtitleBox) return;
      subtitleBox.textContent = text;
      subtitleBox.style.display = 'block';
      clearTimeout(subtitleTimer);
      subtitleTimer = setTimeout(function() { subtitleBox.style.display = 'none'; }, 3400);
    }

    function updateQuestHud() {
      if (!questHud) return;
      var quests = (projectState && projectState.quests) || [];
      if (viewportMode !== 'play' || quests.length === 0) {
        questHud.style.display = 'none';
        return;
      }
      questHud.style.display = 'block';
      var html = '<div style="font-weight:700;color:#00E676;margin-bottom:3px">المهام (' + scoreCount + ' نقاط)</div>';
      quests.slice(0, 4).forEach(function(q) {
        html += '<div style="opacity:' + (q.completed ? '0.6' : '1') + '">' +
          (q.completed ? '✔ ' : '○ ') + q.title + '</div>';
      });
      questHud.innerHTML = html;
    }

    function setupPlayInputs(onFlash, onJump, onSprintToggle, onAct, onPause, onMove, onLook, onTap, keys) {
      window.addEventListener('keydown', function(e) {
        keys.add(e.code);
        if (e.code === 'KeyF') onFlash();
        if (e.code === 'Space') onJump();
        if (e.code === 'ShiftLeft' || e.code === 'ShiftRight') onSprintToggle(true);
        if (e.code === 'KeyE') onAct();
        if (e.code === 'Escape') onPause();
      });
      window.addEventListener('keyup', function(e) {
        keys.delete(e.code);
        if (e.code === 'ShiftLeft' || e.code === 'ShiftRight') onSprintToggle(false);
      });

      var jz = document.getElementById('joystick-zone'), jk = document.getElementById('joystick-knob');
      var jid = null;
      function updateJoy(cx, cy) {
        if (!jz || !jk) return;
        var rect = jz.getBoundingClientRect();
        var maxR = rect.width / 2 - 18;
        var dx = cx - (rect.left + rect.width / 2), dy = cy - (rect.top + rect.height / 2);
        var dist = Math.hypot(dx, dy);
        if (dist > maxR) { dx = (dx / dist) * maxR; dy = (dy / dist) * maxR; }
        jk.style.transform = 'translate(' + dx + 'px, ' + dy + 'px)';
        onMove(dx / maxR, dy / maxR);
      }
      if (jz) {
        jz.addEventListener('pointerdown', function(e) {
          jid = e.pointerId; jz.setPointerCapture(e.pointerId);
          updateJoy(e.clientX, e.clientY);
        });
        jz.addEventListener('pointermove', function(e) { if (e.pointerId === jid) updateJoy(e.clientX, e.clientY); });
        jz.addEventListener('pointerup', function(e) {
          if (e.pointerId === jid) { jid = null; onMove(0, 0); if (jk) jk.style.transform = 'translate(0,0)'; }
        });
      }

      var lz = document.getElementById('look-zone');
      var lid = null, lookStart = null, lookLast = null;
      if (lz) {
        lz.addEventListener('pointerdown', function(e) {
          lid = e.pointerId; lz.setPointerCapture(e.pointerId);
          lookStart = { x: e.clientX, y: e.clientY }; lookLast = { x: e.clientX, y: e.clientY };
        });
        lz.addEventListener('pointermove', function(e) {
          if (e.pointerId === lid && lookLast) {
            var sens = (projectState && projectState.playerControls && projectState.playerControls.lookSensitivity) || 1.0;
            onLook((e.clientX - lookLast.x) * 0.0055 * sens, (e.clientY - lookLast.y) * 0.0055 * sens);
            lookLast = { x: e.clientX, y: e.clientY };
          }
        });
        lz.addEventListener('pointerup', function(e) {
          if (e.pointerId === lid) {
            if (lookStart && Math.hypot(e.clientX - lookStart.x, e.clientY - lookStart.y) <= 16 && onTap) {
              onTap(e.clientX, e.clientY);
            }
            lid = null; lookStart = null; lookLast = null;
          }
        });
      }

      var btnFlash = document.getElementById('btn-flashlight') || document.getElementById('btn-flash');
      var btnJump = document.getElementById('btn-jump');
      var btnAct = document.getElementById('btn-interact') || document.getElementById('btn-act');
      var btnPause = document.getElementById('btn-pause');

      if (btnFlash) btnFlash.onclick = function() {
        var on = onFlash();
        btnFlash.classList.toggle('active', on);
      };
      if (btnJump) btnJump.onclick = onJump;
      if (btnAct) btnAct.onclick = onAct;
      if (btnPause) btnPause.onclick = onPause;
    }

    function syncControlButtonsVisibility() {
      var ctrl = (projectState && projectState.playerControls) || {};
      var btnFlash = document.getElementById('btn-flashlight') || document.getElementById('btn-flash');
      var btnJump = document.getElementById('btn-jump');
      var btnAct = document.getElementById('btn-interact') || document.getElementById('btn-act');
      if (btnFlash) {
        btnFlash.style.display = ctrl.enableFlashlight ? 'inline-flex' : 'none';
        btnFlash.classList.toggle('active', flashlightOn);
      }
      if (btnJump) {
        btnJump.style.display = ctrl.enableJump !== false ? 'inline-flex' : 'none';
      }
      if (btnAct) {
        btnAct.style.display = ctrl.enableActionButton !== false ? 'inline-flex' : 'none';
        btnAct.textContent = ctrl.actionButtonLabel || 'تفاعل';
      }
    }

    function bootThree() {
      var renderer = new THREE.WebGLRenderer({ antialias: true, preserveDrawingBuffer: true, powerPreference: 'high-performance' });
      renderer.shadowMap.enabled = true;
      renderer.shadowMap.type = THREE.PCFSoftShadowMap;
      renderer.outputEncoding = THREE.sRGBEncoding;
      wrap.insertBefore(renderer.domElement, wrap.firstChild);

      var scene = new THREE.Scene();
      scene.background = new THREE.Color('#74B9FF');

      var editorCamera = new THREE.PerspectiveCamera(60, 1, 0.1, 240);
      editorCamera.position.set(6.5, 5.2, 8.5);
      var playCamera = new THREE.PerspectiveCamera(70, 1, 0.1, 180);
      playCamera.position.set(0, 1.65, 4.0);
      var activeCamera = isStandalone ? playCamera : editorCamera;

      var orbit = (!isStandalone && THREE.OrbitControls) ? new THREE.OrbitControls(editorCamera, renderer.domElement) : null;
      if (orbit) { orbit.enableDamping = true; orbit.dampingFactor = 0.08; orbit.target.set(0, 0.8, 0); }

      var transform = (!isStandalone && THREE.TransformControls) ? new THREE.TransformControls(editorCamera, renderer.domElement) : null;
      if (transform) { transform.setSize(1.2); scene.add(transform); }

      var gridHelper = new THREE.GridHelper(40, 40, 0x526585, 0x263147);
      scene.add(gridHelper);

      var hemiLight = new THREE.HemisphereLight(0xdff0ff, 0x3b4d36, 0.72);
      scene.add(hemiLight);

      var ambientLight = new THREE.AmbientLight(0xcfe4f7, 0.45);
      scene.add(ambientLight);

      var sunLight = new THREE.DirectionalLight(0xfff8e7, 1.45);
      sunLight.position.set(10, 18, 12);
      sunLight.castShadow = true;
      sunLight.shadow.mapSize.set(1024, 1024);
      sunLight.shadow.camera.near = 1;
      sunLight.shadow.camera.far = 65;
      sunLight.shadow.camera.left = -20;
      sunLight.shadow.camera.right = 20;
      sunLight.shadow.camera.top = 20;
      sunLight.shadow.camera.bottom = -20;
      scene.add(sunLight);

      var flashlight = new THREE.SpotLight(0xfff2d6, 3.2, 28, Math.PI / 5.0, 0.42, 1.3);
      flashlight.castShadow = false;
      var flashTarget = new THREE.Object3D();
      flashTarget.position.set(0, 0, -5);
      playCamera.add(flashlight); playCamera.add(flashTarget); flashlight.target = flashTarget;
      flashlight.visible = false;
      scene.add(playCamera);

      // Visible 3rd-person player avatar (visible only in THIRD_PERSON mode)
      var playerRig = new THREE.Group();
      var avatarMat = new THREE.MeshStandardMaterial({ color: '#1E88E5', roughness: 0.5 });
      var avatarBody = new THREE.Mesh(new THREE.CylinderGeometry(0.28, 0.30, 1.05, 10), avatarMat);
      avatarBody.position.y = 0.75; avatarBody.castShadow = true;
      var avatarHead = new THREE.Mesh(new THREE.SphereGeometry(0.24, 12, 10), new THREE.MeshStandardMaterial({ color: '#FFCC99' }));
      avatarHead.position.y = 1.48; avatarHead.castShadow = true;
      playerRig.add(avatarBody); playerRig.add(avatarHead);
      playerRig.visible = false;
      scene.add(playerRig);

      var selectedId = null, factoryParts = [], selectedFactoryPartId = null;
      var objectMeshes = new Map(), factoryMeshes = new Map();
      var enemyData = new Map();
      var textureLoader = new THREE.TextureLoader();
      var factoryGroup = new THREE.Group();
      factoryGroup.name = 'CustomModelStudio';
      scene.add(factoryGroup);
      factoryGroup.visible = false;

      var raycaster = new THREE.Raycaster(), pointer = new THREE.Vector2();
      var gltfLoader = THREE.GLTFLoader ? new THREE.GLTFLoader() : null;
      var triggeredRules = new Set();
      var shakeTimer = 0, moveVec = { x: 0, y: 0 }, yaw = 0, pitch = 0;
      var playerPos = new THREE.Vector3(0, 0, 4.0);
      var velY = 0, isGrounded = true, isSprinting = false;
      var keys = new Set();

      function getCurrentPixelScale() {
        var ps1 = (projectState && projectState.ps1Settings) || {};
        return ps1.enabled ? Math.max(0.28, Math.min(1.0, ps1.pixelScale || 0.55)) : 1.0;
      }

      function applyEnvironmentAndPs1() {
        if (!projectState) return;
        var ps1 = projectState.ps1Settings || {};
        var env = projectState.environment || {};
        var ctrl = projectState.playerControls || {};
        var presetCfg = global.MicroGraphics.getEnvironmentPresetConfig(env.stylePreset);

        var skyHex = env.skyColor || presetCfg.sky;
        scene.background = new THREE.Color(skyHex);

        var fogOn = env.fogEnabled !== undefined ? env.fogEnabled : presetCfg.fog;
        if (fogOn || (ps1.enabled && ps1.fogDensity > 0.03)) {
          var fColor = (env.stylePreset === 'PS1_HORROR' || ps1.enabled) ? (ps1.fogColor || skyHex) : skyHex;
          var fDens = ps1.fogDensity > 0.005 ? ps1.fogDensity : presetCfg.fogDensity;
          scene.fog = new THREE.FogExp2(fColor, fDens);
        } else {
          scene.fog = null;
        }

        ambientLight.color = new THREE.Color(ps1.ambientColor || presetCfg.ambient);
        ambientLight.intensity = ps1.ambientIntensity !== undefined ? ps1.ambientIntensity : presetCfg.ambientInt;
        hemiLight.color = new THREE.Color(skyHex);
        hemiLight.intensity = (env.stylePreset === 'PS1_HORROR') ? 0.25 : 0.65;

        sunLight.color = new THREE.Color(env.sunColor || presetCfg.sun);
        sunLight.intensity = env.sunIntensity !== undefined ? env.sunIntensity : presetCfg.sunIntensity;

        flashlight.color = new THREE.Color(ps1.flashlightColor || '#FFF2D6');
        flashlight.intensity = ps1.flashlightIntensity !== undefined ? ps1.flashlightIntensity : 3.2;
        if (ctrl.enableFlashlight !== undefined) flashlightOn = !!ctrl.enableFlashlight;

        if (perfOpt) {
          perfOpt.applyResolutionScale(renderer, wrap, getCurrentPixelScale());
        }
        renderer.domElement.classList.toggle('ps1-pixelated', !!ps1.enabled);
        if (scanlines) {
          scanlines.style.display = (ps1.enabled && ps1.scanlinesEnabled !== false && viewportMode === 'play') ? 'block' : 'none';
        }
        syncControlButtonsVisibility();
      }

      function rebuildSceneObjects() {
        if (perfOpt) perfOpt.beginSceneLoad();
        if (transform) transform.detach();
        objectMeshes.forEach(function(o) {
          if (perfOpt) perfOpt.disposeTransientMaterialsAndGroups(o);
          scene.remove(o);
        });
        objectMeshes.clear();
        enemyData.clear();
        if (!projectState) return;
        applyEnvironmentAndPs1();

        var ps1Enabled = !!(projectState.ps1Settings && projectState.ps1Settings.enabled);
        var perf = projectState.performance || {};

        (projectState.objects || []).forEach(function(item) {
          var node;
          if (item.type === 'point_light' || item.type === 'spot_light') {
            var g = new THREE.Group();
            if (!isStandalone) {
              g.add(new THREE.Mesh(
                global.MicroGraphics.buildGeometry('sphere', perfOpt, true),
                new THREE.MeshBasicMaterial({ color: item.color || '#FF5252' })
              ));
            }
            var l = item.type === 'spot_light'
              ? new THREE.SpotLight(item.color || '#FF5252', item.lightIntensity || 2.5, item.lightDistance || 16, Math.PI / 4, 0.5)
              : new THREE.PointLight(item.color || '#FF5252', item.lightIntensity || 2.5, item.lightDistance || 16);
            l.castShadow = !!item.castShadow;
            g.add(l);
            g.userData.lightRef = l;
            node = g;
          } else if (item.type === 'custom_group' && Array.isArray(item.parts) && item.parts.length > 0) {
            var built = global.MicroGraphics.buildCompositeGroup(item.parts, item.textureDataUrl, perfOpt, textureLoader, ps1Enabled);
            node = built.group;
            if (item.lodEnabled !== false && perf.lodEnabled !== false && item.parts.length > 3) {
              var proxy = new THREE.Mesh(
                global.MicroGraphics.buildGeometry('box', perfOpt, true),
                global.MicroGraphics.createMaterial({ color: item.parts[0].color || item.color }, perfOpt, textureLoader, ps1Enabled)
              );
              proxy.position.y = 0.8;
              node = perfOpt.createLodWrapper(built.group, function() { return proxy; }, perf);
              node.userData.animatedNodes = built.animatedNodes;
            }
          } else if (item.type === 'glb_asset' && item.glbDataBase64 && gltfLoader) {
            var holder = new THREE.Group();
            var ph = new THREE.Mesh(
              global.MicroGraphics.buildGeometry('box', perfOpt, true),
              global.MicroGraphics.createMaterial({ color: item.color || '#7c4dff', textureDataUrl: item.textureDataUrl }, perfOpt, textureLoader, ps1Enabled)
            );
            holder.add(ph);
            try {
              var bin = atob(item.glbDataBase64);
              var arr = new Uint8Array(bin.length);
              for (var i = 0; i < bin.length; i++) arr[i] = bin.charCodeAt(i);
              gltfLoader.parse(arr.buffer, '', function(gltf) {
                holder.remove(ph);
                var customTex = item.textureDataUrl && perfOpt ? perfOpt.getCachedTexture(item.textureDataUrl, function() { return textureLoader.load(item.textureDataUrl); }) : null;
                gltf.scene.traverse(function(c) {
                  if (c.isMesh) {
                    c.castShadow = true; c.receiveShadow = true; c.userData.objectId = item.id;
                    if (customTex && c.material) { c.material.map = customTex; c.material.needsUpdate = true; }
                  }
                });
                holder.add(gltf.scene);
              });
            } catch (e) {}
            node = holder;
          } else {
            var mat = global.MicroGraphics.createMaterial({
              color: item.color,
              emissive: item.emissive,
              emissiveIntensity: item.emissiveIntensity,
              roughness: item.roughness,
              metalness: item.metalness,
              opacity: item.opacity,
              materialPreset: item.materialPreset,
              textureDataUrl: item.textureDataUrl,
              doubleSide: item.type === 'plane'
            }, perfOpt, textureLoader, ps1Enabled);
            node = new THREE.Mesh(global.MicroGraphics.buildGeometry(item.type, perfOpt, false), mat);
            node.castShadow = item.castShadow !== false;
            node.receiveShadow = item.receiveShadow !== false;
          }

          node.position.set(item.position.x, item.position.y, item.position.z);
          node.rotation.set(item.rotation.x, item.rotation.y, item.rotation.z);
          node.scale.set(item.scale.x, item.scale.y, item.scale.z);
          node.userData.objectId = item.id;
          node.userData.objectName = item.name || item.id;
          node.userData.itemMeta = item;
          node.userData.spawnPos = { x: item.position.x, y: item.position.y, z: item.position.z };
          node.traverse(function(c) { c.userData.objectId = item.id; c.userData.objectName = item.name || item.id; });

          if (item.behaviorType && item.behaviorType !== 'NONE') {
            enemyData.set(item.id, {
              angle: Math.random() * Math.PI * 2,
              collected: false,
              spawnX: item.position.x,
              spawnY: item.position.y,
              spawnZ: item.position.z
            });
          }

          scene.add(node);
          objectMeshes.set(item.id, node);
        });

        if (perfOpt) {
          perfOpt.applyLightAndCullingBudget(scene, perf);
          perfOpt.endSceneLoad();
        }
        if (transform && viewportMode === 'edit' && selectedId && objectMeshes.has(selectedId)) {
          transform.attach(objectMeshes.get(selectedId));
        }
        updateQuestHud();
      }

      function rebuildFactoryParts() {
        if (transform && viewportMode === 'factory') transform.detach();
        if (perfOpt) perfOpt.disposeTransientMaterialsAndGroups(factoryGroup);
        while (factoryGroup.children.length > 0) factoryGroup.remove(factoryGroup.children[0]);
        factoryMeshes.clear();

        var built = global.MicroGraphics.buildCompositeGroup(factoryParts, '', perfOpt, textureLoader, false);
        // Transfer children directly to factoryGroup for clean GLTFExporter output
        while (built.group.children.length > 0) {
          var child = built.group.children[0];
          factoryGroup.add(child);
          if (child.userData.partId) factoryMeshes.set(child.userData.partId, child);
        }
        factoryGroup.userData.animatedNodes = built.animatedNodes;

        if (transform && viewportMode === 'factory' && selectedFactoryPartId && factoryMeshes.has(selectedFactoryPartId)) {
          transform.attach(factoryMeshes.get(selectedFactoryPartId));
        }
      }

      function renderMenuOverlay() {
        if (!menuOverlay) return;
        if (!projectState || !projectState.menus) { menuOverlay.style.display = 'none'; return; }
        var key = activeMenuPreview;
        if (!key && viewportMode === 'play' && isGamePaused) key = 'pauseMenu';
        if (!key) { menuOverlay.style.display = 'none'; return; }
        var cfg = projectState.menus[key];
        if (!cfg) { menuOverlay.style.display = 'none'; return; }
        menuOverlay.style.display = 'flex';
        var card = document.getElementById('menu-card');
        if (card) {
          card.style.background = cfg.bgColor || 'rgba(10,12,16,0.9)';
          card.style.borderColor = cfg.accentColor || '#00E676';
          card.style.color = cfg.textColor || '#F3EFEA';
        }
        var tEl = document.getElementById('menu-title'); if (tEl) tEl.textContent = cfg.title || '';
        var sEl = document.getElementById('menu-sub'); if (sEl) sEl.textContent = cfg.subtitle || '';
        var btnsWrap = document.getElementById('menu-btns');
        if (btnsWrap) {
          btnsWrap.innerHTML = '';
          (cfg.buttons || []).forEach(function(btn) {
            var el = document.createElement('button');
            el.className = 'menu-btn'; el.type = 'button'; el.textContent = btn.label;
            el.style.background = btn.bgColor || '#00C853'; el.style.color = btn.textColor || '#FFFFFF';
            el.onclick = function() {
              if (audioMgr) audioMgr.playSpatialSfx('click');
              if (btn.action === 'START_GAME' || btn.action === 'RESUME_GAME') {
                activeMenuPreview = null; isGamePaused = false;
                if (viewportMode !== 'play') { viewportMode = 'play'; callAndroid('onModeChanged', 'play'); }
                if (audioMgr && projectState.environment) audioMgr.startAmbient(projectState.environment.stylePreset);
                updateVisibilityForMode();
              } else if (btn.action === 'OPEN_SETTINGS') {
                activeMenuPreview = 'settingsMenu'; renderMenuOverlay();
              } else if (btn.action === 'BACK_MAIN') {
                activeMenuPreview = 'mainMenu'; renderMenuOverlay();
              } else if (btn.action === 'TOGGLE_PS1' && projectState) {
                projectState.ps1Settings.enabled = !projectState.ps1Settings.enabled;
                applyEnvironmentAndPs1();
              } else if (btn.action === 'TOGGLE_FLASHLIGHT') {
                flashlightOn = !flashlightOn;
                flashlight.visible = viewportMode === 'play' && flashlightOn;
              }
            };
            btnsWrap.appendChild(el);
          });
        }
      }

      function updateVisibilityForMode() {
        var isFactory = viewportMode === 'factory', isPlay = viewportMode === 'play';
        objectMeshes.forEach(function(obj) { obj.visible = !isFactory; });
        factoryGroup.visible = isFactory;
        gridHelper.visible = !isPlay;
        if (orbit) orbit.enabled = !isPlay;
        if (transform) { transform.visible = !isPlay; transform.enabled = !isPlay; }
        activeCamera = isPlay ? playCamera : editorCamera;
        flashlight.visible = isPlay && flashlightOn;
        if (playControls) playControls.style.display = (isPlay && !isGamePaused && !activeMenuPreview) ? 'block' : 'none';
        if (crosshair) crosshair.style.display = (isPlay && !isGamePaused && !activeMenuPreview) ? 'block' : 'none';
        if (editNavPad) editNavPad.style.display = (!isPlay && !activeMenuPreview) ? 'flex' : 'none';

        var camMode = (projectState && projectState.playerControls && projectState.playerControls.cameraMode) || 'FIRST_PERSON';
        playerRig.visible = isPlay && camMode !== 'FIRST_PERSON';

        if (isFactory) {
          if (hudStatus) hudStatus.textContent = 'الاستوديو 3D الذكي • اسحب أو اطلب من Gemini';
          if (orbit) orbit.target.set(0, 0.85, 0);
          editorCamera.position.set(2.9, 2.2, 3.8);
          if (audioMgr) audioMgr.stopAllMedia();
        } else if (isPlay) {
          if (hudStatus) hudStatus.textContent = 'وضع اللعب • تحرّك وتفاعل';
          triggeredRules.clear();
          if (!activeMenuPreview && !isGamePaused && audioMgr && projectState && projectState.environment) {
            audioMgr.startAmbient(projectState.environment.stylePreset);
          }
        } else {
          if (hudStatus) hudStatus.textContent = 'وضع التحرير • اضغط على أي مجسم للتعديل';
          if (audioMgr) audioMgr.stopAllMedia();
        }
        applyEnvironmentAndPs1();
        renderMenuOverlay();
        updateQuestHud();
      }

      if (transform) {
        transform.addEventListener('dragging-changed', function(event) {
          if (orbit) orbit.enabled = !event.value && viewportMode !== 'play';
          if (!event.value && transform.object) {
            var obj = transform.object;
            var pos = JSON.stringify({ x: +obj.position.x.toFixed(3), y: +obj.position.y.toFixed(3), z: +obj.position.z.toFixed(3) });
            var rot = JSON.stringify({ x: +obj.rotation.x.toFixed(3), y: +obj.rotation.y.toFixed(3), z: +obj.rotation.z.toFixed(3) });
            var scl = JSON.stringify({ x: +obj.scale.x.toFixed(3), y: +obj.scale.y.toFixed(3), z: +obj.scale.z.toFixed(3) });
            if (viewportMode === 'factory' && obj.userData.partId) {
              callAndroid('onFactoryPartTransformed', obj.userData.partId, pos, rot, scl);
            } else if (viewportMode === 'edit' && obj.userData.objectId) {
              callAndroid('onObjectTransformed', obj.userData.objectId, pos, rot, scl);
            }
          }
        });
      }

      if (editNavPad) {
        editNavPad.querySelectorAll('.nav-pill-btn').forEach(function(btn) {
          btn.addEventListener('click', function(e) {
            e.stopPropagation();
            if (viewportMode === 'play') return;
            var act = btn.getAttribute('data-nav');
            var fwd = new THREE.Vector3();
            editorCamera.getWorldDirection(fwd); fwd.y = 0;
            if (fwd.lengthSq() < 0.001) fwd.set(0, 0, -1);
            fwd.normalize();
            var right = new THREE.Vector3(-fwd.z, 0, fwd.x);
            var delta = new THREE.Vector3();
            if (act === 'fwd') delta.copy(fwd).multiplyScalar(1.3);
            else if (act === 'back') delta.copy(fwd).multiplyScalar(-1.3);
            else if (act === 'left') delta.copy(right).multiplyScalar(-1.3);
            else if (act === 'right') delta.copy(right).multiplyScalar(1.3);
            else if (act === 'reset') {
              if (viewportMode === 'factory') {
                editorCamera.position.set(2.9, 2.2, 3.8);
                if (orbit) orbit.target.set(0, 0.85, 0);
              } else {
                editorCamera.position.set(6.5, 5.2, 8.5);
                if (orbit) orbit.target.set(0, 0.8, 0);
              }
              return;
            }
            editorCamera.position.add(delta);
            if (orbit) orbit.target.add(delta);
          });
        });
      }

      function executeRule(rule, target) {
        if (rule.actionType === 'SHOW_MESSAGE') {
          showSubtitle(rule.paramText || rule.name);
          if (audioMgr) audioMgr.playSpatialSfx('click', target ? target.position : null);
        } else if (rule.actionType === 'JUMPSCARE_SHAKE') {
          shakeTimer = 0.55;
          if (jumpscareFlash) {
            jumpscareFlash.style.opacity = '1';
            setTimeout(function() { jumpscareFlash.style.opacity = '0'; }, 160);
          }
          showSubtitle(rule.paramText || '!');
          if (audioMgr) audioMgr.playSpatialSfx('scare', target ? target.position : null);
        } else if (rule.actionType === 'PLAY_SOUND') {
          var meta = target && target.userData.itemMeta;
          if (meta && meta.audioUrl && audioMgr) audioMgr.playMediaUrl(meta.audioUrl, meta.audioVolume, meta.audioLoop);
          else if (audioMgr) audioMgr.playSpatialSfx('collect', target ? target.position : null);
          if (rule.paramText) showSubtitle(rule.paramText);
        } else if (rule.actionType === 'TOGGLE_DOOR' && target) {
          target.rotation.y += Math.PI / 2;
          if (audioMgr) audioMgr.playSpatialSfx('click', target.position);
          showSubtitle(rule.paramText || 'تم فتح/إغلاق الباب');
        } else if (rule.actionType === 'COLLECT_ITEM' && target) {
          target.visible = false;
          scoreCount += 10;
          if (audioMgr) audioMgr.playSpatialSfx('collect', target.position);
          showSubtitle(rule.paramText || ('+10 نقاط (' + scoreCount + ')'));
          updateQuestHud();
        } else if (rule.actionType === 'COMPLETE_QUEST') {
          var q = (projectState.quests || []).find(function(x) { return x.targetObjectId === rule.targetObjectId || !x.completed; });
          if (q) q.completed = true;
          scoreCount += 25;
          if (audioMgr) audioMgr.playSpatialSfx('collect', target ? target.position : null);
          showSubtitle(rule.paramText || (q ? 'أُنجزت المهمة: ' + q.title : 'مهمة مكتملة!'));
          updateQuestHud();
        } else if (rule.actionType === 'END_GAME') {
          showSubtitle(rule.paramText || 'انتهت اللعبة!');
          isGamePaused = true; activeMenuPreview = 'mainMenu'; updateVisibilityForMode();
        }
      }

      function evaluateLogicRules(isInteractPressed) {
        if (!projectState || !Array.isArray(projectState.logicRules)) return;
        var nowSec = performance.now() / 1000;
        projectState.logicRules.forEach(function(rule) {
          if (!rule.enabled) return;
          var target = objectMeshes.get(rule.targetObjectId);
          var dist = target ? playerPos.distanceTo(target.position) : 999;
          var fire = false;
          if (rule.triggerType === 'ON_START' && !triggeredRules.has(rule.id)) {
            fire = true; triggeredRules.add(rule.id);
          } else if (rule.triggerType === 'ON_TIMER' && rule.actionType === 'FLICKER_LIGHT' && target && target.userData.lightRef) {
            target.userData.lightRef.intensity = Math.sin(nowSec * 19.0) * Math.cos(nowSec * 7.3) > 0.15 ? 2.8 : 0.25;
          } else if (rule.triggerType === 'ON_PROXIMITY') {
            if (dist <= (rule.radius || 3.5) && !triggeredRules.has(rule.id)) { fire = true; triggeredRules.add(rule.id); }
            else if (dist > (rule.radius || 3.5) + 1.5) triggeredRules.delete(rule.id);
          } else if (rule.triggerType === 'ON_INTERACT' && isInteractPressed && dist <= (rule.radius || 4.5)) {
            fire = true;
          } else if (rule.triggerType === 'ON_FLASHLIGHT_HIT' && flashlightOn && target && dist < 11.0) {
            var dir = new THREE.Vector3(); playCamera.getWorldDirection(dir);
            var toObj = target.position.clone().sub(playCamera.position).normalize();
            if (dir.dot(toObj) > 0.92 && !triggeredRules.has(rule.id)) { fire = true; triggeredRules.add(rule.id); }
          }
          if (fire) executeRule(rule, target);
        });
      }

      function triggerPlayTap(clientX, clientY) {
        var rect = renderer.domElement.getBoundingClientRect();
        pointer.x = ((clientX - rect.left) / rect.width) * 2 - 1;
        pointer.y = -((clientY - rect.top) / rect.height) * 2 + 1;
        raycaster.setFromCamera(pointer, playCamera);
        var hits = raycaster.intersectObjects(Array.from(objectMeshes.values()), true);
        if (hits.length === 0) return;
        var curr = hits[0].object;
        while (curr && !curr.userData.objectId) curr = curr.parent;
        if (!curr || !curr.userData.objectId) return;
        var tappedId = curr.userData.objectId;
        var tappedName = curr.userData.objectName || tappedId;
        var meta = curr.userData.itemMeta;
        if (meta && meta.behaviorType === 'COLLECTIBLE') {
          curr.visible = false; scoreCount += 10;
          if (audioMgr) audioMgr.playSpatialSfx('collect', curr.position);
          showSubtitle('تم جمع ' + tappedName + ' (+10)');
          updateQuestHud();
          return;
        }
        var handled = false;
        (projectState && projectState.logicRules || []).forEach(function(r) {
          if (r.enabled && r.targetObjectId === tappedId && (r.triggerType === 'ON_INTERACT' || r.triggerType === 'ON_PROXIMITY')) {
            handled = true; executeRule(r, curr);
          }
        });
        if (!handled) {
          if (audioMgr) audioMgr.playSpatialSfx('click', curr.position);
          showSubtitle(tappedName);
        }
      }

      var downPos = null;
      renderer.domElement.addEventListener('pointerdown', function(e) { downPos = { x: e.clientX, y: e.clientY }; });
      renderer.domElement.addEventListener('pointerup', function(e) {
        if (!downPos || viewportMode === 'play' || (transform && transform.dragging)) return;
        if (Math.hypot(e.clientX - downPos.x, e.clientY - downPos.y) > 16) return;
        var rect = renderer.domElement.getBoundingClientRect();
        pointer.x = ((e.clientX - rect.left) / rect.width) * 2 - 1;
        pointer.y = -((e.clientY - rect.top) / rect.height) * 2 + 1;
        raycaster.setFromCamera(pointer, editorCamera);
        if (viewportMode === 'factory') {
          var hits = raycaster.intersectObjects(Array.from(factoryMeshes.values()), false);
          if (hits.length > 0) {
            selectedFactoryPartId = hits[0].object.userData.partId;
            if (transform) transform.attach(hits[0].object);
            callAndroid('onFactoryPartSelected', selectedFactoryPartId);
          }
        } else {
          var sHits = raycaster.intersectObjects(Array.from(objectMeshes.values()), true);
          if (sHits.length > 0) {
            var curr = sHits[0].object;
            while (curr && !curr.userData.objectId) curr = curr.parent;
            if (curr && curr.userData.objectId) {
              selectedId = curr.userData.objectId;
              if (transform) transform.attach(curr);
              callAndroid('onObjectSelected', selectedId);
            }
          }
        }
      });

      setupPlayInputs(
        function() { flashlightOn = !flashlightOn; flashlight.visible = flashlightOn; return flashlightOn; },
        function() {
          var ctrl = (projectState && projectState.playerControls) || {};
          if (isGrounded && ctrl.enableJump !== false) {
            velY = ctrl.jumpForce || 6.5;
            isGrounded = false;
            if (audioMgr) audioMgr.playSpatialSfx('jump');
          }
        },
        function(on) { isSprinting = !!on; },
        function() { evaluateLogicRules(true); },
        function() { isGamePaused = !isGamePaused; updateVisibilityForMode(); },
        function(dx, dy) { moveVec.x = dx; moveVec.y = dy; },
        function(dyaw, dpitch) { yaw -= dyaw; pitch = Math.max(-1.25, Math.min(1.25, pitch - dpitch)); },
        function(tx, ty) { triggerPlayTap(tx, ty); },
        keys
      );

      var lastTime = performance.now();
      function animate() {
        requestAnimationFrame(animate);
        var now = performance.now();
        var dt = Math.min(0.05, (now - lastTime) / 1000);
        lastTime = now;
        var timeSec = now / 1000;

        if (viewportMode === 'factory') {
          global.MicroGraphics.animateCompositeGroup(factoryGroup, timeSec, false);
        } else if (viewportMode === 'play' && !isGamePaused && !activeMenuPreview) {
          var ctrl = (projectState && projectState.playerControls) || {};
          var kx = 0, ky = 0;
          if (keys.has('KeyW') || keys.has('ArrowUp')) ky -= 1;
          if (keys.has('KeyS') || keys.has('ArrowDown')) ky += 1;
          if (keys.has('KeyA') || keys.has('ArrowLeft')) kx -= 1;
          if (keys.has('KeyD') || keys.has('ArrowRight')) kx += 1;
          var mx = moveVec.x + kx, my = moveVec.y + ky;
          var baseSpeed = ctrl.moveSpeed || 5.2;
          var speed = isSprinting && ctrl.enableSprint !== false ? baseSpeed * (ctrl.sprintMultiplier || 1.65) : baseSpeed;

          var fwd = new THREE.Vector3(-Math.sin(yaw), 0, -Math.cos(yaw));
          var right = new THREE.Vector3(Math.cos(yaw), 0, -Math.sin(yaw));
          if (Math.abs(mx) > 0.05 || Math.abs(my) > 0.05) {
            playerPos.addScaledVector(fwd, -my * speed * dt);
            playerPos.addScaledVector(right, mx * speed * dt);
          }

          // Vertical physics (jump & gravity)
          if (!isGrounded || velY !== 0) {
            playerPos.y += velY * dt;
            velY -= 16.0 * dt;
            if (playerPos.y <= 0) { playerPos.y = 0; velY = 0; isGrounded = true; }
          }

          var camMode = ctrl.cameraMode || 'FIRST_PERSON';
          playerRig.position.copy(playerPos);
          playerRig.rotation.y = yaw;
          if (camMode === 'THIRD_PERSON') {
            playCamera.position.set(
              playerPos.x + Math.sin(yaw) * 4.2,
              playerPos.y + 2.4 - pitch * 1.4,
              playerPos.z + Math.cos(yaw) * 4.2
            );
            playCamera.lookAt(playerPos.x, playerPos.y + 1.3, playerPos.z);
          } else if (camMode === 'TOP_DOWN') {
            playCamera.position.set(playerPos.x, playerPos.y + 11.5, playerPos.z + 5.5);
            playCamera.lookAt(playerPos.x, playerPos.y + 0.5, playerPos.z);
          } else {
            playCamera.rotation.order = 'YXZ';
            playCamera.rotation.y = yaw;
            playCamera.rotation.x = pitch;
            playCamera.position.set(playerPos.x, playerPos.y + 1.65, playerPos.z);
          }

          if (shakeTimer > 0) {
            shakeTimer -= dt;
            playCamera.position.x += (Math.random() - 0.5) * 0.14;
          }

          // Animate objects, collectibles, and AI behaviors
          objectMeshes.forEach(function(node, id) {
            var meta = node.userData.itemMeta;
            if (!meta || !node.visible) return;
            global.MicroGraphics.animateCompositeGroup(node, timeSec, true);

            if (meta.behaviorType === 'COLLECTIBLE') {
              node.rotation.y += dt * 2.2;
              if (playerPos.distanceTo(node.position) < 1.6) {
                node.visible = false;
                scoreCount += 10;
                if (audioMgr) audioMgr.playSpatialSfx('collect', node.position);
                showSubtitle('تم جمع: ' + meta.name + ' (+10)');
                (projectState.quests || []).forEach(function(q) {
                  if (q.targetObjectId === id) q.completed = true;
                });
                updateQuestHud();
              }
            } else if (meta.behaviorType === 'ENEMY_PATROL' || meta.behaviorType === 'ENEMY_CHASE') {
              var ed = enemyData.get(id);
              if (ed) {
                var distToPlayer = playerPos.distanceTo(node.position);
                var spd = meta.moveSpeed || 2.0;
                if (meta.behaviorType === 'ENEMY_CHASE' || distToPlayer < (meta.patrolRadius || 4.0) * 1.8) {
                  if (distToPlayer > 1.35) {
                    var dx = playerPos.x - node.position.x, dz = playerPos.z - node.position.z;
                    var len = Math.hypot(dx, dz) || 1;
                    node.position.x += (dx / len) * spd * dt;
                    node.position.z += (dz / len) * spd * dt;
                    node.rotation.y = Math.atan2(dx, dz);
                  }
                } else {
                  ed.angle += dt * 0.7;
                  var r = meta.patrolRadius || 3.5;
                  var nx = ed.spawnX + Math.cos(ed.angle) * r;
                  var nz = ed.spawnZ + Math.sin(ed.angle) * r;
                  node.rotation.y = Math.atan2(nx - node.position.x, nz - node.position.z);
                  node.position.x = nx; node.position.z = nz;
                }
              }
            }
          });

          evaluateLogicRules(false);
        } else {
          if (orbit) orbit.update();
        }

        renderer.render(scene, activeCamera);

        if (perfOpt) {
          perfOpt.tick(
            renderer,
            scene,
            projectState ? projectState.performance : null,
            getCurrentPixelScale(),
            wrap,
            isStandalone ? null : function(stats) {
              callAndroid('onPerfStats', JSON.stringify(stats));
            }
          );
        }
      }

      function onResize() {
        var w = Math.max(100, wrap.clientWidth || window.innerWidth);
        var h = Math.max(100, wrap.clientHeight || window.innerHeight);
        editorCamera.aspect = w / h; editorCamera.updateProjectionMatrix();
        playCamera.aspect = w / h; playCamera.updateProjectionMatrix();
        if (perfOpt) perfOpt.applyResolutionScale(renderer, wrap, getCurrentPixelScale());
        else renderer.setSize(w, h, false);
      }
      if (window.ResizeObserver) new ResizeObserver(onResize).observe(wrap);
      window.addEventListener('resize', onResize);
      onResize();
      if (projectState) {
        rebuildSceneObjects();
        updateVisibilityForMode();
      }
      animate();

      global.microEngine = {
        loadProject: function(jsonStr) {
          try {
            projectState = typeof jsonStr === 'string' ? JSON.parse(jsonStr) : jsonStr;
            if (customHtmlSlot) customHtmlSlot.innerHTML = projectState.customHtmlSnippet || '';
            rebuildSceneObjects();
            renderMenuOverlay();
          } catch (e) {}
        },
        setViewportMode: function(mode) {
          viewportMode = mode;
          if (mode !== 'play') isGamePaused = false;
          updateVisibilityForMode();
        },
        setGizmoMode: function(mode) { if (transform) transform.setMode(mode); },
        selectObject: function(id) {
          selectedId = id;
          if (transform && viewportMode === 'edit' && id && objectMeshes.has(id)) transform.attach(objectMeshes.get(id));
          else if (transform && viewportMode === 'edit') transform.detach();
        },
        setFactoryParts: function(partsJson, selId) {
          try {
            factoryParts = typeof partsJson === 'string' ? JSON.parse(partsJson) : partsJson;
            selectedFactoryPartId = selId || null;
            rebuildFactoryParts();
          } catch (e) {}
        },
        selectFactoryPart: function(partId) {
          selectedFactoryPartId = partId;
          if (transform && viewportMode === 'factory' && partId && factoryMeshes.has(partId)) transform.attach(factoryMeshes.get(partId));
          else if (transform && viewportMode === 'factory') transform.detach();
        },
        previewMenu: function(menuKey) { activeMenuPreview = menuKey || null; renderMenuOverlay(); },
        captureViewportSnapshot: function() {
          try {
            renderer.render(scene, activeCamera);
            var dataUrl = renderer.domElement.toDataURL('image/jpeg', 0.72);
            callAndroid('onViewportSnapshot', dataUrl);
            return dataUrl;
          } catch (e) {
            callAndroid('onEngineError', 'تعذر التقاط صورة النموذج');
            return '';
          }
        },
        exportFactoryGlb: function() {
          if (!THREE.GLTFExporter) { callAndroid('onEngineError', 'GLTFExporter غير متاح'); return; }
          new THREE.GLTFExporter().parse(factoryGroup, function(result) {
            var bytes = new Uint8Array(result), bin = '';
            for (var i = 0; i < bytes.length; i += 0x8000) {
              bin += String.fromCharCode.apply(null, bytes.subarray(i, i + 0x8000));
            }
            callAndroid('onGlbExported', btoa(bin));
          }, { binary: true });
        }
      };
      callAndroid('onEngineReady');
    }

    if (global.THREE) {
      bootThree();
    } else {
      callAndroid('onEngineError', 'تعذر تحميل Three.js');
    }
  }

  global.MicroEngineRuntime = {
    boot: createEngineRuntime
  };
})(window);
