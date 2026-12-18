/**
 * micro engine - Procedural PBR Graphics, Material Presets, Rigging & Animation Builder
 */
(function(global) {
  'use strict';

  function hexToRgb(hex) {
    var clean = (hex || '#4E8DF5').replace('#', '');
    if (clean.length === 3) {
      clean = clean[0] + clean[0] + clean[1] + clean[1] + clean[2] + clean[2];
    }
    var num = parseInt(clean, 16);
    if (isNaN(num)) return { r: 78, g: 141, b: 245 };
    return { r: (num >> 16) & 255, g: (num >> 8) & 255, b: num & 255 };
  }

  function createProceduralPbrTexture(preset, baseColorHex, perfOptimizer) {
    var p = (preset || 'standard').toLowerCase();
    if (p === 'standard' || p === 'glass' || p === 'emissive' || p === 'plastic') {
      return null;
    }
    var cacheKey = 'proc_' + p + '_' + (baseColorHex || '#ffffff');
    var buildTex = function() {
      var canvas = document.createElement('canvas');
      canvas.width = 128;
      canvas.height = 128;
      var ctx = canvas.getContext('2d');
      var rgb = hexToRgb(baseColorHex);
      ctx.fillStyle = 'rgb(' + rgb.r + ',' + rgb.g + ',' + rgb.b + ')';
      ctx.fillRect(0, 0, 128, 128);

      if (p === 'wood') {
        for (var y = 0; y < 128; y += 3) {
          var shade = Math.sin(y * 0.25) * 18;
          ctx.fillStyle = shade > 0 ? 'rgba(255,235,205,0.09)' : 'rgba(25,12,4,0.14)';
          ctx.fillRect(0, y, 128, 2);
        }
        ctx.strokeStyle = 'rgba(30,15,5,0.18)';
        ctx.lineWidth = 1.5;
        ctx.beginPath();
        ctx.ellipse(64, 64, 24, 10, 0.1, 0, Math.PI * 2);
        ctx.stroke();
      } else if (p === 'metal') {
        for (var i = 0; i < 64; i++) {
          ctx.fillStyle = i % 2 === 0 ? 'rgba(255,255,255,0.06)' : 'rgba(0,0,0,0.06)';
          ctx.fillRect(0, i * 2, 128, 1);
        }
      } else if (p === 'stone') {
        for (var s = 0; s < 140; s++) {
          var sx = (s * 37) % 128;
          var sy = (s * 61) % 128;
          ctx.fillStyle = s % 2 === 0 ? 'rgba(255,255,255,0.10)' : 'rgba(0,0,0,0.12)';
          ctx.fillRect(sx, sy, 4, 3);
        }
        ctx.strokeStyle = 'rgba(0,0,0,0.18)';
        ctx.strokeRect(0, 0, 64, 64);
        ctx.strokeRect(64, 64, 64, 64);
      } else if (p === 'fabric') {
        ctx.fillStyle = 'rgba(255,255,255,0.07)';
        for (var fx = 0; fx < 128; fx += 4) ctx.fillRect(fx, 0, 1, 128);
        ctx.fillStyle = 'rgba(0,0,0,0.07)';
        for (var fy = 0; fy < 128; fy += 4) ctx.fillRect(0, fy, 128, 1);
      } else if (p === 'leather') {
        for (var l = 0; l < 90; l++) {
          var lx = (l * 43) % 128;
          var ly = (l * 29) % 128;
          ctx.fillStyle = l % 2 === 0 ? 'rgba(255,255,255,0.05)' : 'rgba(0,0,0,0.09)';
          ctx.beginPath();
          ctx.arc(lx, ly, 2.2, 0, Math.PI * 2);
          ctx.fill();
        }
      }

      var tex = new THREE.CanvasTexture(canvas);
      tex.wrapS = THREE.RepeatWrapping;
      tex.wrapT = THREE.RepeatWrapping;
      tex.encoding = THREE.sRGBEncoding;
      return tex;
    };

    return perfOptimizer ? perfOptimizer.getCachedTexture(cacheKey, buildTex) : buildTex();
  }

  function buildGeometry(type, perfOptimizer, lowDetail) {
    var key = (type || 'box').toLowerCase() + (lowDetail ? '_low' : '_hi');
    var factory = function() {
      var seg = lowDetail ? 6 : 14;
      switch ((type || 'box').toLowerCase()) {
        case 'cylinder':
          return new THREE.CylinderGeometry(0.5, 0.5, 1, seg);
        case 'sphere':
        case 'collectible':
          return new THREE.SphereGeometry(0.5, lowDetail ? 8 : 16, lowDetail ? 6 : 12);
        case 'cone':
          return new THREE.ConeGeometry(0.5, 1, seg);
        case 'plane':
          return new THREE.PlaneGeometry(1, 1);
        case 'torus':
          return new THREE.TorusGeometry(0.45, 0.16, lowDetail ? 6 : 10, lowDetail ? 10 : 20);
        case 'capsule':
          // Smooth capsule-like silhouette compatible with Three r128
          return new THREE.CylinderGeometry(0.42, 0.42, 1.0, seg);
        case 'arch':
          return new THREE.TorusGeometry(0.65, 0.22, 8, 16, Math.PI);
        case 'stairs':
        case 'door':
        case 'window':
        case 'box':
        default:
          return new THREE.BoxGeometry(1, 1, 1);
      }
    };
    return perfOptimizer ? perfOptimizer.getSharedGeometry(key, factory) : factory();
  }

  function createMaterial(opts, perfOptimizer, textureLoader, ps1Enabled) {
    var preset = (opts.materialPreset || 'standard').toLowerCase();
    var colorHex = opts.color || '#4E8DF5';
    var customDataUrl = opts.textureDataUrl || '';
    var mapTex = null;

    if (customDataUrl && textureLoader) {
      var loadCustom = function() {
        var tex = textureLoader.load(customDataUrl);
        tex.magFilter = ps1Enabled ? THREE.NearestFilter : THREE.LinearFilter;
        tex.minFilter = ps1Enabled ? THREE.NearestFilter : THREE.LinearMipmapLinearFilter;
        tex.encoding = THREE.sRGBEncoding;
        return tex;
      };
      mapTex = perfOptimizer ? perfOptimizer.getCachedTexture(customDataUrl, loadCustom) : loadCustom();
    } else {
      mapTex = createProceduralPbrTexture(preset, colorHex, perfOptimizer);
    }

    var roughness = typeof opts.roughness === 'number' ? opts.roughness : 0.62;
    var metalness = typeof opts.metalness === 'number' ? opts.metalness : 0.12;
    var opacity = typeof opts.opacity === 'number' ? opts.opacity : 1.0;

    if (preset === 'metal') { roughness = Math.min(roughness, 0.35); metalness = Math.max(metalness, 0.8); }
    else if (preset === 'glass') { roughness = 0.08; metalness = 0.15; opacity = Math.min(opacity, 0.48); }
    else if (preset === 'wood') { roughness = 0.78; metalness = 0.04; }
    else if (preset === 'stone') { roughness = 0.90; metalness = 0.05; }
    else if (preset === 'fabric') { roughness = 0.92; metalness = 0.0; }
    else if (preset === 'leather') { roughness = 0.62; metalness = 0.08; }

    var emissiveHex = opts.emissive || '#000000';
    var emissiveIntensity = typeof opts.emissiveIntensity === 'number' ? opts.emissiveIntensity : 0;
    if (preset === 'emissive' && emissiveIntensity <= 0) {
      emissiveHex = colorHex;
      emissiveIntensity = 1.6;
    }

    var mat = new THREE.MeshStandardMaterial({
      color: new THREE.Color(customDataUrl ? '#FFFFFF' : colorHex),
      map: mapTex || null,
      emissive: new THREE.Color(emissiveHex),
      emissiveIntensity: emissiveIntensity,
      roughness: roughness,
      metalness: metalness,
      transparent: opacity < 0.99,
      opacity: opacity,
      flatShading: !!ps1Enabled,
      side: opts.doubleSide ? THREE.DoubleSide : THREE.FrontSide
    });
    return mat;
  }

  function createPartMesh(part, fallbackTextureUrl, perfOptimizer, textureLoader, ps1Enabled) {
    var effectiveTex = part.textureDataUrl || fallbackTextureUrl || '';
    var mat = createMaterial({
      color: part.color,
      emissive: part.emissive,
      emissiveIntensity: part.emissiveIntensity,
      materialPreset: part.materialPreset,
      roughness: part.roughness,
      metalness: part.metalness,
      opacity: part.opacity,
      textureDataUrl: effectiveTex
    }, perfOptimizer, textureLoader, ps1Enabled);

    var geo = buildGeometry(part.primitive, perfOptimizer, false);
    var mesh = new THREE.Mesh(geo, mat);
    mesh.name = part.name || part.id;
    mesh.castShadow = (part.opacity === undefined || part.opacity > 0.7);
    mesh.receiveShadow = true;
    mesh.position.set(part.position.x, part.position.y, part.position.z);
    mesh.rotation.set(part.rotation.x, part.rotation.y, part.rotation.z);
    mesh.scale.set(part.scale.x, part.scale.y, part.scale.z);
    mesh.userData.partId = part.id;
    mesh.userData.rigRole = part.rigRole || 'NONE';
    mesh.userData.animType = part.animType || 'NONE';
    mesh.userData.basePos = { x: part.position.x, y: part.position.y, z: part.position.z };
    mesh.userData.baseRot = { x: part.rotation.x, y: part.rotation.y, z: part.rotation.z };
    mesh.userData.baseScale = { x: part.scale.x, y: part.scale.y, z: part.scale.z };
    return mesh;
  }

  function buildCompositeGroup(parts, fallbackTextureUrl, perfOptimizer, textureLoader, ps1Enabled) {
    var root = new THREE.Group();
    var meshById = new Map();
    var animatedNodes = [];

    (parts || []).forEach(function(p) {
      var mesh = createPartMesh(p, fallbackTextureUrl, perfOptimizer, textureLoader, ps1Enabled);
      meshById.set(p.id, mesh);
      if (p.animType && p.animType !== 'NONE') {
        animatedNodes.push(mesh);
      }
      root.add(mesh);
    });

    // Build parent-child skeletal/bone offsets softly when parentId exists
    (parts || []).forEach(function(p) {
      if (p.parentId && meshById.has(p.parentId) && meshById.has(p.id)) {
        var parentMesh = meshById.get(p.parentId);
        var childMesh = meshById.get(p.id);
        // Keep world-relative placement intact in editor/GLB without breaking positions
        childMesh.userData.linkedParentId = p.parentId;
      }
    });

    root.userData.animatedNodes = animatedNodes;
    return { group: root, meshById: meshById, animatedNodes: animatedNodes };
  }

  function animateCompositeGroup(group, timeSec, isMoving) {
    if (!group || !group.userData.animatedNodes) return;
    var nodes = group.userData.animatedNodes;
    for (var i = 0; i < nodes.length; i++) {
      var m = nodes[i];
      var anim = m.userData.animType;
      var role = m.userData.rigRole || 'NONE';
      var bp = m.userData.basePos;
      var br = m.userData.baseRot;
      var bs = m.userData.baseScale;
      if (!bp || !br || !bs) continue;

      if (anim === 'IDLE_BOB') {
        m.position.y = bp.y + Math.sin(timeSec * 2.4) * 0.045;
      } else if (anim === 'BREATHE') {
        var breath = 1.0 + Math.sin(timeSec * 2.1) * 0.03;
        m.scale.set(bs.x * breath, bs.y, bs.z * breath);
      } else if (anim === 'SPIN') {
        m.rotation.y = br.y + timeSec * 2.4;
      } else if (anim === 'WALK_SWING') {
        var swingAmp = isMoving ? 0.55 : 0.14;
        var phase = (role === 'ARM_R' || role === 'LEG_L') ? Math.PI : 0;
        m.rotation.x = br.x + Math.sin(timeSec * (isMoving ? 8.0 : 2.2) + phase) * swingAmp;
      } else if (anim === 'FLICKER' && m.material) {
        m.material.emissiveIntensity = Math.sin(timeSec * 16.0) > 0 ? 2.4 : 0.35;
      }
    }
  }

  function getEnvironmentPresetConfig(stylePreset) {
    switch (stylePreset) {
      case 'SUNSET_ADVENTURE':
        return { sky: '#FF9E6D', sun: '#FFD180', sunIntensity: 1.5, ambient: '#FFE0B2', ambientInt: 0.72, fog: true, fogDensity: 0.012 };
      case 'NEON_SCIFI':
        return { sky: '#0D1326', sun: '#00E5FF', sunIntensity: 1.15, ambient: '#2A3F73', ambientInt: 0.65, fog: true, fogDensity: 0.018 };
      case 'FANTASY_FOREST':
        return { sky: '#88D8B0', sun: '#FFF6D6', sunIntensity: 1.35, ambient: '#C8F7DC', ambientInt: 0.78, fog: true, fogDensity: 0.014 };
      case 'PS1_HORROR':
        return { sky: '#07090E', sun: '#9FB3D9', sunIntensity: 0.45, ambient: '#1D2436', ambientInt: 0.35, fog: true, fogDensity: 0.085 };
      case 'MINIMAL_OPEN':
        return { sky: '#DCE6F2', sun: '#FFFFFF', sunIntensity: 1.4, ambient: '#EDF2F7', ambientInt: 0.85, fog: false, fogDensity: 0.0 };
      case 'VIVID_DAY':
      default:
        return { sky: '#74B9FF', sun: '#FFF8E7', sunIntensity: 1.45, ambient: '#CFE4F7', ambientInt: 0.75, fog: false, fogDensity: 0.0 };
    }
  }

  global.MicroGraphics = {
    createProceduralPbrTexture: createProceduralPbrTexture,
    buildGeometry: buildGeometry,
    createMaterial: createMaterial,
    createPartMesh: createPartMesh,
    buildCompositeGroup: buildCompositeGroup,
    animateCompositeGroup: animateCompositeGroup,
    getEnvironmentPresetConfig: getEnvironmentPresetConfig
  };
})(window);
