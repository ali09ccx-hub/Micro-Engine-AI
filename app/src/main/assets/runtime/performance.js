/**
 * micro engine - Unified Performance Optimizer & Live Diagnostics
 */
(function(global) {
  'use strict';

  function createOptimizer() {
    var geoCache = new Map();
    var texCache = new Map();
    var matCache = new Map();

    var frames = 0;
    var lastSampleTime = performance.now();
    var currentFps = 60;
    var lowFpsStreak = 0;
    var highFpsStreak = 0;
    var dynamicPixelMultiplier = 1.0;
    var sceneLoadStart = 0;
    var lastSceneLoadMs = 0;
    var lastEmitTime = 0;
    var hudEl = null;

    function getSharedGeometry(key, factoryFn) {
      if (geoCache.has(key)) return geoCache.get(key);
      var geo = factoryFn();
      geoCache.set(key, geo);
      return geo;
    }

    function getCachedTexture(key, factoryFn) {
      if (!key) return null;
      if (texCache.has(key)) return texCache.get(key);
      var tex = factoryFn();
      if (tex) texCache.set(key, tex);
      return tex;
    }

    function disposeTransientMaterialsAndGroups(rootGroup) {
      if (!rootGroup) return;
      rootGroup.traverse(function(child) {
        if (child.isMesh && child.material && !child.userData.isSharedMaterial) {
          if (Array.isArray(child.material)) {
            child.material.forEach(function(m) { if (m && m.dispose) m.dispose(); });
          } else if (child.material.dispose) {
            child.material.dispose();
          }
        }
      });
    }

    function beginSceneLoad() {
      sceneLoadStart = performance.now();
    }

    function endSceneLoad() {
      lastSceneLoadMs = Math.max(1, Math.round(performance.now() - sceneLoadStart));
    }

    function applyLightAndCullingBudget(scene, perf) {
      if (!scene || !perf) return;
      var maxShadows = typeof perf.maxShadowLights === 'number' ? perf.maxShadowLights : 2;
      var frustumCulling = perf.frustumCulling !== false;
      var shadowCount = 0;

      scene.traverse(function(node) {
        if (node.isMesh) {
          node.frustumCulled = frustumCulling;
        }
        if (node.isLight && (node.isDirectionalLight || node.isSpotLight || node.isPointLight)) {
          if (node.castShadow) {
            if (shadowCount < maxShadows) {
              shadowCount++;
              if (node.shadow && node.shadow.mapSize) {
                var targetMap = maxShadows <= 1 ? 512 : 1024;
                if (node.shadow.mapSize.x > targetMap) {
                  node.shadow.mapSize.set(targetMap, targetMap);
                }
              }
            } else {
              node.castShadow = false;
            }
          }
        }
      });
    }

    function createLodWrapper(highNode, lowProxyFactory, perf) {
      if (!perf || perf.lodEnabled === false || typeof THREE === 'undefined' || !THREE.LOD) {
        return highNode;
      }
      var lod = new THREE.LOD();
      lod.addLevel(highNode, 0);
      if (typeof lowProxyFactory === 'function') {
        var lowNode = lowProxyFactory();
        if (lowNode) {
          lod.addLevel(lowNode, 26);
        }
      }
      return lod;
    }

    function ensureHud(parentEl) {
      if (hudEl || !parentEl) return hudEl;
      hudEl = document.createElement('div');
      hudEl.id = 'micro-perf-hud';
      hudEl.style.cssText = [
        'position:absolute',
        'top:10px',
        'left:10px',
        'z-index:13',
        'background:rgba(10,14,22,0.82)',
        'border:1px solid rgba(0,230,118,0.45)',
        'border-radius:8px',
        'padding:5px 9px',
        'font-family:monospace',
        'font-size:11px',
        'line-height:1.35',
        'color:#d8f5e5',
        'pointer-events:none',
        'direction:ltr',
        'text-align:left',
        'display:none'
      ].join(';');
      parentEl.appendChild(hudEl);
      return hudEl;
    }

    function collectDiagnostics(renderer, scene, perf, basePixelScale) {
      var info = renderer && renderer.info ? renderer.info : { render: { triangles: 0, calls: 0 } };
      var triangles = (info.render && info.render.triangles) || 0;
      var drawCalls = (info.render && info.render.calls) || 0;
      var objCount = 0;
      var shadowLights = 0;

      if (scene) {
        scene.traverse(function(n) {
          if (n.userData && n.userData.objectId && n.parent === scene) objCount++;
          if (n.isLight && n.castShadow) shadowLights++;
        });
      }

      var memMb = 0;
      if (performance && performance.memory && performance.memory.usedJSHeapSize) {
        memMb = +(performance.memory.usedJSHeapSize / (1024 * 1024)).toFixed(1);
      } else {
        // Portable fallback estimate when browser hides performance.memory
        memMb = +(12 + objCount * 0.45 + triangles * 0.0008).toFixed(1);
      }

      var warnings = [];
      if (currentFps < 30) {
        warnings.push('انخفاض FPS (' + currentFps + ') — تم تفعيل تقليل الدقة التلقائي');
      }
      if (triangles > 45000) {
        warnings.push('عدد المضلعات مرتفع (' + triangles + ') — يُنصح بتبسيط النماذج أو استخدام LOD');
      }
      if (drawCalls > 110) {
        warnings.push('عمليات الرسم (Draw Calls) مرتفعة: ' + drawCalls);
      }
      if (shadowLights > 3) {
        warnings.push('عدد الأضواء ذات الظلال كبير (' + shadowLights + ')');
      }

      return {
        fps: currentFps,
        memoryMb: memMb,
        loadTimeMs: lastSceneLoadMs,
        objectCount: objCount,
        triangleCount: triangles,
        drawCalls: drawCalls,
        pixelScaleApplied: +((basePixelScale || 1.0) * dynamicPixelMultiplier).toFixed(2),
        warnings: warnings
      };
    }

    function tick(renderer, scene, perf, basePixelScale, parentEl, onStatsCallback) {
      frames++;
      var now = performance.now();
      var elapsed = now - lastSampleTime;
      if (elapsed < 550) return null;

      currentFps = Math.max(1, Math.round((frames * 1000) / elapsed));
      frames = 0;
      lastSampleTime = now;

      var targetFps = (perf && perf.targetFps) || 60;
      if (perf && perf.autoOptimize !== false) {
        if (currentFps < Math.max(24, targetFps * 0.55)) {
          lowFpsStreak++;
          highFpsStreak = 0;
          if (lowFpsStreak >= 2 && dynamicPixelMultiplier > 0.55) {
            dynamicPixelMultiplier = Math.max(0.55, +(dynamicPixelMultiplier - 0.15).toFixed(2));
            applyResolutionScale(renderer, parentEl, basePixelScale);
          }
        } else if (currentFps >= targetFps * 0.88) {
          highFpsStreak++;
          lowFpsStreak = 0;
          if (highFpsStreak >= 4 && dynamicPixelMultiplier < 1.0) {
            dynamicPixelMultiplier = Math.min(1.0, +(dynamicPixelMultiplier + 0.1).toFixed(2));
            applyResolutionScale(renderer, parentEl, basePixelScale);
          }
        }
      } else {
        dynamicPixelMultiplier = 1.0;
      }

      var stats = collectDiagnostics(renderer, scene, perf, basePixelScale);

      if (parentEl) {
        var el = ensureHud(parentEl);
        var showHud = !perf || perf.showDiagnosticsHud !== false;
        el.style.display = showHud ? 'block' : 'none';
        if (showHud) {
          var fpsColor = stats.fps >= 45 ? '#00E676' : (stats.fps >= 28 ? '#FFB300' : '#FF5252');
          el.innerHTML =
            '<span style="color:' + fpsColor + ';font-weight:700">' + stats.fps + ' FPS</span>' +
            ' | ' + stats.memoryMb + ' MB' +
            ' | Objs: ' + stats.objectCount +
            ' | Tris: ' + stats.triangleCount +
            ' | Load: ' + stats.loadTimeMs + 'ms' +
            (stats.warnings.length > 0 ? '<div style="color:#FFB300;direction:rtl;text-align:right;margin-top:2px">⚠ ' + stats.warnings[0] + '</div>' : '');
        }
      }

      if (typeof onStatsCallback === 'function' && now - lastEmitTime >= 900) {
        lastEmitTime = now;
        onStatsCallback(stats);
      }
      return stats;
    }

    function applyResolutionScale(renderer, parentEl, baseScale) {
      if (!renderer || !parentEl) return;
      var w = Math.max(100, parentEl.clientWidth || window.innerWidth);
      var h = Math.max(100, parentEl.clientHeight || window.innerHeight);
      var finalScale = Math.max(0.25, Math.min(1.0, (baseScale || 1.0) * dynamicPixelMultiplier));
      renderer.setPixelRatio((window.devicePixelRatio || 1) * finalScale);
      renderer.setSize(w, h, false);
    }

    function clearCaches() {
      geoCache.forEach(function(g) { if (g && g.dispose) g.dispose(); });
      geoCache.clear();
      texCache.forEach(function(t) { if (t && t.dispose) t.dispose(); });
      texCache.clear();
      matCache.clear();
    }

    return {
      getSharedGeometry: getSharedGeometry,
      getCachedTexture: getCachedTexture,
      disposeTransientMaterialsAndGroups: disposeTransientMaterialsAndGroups,
      beginSceneLoad: beginSceneLoad,
      endSceneLoad: endSceneLoad,
      applyLightAndCullingBudget: applyLightAndCullingBudget,
      createLodWrapper: createLodWrapper,
      applyResolutionScale: applyResolutionScale,
      tick: tick,
      collectDiagnostics: collectDiagnostics,
      clearCaches: clearCaches
    };
  }

  global.MicroPerfOptimizer = {
    create: createOptimizer
  };
})(window);
