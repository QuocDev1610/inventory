(function () {
  'use strict';

  var THREE_CDNS = [
    'https://cdnjs.cloudflare.com/ajax/libs/three.js/r128/three.min.js',
    'https://cdn.jsdelivr.net/npm/three@0.128.0/build/three.min.js',
    'https://unpkg.com/three@0.128.0/build/three.min.js'
  ];

  var MODEL_VIEWER_CDNS = [
    'https://ajax.googleapis.com/ajax/libs/model-viewer/3.5.0/model-viewer.min.js',
    'https://cdn.jsdelivr.net/npm/@google/model-viewer@3.5.0/dist/model-viewer.min.js'
  ];

  var threeLoadPromise = null;
  var modelViewerLoadPromise = null;

  function loadModelViewer() {
    if (window.customElements && window.customElements.get('model-viewer')) {
      return Promise.resolve();
    }
    if (modelViewerLoadPromise) return modelViewerLoadPromise;

    modelViewerLoadPromise = new Promise(function (resolve, reject) {
      var idx = 0;
      function tryNext() {
        if (window.customElements && window.customElements.get('model-viewer')) {
          resolve();
          return;
        }
        if (idx >= MODEL_VIEWER_CDNS.length) {
          modelViewerLoadPromise = null;
          reject(new Error('Không thể tải Google model-viewer.'));
          return;
        }
        var s = document.createElement('script');
        s.type = 'module';
        s.src = MODEL_VIEWER_CDNS[idx++];
        s.crossOrigin = 'anonymous';
        s.onload = function () {
          if (window.customElements && window.customElements.whenDefined) {
            window.customElements.whenDefined('model-viewer').then(resolve).catch(resolve);
          } else {
            resolve();
          }
        };
        s.onerror = function () { tryNext(); };
        document.head.appendChild(s);
      }
      tryNext();
    });
    return modelViewerLoadPromise;
  }

  function loadThreeJs() {
    if (window.THREE) return Promise.resolve(window.THREE);
    if (threeLoadPromise) return threeLoadPromise;

    threeLoadPromise = new Promise(function (resolve, reject) {
      var idx = 0;
      function tryNext() {
        if (window.THREE) {
          resolve(window.THREE);
          return;
        }
        if (idx >= THREE_CDNS.length) {
          threeLoadPromise = null;
          reject(new Error('Không thể tải thư viện đồ họa 3D WebGL.'));
          return;
        }
        var s = document.createElement('script');
        s.src = THREE_CDNS[idx++];
        s.async = true;
        s.crossOrigin = 'anonymous';
        s.onload = function () {
          if (window.THREE) resolve(window.THREE);
          else tryNext();
        };
        s.onerror = function () { tryNext(); };
        document.head.appendChild(s);
      }
      tryNext();
    });
    return threeLoadPromise;
  }

  function applySRGB(THREE, tex) {
    if (!tex) return tex;
    if (THREE.SRGBColorSpace) {
      tex.colorSpace = THREE.SRGBColorSpace;
    } else if (THREE.sRGBEncoding !== undefined) {
      tex.encoding = THREE.sRGBEncoding;
    }
    tex.anisotropy = 8;
    tex.needsUpdate = true;
    return tex;
  }

  function roundRectPath(ctx, x, y, w, h, r) {
    var rad = Math.min(r, w / 2, h / 2);
    ctx.beginPath();
    ctx.moveTo(x + rad, y);
    ctx.lineTo(x + w - rad, y);
    ctx.quadraticCurveTo(x + w, y, x + w, y + rad);
    ctx.lineTo(x + w, y + h - rad);
    ctx.quadraticCurveTo(x + w, y + h, x + w - rad, y + h);
    ctx.lineTo(x + rad, y + h);
    ctx.quadraticCurveTo(x, y + h, x, y + h - rad);
    ctx.lineTo(x, y + rad);
    ctx.quadraticCurveTo(x, y, x + rad, y);
    ctx.closePath();
  }

  function createRoundedRectShape(THREE, w, h, r) {
    var s = new THREE.Shape();
    var hw = w / 2;
    var hh = h / 2;
    var rad = Math.min(r, hw, hh);
    s.moveTo(-hw + rad, -hh);
    s.lineTo(hw - rad, -hh);
    s.quadraticCurveTo(hw, -hh, hw, -hh + rad);
    s.lineTo(hw, hh - rad);
    s.quadraticCurveTo(hw, hh, hw - rad, hh);
    s.lineTo(-hw + rad, hh);
    s.quadraticCurveTo(-hw, hh, -hw, hh - rad);
    s.lineTo(-hw, -hh + rad);
    s.quadraticCurveTo(-hw, -hh, -hw + rad, -hh);
    return s;
  }

  function createAppleLogoShape(THREE, scale) {
    var s = scale || 0.004;
    var shape = new THREE.Shape();
    shape.moveTo(0 * s, 14 * s);
    shape.bezierCurveTo(11 * s, 24 * s, 30 * s, 21 * s, 33 * s, 4 * s);
    shape.bezierCurveTo(22 * s, 0 * s, 21 * s, -16 * s, 33 * s, -22 * s);
    shape.bezierCurveTo(29 * s, -34 * s, 21 * s, -44 * s, 12 * s, -44 * s);
    shape.bezierCurveTo(6 * s, -44 * s, 4 * s, -40 * s, 0 * s, -40 * s);
    shape.bezierCurveTo(-4 * s, -40 * s, -6 * s, -44 * s, -12 * s, -44 * s);
    shape.bezierCurveTo(-22 * s, -44 * s, -33 * s, -28 * s, -33 * s, -8 * s);
    shape.bezierCurveTo(-33 * s, 12 * s, -20 * s, 24 * s, -8 * s, 21 * s);
    shape.bezierCurveTo(-3 * s, 20 * s, -1 * s, 17 * s, 0 * s, 14 * s);

    var leaf = new THREE.Shape();
    leaf.moveTo(1 * s, 22 * s);
    leaf.bezierCurveTo(2 * s, 33 * s, 12 * s, 41 * s, 20 * s, 40 * s);
    leaf.bezierCurveTo(20 * s, 30 * s, 11 * s, 21 * s, 1 * s, 22 * s);
    return [shape, leaf];
  }

  function buildMirrorAppleLogoMesh(THREE, scale, isDarkBody) {
    var shapes = createAppleLogoShape(THREE, scale);
    var group = new THREE.Group();
    var mat = new THREE.MeshStandardMaterial({
      color: isDarkBody ? 0x5c6270 : 0xffffff,
      metalness: 0.98,
      roughness: 0.06,
      envMapIntensity: 1.8
    });
    shapes.forEach(function (sh) {
      var geo = new THREE.ShapeGeometry(sh, 18);
      group.add(new THREE.Mesh(geo, mat));
    });
    return group;
  }

  function detectDeviceConfig(meta) {
    var name = String((meta && meta.name) || '').toLowerCase();
    var code = String((meta && meta.code) || '').toUpperCase();
    var cat = String((meta && meta.category) || '').toLowerCase();
    var colorHex = (meta && meta.colorHex) || '';

    var type = 'iphone';
    if (name.indexOf('macbook') >= 0 || code.indexOf('MB') === 0 || cat.indexOf('macbook') >= 0) {
      type = 'macbook';
    } else if (name.indexOf('ipad') >= 0 || code.indexOf('IPAD') === 0 || cat.indexOf('ipad') >= 0) {
      type = 'ipad';
    }

    var is17Pro = name.indexOf('17 pro') >= 0 || name.indexOf('18 pro') >= 0 || code.indexOf('IP17P') === 0 || code.indexOf('IP18P') === 0;
    var is16OrNewer = is17Pro || name.indexOf('iphone 16') >= 0 || name.indexOf('iphone 17') >= 0 || name.indexOf('iphone 18') >= 0;
    var isDualCam = type === 'iphone' && !is17Pro && name.indexOf('pro') < 0 && code.indexOf('PM') < 0 && code.indexOf('16P') < 0 && code.indexOf('17P') < 0;
    var isSingleCam = type === 'iphone' && (name.indexOf('iphone 8') >= 0 || name.indexOf('17 air') >= 0 || code.indexOf('IP08') === 0);

    var bodyHex = '#cbb59c';
    var railHex = '#b99f80';
    var theme = 'desert';

    if (colorHex && /^#[0-9a-fA-F]{6}$/.test(colorHex)) {
      bodyHex = colorHex;
      railHex = colorHex;
      var r = parseInt(colorHex.slice(1, 3), 16);
      var g = parseInt(colorHex.slice(3, 5), 16);
      var b = parseInt(colorHex.slice(5, 7), 16);
      theme = (r + g + b) / 3 < 95 ? 'obsidian' : ((b > r + 25) ? 'blue' : 'custom');
    } else if (name.indexOf('đen') >= 0 || name.indexOf('black') >= 0 || name.indexOf('đêm') >= 0 || name.indexOf('space') >= 0) {
      bodyHex = type === 'macbook' ? '#1c1f26' : '#23262e';
      railHex = '#2e323c';
      theme = 'obsidian';
    } else if (name.indexOf('bạc') >= 0 || name.indexOf('silver') >= 0 || name.indexOf('trắng') >= 0 || name.indexOf('ánh sao') >= 0) {
      bodyHex = '#dfe2e7';
      railHex = '#cdd2da';
      theme = 'silver';
    } else if (name.indexOf('sa mạc') >= 0 || name.indexOf('gold') >= 0 || name.indexOf('vàng') >= 0) {
      bodyHex = '#cbb59c';
      railHex = '#b79c7d';
      theme = 'desert';
    } else if (name.indexOf('tự nhiên') >= 0) {
      bodyHex = '#bab4a8';
      railHex = '#a8a296';
      theme = 'natural';
    } else if (name.indexOf('xanh') >= 0 || name.indexOf('lưu ly') >= 0 || name.indexOf('blue') >= 0) {
      bodyHex = '#5675e0';
      railHex = '#4863c7';
      theme = 'blue';
    } else if (name.indexOf('hồng') >= 0 || name.indexOf('pink') >= 0) {
      bodyHex = '#f2c1d2';
      railHex = '#df9fb6';
      theme = 'pink';
    } else if (name.indexOf('tím') >= 0 || name.indexOf('purple') >= 0) {
      bodyHex = '#9e8ec7';
      railHex = '#8574b0';
      theme = 'purple';
    }

    return {
      type: type,
      name: (meta && meta.name) || 'Apple VN/A',
      bodyHex: bodyHex,
      railHex: railHex,
      theme: theme,
      is17Pro: is17Pro,
      is16OrNewer: is16OrNewer,
      isDualCam: isDualCam,
      isSingleCam: isSingleCam
    };
  }

  // Photorealistic Equirectangular Studio HDRI Map (Crisp Apple Softboxes + Champagne Kicker)
  function createStudioEquirectEnv(THREE, renderer) {
    if (!THREE.PMREMGenerator) return null;
    var canvas = document.createElement('canvas');
    canvas.width = 1024;
    canvas.height = 512;
    var ctx = canvas.getContext('2d');

    // Deep studio obsidian dome
    var bg = ctx.createLinearGradient(0, 0, 0, 512);
    bg.addColorStop(0, '#1e212a');
    bg.addColorStop(0.42, '#0e1016');
    bg.addColorStop(0.55, '#090b10');
    bg.addColorStop(1, '#161820');
    ctx.fillStyle = bg;
    ctx.fillRect(0, 0, 1024, 512);

    // Overhead warm champagne hero softbox
    var overhead = ctx.createRadialGradient(512, 72, 18, 512, 72, 260);
    overhead.addColorStop(0, '#fff7df');
    overhead.addColorStop(0.32, '#f7dd9c');
    overhead.addColorStop(0.62, 'rgba(229, 193, 88, 0.32)');
    overhead.addColorStop(1, 'rgba(0,0,0,0)');
    ctx.fillStyle = overhead;
    ctx.fillRect(0, 0, 1024, 300);

    // Left vertical crisp white studio strip light (gives gleaming metallic edge rails!)
    var leftStrip = ctx.createLinearGradient(120, 90, 220, 90);
    leftStrip.addColorStop(0, 'rgba(210, 228, 255, 0)');
    leftStrip.addColorStop(0.5, 'rgba(240, 246, 255, 0.95)');
    leftStrip.addColorStop(1, 'rgba(210, 228, 255, 0)');
    ctx.fillStyle = leftStrip;
    ctx.fillRect(120, 80, 100, 310);

    // Right vertical champagne-gold rim strip light
    var rightStrip = ctx.createLinearGradient(790, 90, 910, 90);
    rightStrip.addColorStop(0, 'rgba(245, 213, 118, 0)');
    rightStrip.addColorStop(0.5, 'rgba(255, 236, 178, 0.96)');
    rightStrip.addColorStop(1, 'rgba(245, 213, 118, 0)');
    ctx.fillStyle = rightStrip;
    ctx.fillRect(790, 80, 120, 310);

    // Front soft bounce horizontal bar (makes glass screens & bevels catch clean speculars)
    var frontBar = ctx.createLinearGradient(340, 165, 340, 245);
    frontBar.addColorStop(0, 'rgba(255,255,255,0)');
    frontBar.addColorStop(0.5, 'rgba(235, 240, 250, 0.58)');
    frontBar.addColorStop(1, 'rgba(255,255,255,0)');
    ctx.fillStyle = frontBar;
    ctx.fillRect(310, 165, 400, 80);

    // Secondary specular catchlight dot
    var dot = ctx.createRadialGradient(670, 145, 4, 670, 145, 58);
    dot.addColorStop(0, '#ffffff');
    dot.addColorStop(0.4, 'rgba(255, 243, 214, 0.55)');
    dot.addColorStop(1, 'rgba(0,0,0,0)');
    ctx.fillStyle = dot;
    ctx.fillRect(600, 85, 140, 120);

    var eqTex = new THREE.CanvasTexture(canvas);
    eqTex.mapping = THREE.EquirectangularReflectionMapping;
    applySRGB(THREE, eqTex);

    var pmrem = new THREE.PMREMGenerator(renderer);
    pmrem.compileEquirectangularShader();
    var envRT = pmrem.fromEquirectangular(eqTex);
    eqTex.dispose();
    pmrem.dispose();
    return envRT.texture;
  }

  // Microscopic CNC Brushed Titanium Bump & Roughness Map
  function createBrushedMetalMap(THREE) {
    var canvas = document.createElement('canvas');
    canvas.width = 512;
    canvas.height = 512;
    var ctx = canvas.getContext('2d');
    ctx.fillStyle = '#808080';
    ctx.fillRect(0, 0, 512, 512);
    for (var y = 0; y < 512; y++) {
      var v = 116 + Math.floor((Math.sin(y * 1.9) * 0.5 + 0.5) * 18) + Math.floor(Math.random() * 14);
      ctx.fillStyle = 'rgb(' + v + ',' + v + ',' + v + ')';
      ctx.fillRect(0, y, 512, 1);
    }
    var tex = new THREE.CanvasTexture(canvas);
    tex.wrapS = THREE.RepeatWrapping;
    tex.wrapT = THREE.RepeatWrapping;
    tex.repeat.set(2, 2);
    return tex;
  }

  // Fine Satin Sandblasted Glass Micro-Grain Bump Map
  function createFrostedGlassBump(THREE) {
    var canvas = document.createElement('canvas');
    canvas.width = 256;
    canvas.height = 256;
    var ctx = canvas.getContext('2d');
    var imgData = ctx.createImageData(256, 256);
    var d = imgData.data;
    for (var i = 0; i < d.length; i += 4) {
      var n = 120 + Math.floor(Math.random() * 18);
      d[i] = n; d[i + 1] = n; d[i + 2] = n; d[i + 3] = 255;
    }
    ctx.putImageData(imgData, 0, 0);
    var tex = new THREE.CanvasTexture(canvas);
    tex.wrapS = THREE.RepeatWrapping;
    tex.wrapT = THREE.RepeatWrapping;
    tex.repeat.set(4, 8);
    return tex;
  }

  // Ultra-High-Resolution Retina OLED Screen Texture (iPhone / MacBook / iPad)
  function createRetinaScreenTexture(THREE, cfg) {
    var canvas = document.createElement('canvas');
    var isWide = cfg.type === 'macbook' || cfg.type === 'ipad';
    canvas.width = isWide ? 1440 : 768;
    canvas.height = isWide ? 940 : 1640;
    var ctx = canvas.getContext('2d');
    var w = canvas.width;
    var h = canvas.height;

    ctx.fillStyle = '#020306';
    ctx.fillRect(0, 0, w, h);

    if (cfg.type === 'macbook') {
      // Sculpted Space Black MacBook Pro M4 Ribbon Curves
      var bgGrad = ctx.createRadialGradient(w * 0.52, h * 0.45, 40, w * 0.5, h * 0.5, w * 0.72);
      bgGrad.addColorStop(0, '#161922');
      bgGrad.addColorStop(0.65, '#07080d');
      bgGrad.addColorStop(1, '#020305');
      ctx.fillStyle = bgGrad;
      ctx.fillRect(0, 0, w, h);

      var curves = [
        { lw: 148, alpha: 0.9, c0: '#0a0c12', c1: '#494f5e', c2: '#98a1b5', c3: '#181c26' },
        { lw: 72, alpha: 0.75, c0: '#10131c', c1: '#7e879c', c2: '#e2e8f0', c3: '#1f2430' },
        { lw: 18, alpha: 0.55, c0: 'rgba(255,255,255,0.1)', c1: 'rgba(255,255,255,0.65)', c2: 'rgba(255,255,255,0.2)', c3: 'rgba(255,255,255,0.05)' }
      ];
      curves.forEach(function (cv) {
        var g = ctx.createLinearGradient(w * 0.1, h * 0.12, w * 0.92, h * 0.88);
        g.addColorStop(0, cv.c0);
        g.addColorStop(0.36, cv.c1);
        g.addColorStop(0.58, cv.c2);
        g.addColorStop(1, cv.c3);
        ctx.save();
        ctx.strokeStyle = g;
        ctx.lineWidth = cv.lw;
        ctx.lineCap = 'round';
        ctx.lineJoin = 'round';
        ctx.beginPath();
        ctx.moveTo(w * 0.11, h * 0.88);
        ctx.lineTo(w * 0.11, h * 0.27);
        ctx.bezierCurveTo(w * 0.11, h * 0.1, w * 0.58, h * 0.1, w * 0.58, h * 0.34);
        ctx.bezierCurveTo(w * 0.58, h * 0.56, w * 0.24, h * 0.44, w * 0.24, h * 0.69);
        ctx.bezierCurveTo(w * 0.24, h * 0.88, w * 0.86, h * 0.88, w * 0.86, h * 0.55);
        ctx.lineTo(w * 0.86, h * 0.14);
        ctx.stroke();
        ctx.restore();
      });

      // macOS Menu Bar + Hardware Notch
      ctx.fillStyle = 'rgba(8, 10, 15, 0.72)';
      ctx.fillRect(0, 0, w, 34);
      ctx.fillStyle = '#000000';
      roundRectPath(ctx, w * 0.435, -10, w * 0.13, 48, 12);
      ctx.fill();
      ctx.fillStyle = '#1e293b';
      ctx.beginPath(); ctx.arc(w * 0.5, 17, 5, 0, Math.PI * 2); ctx.fill();
      ctx.fillStyle = '#e2e8f0';
      ctx.font = '600 15px Inter, system-ui, sans-serif';
      ctx.fillText('Finder   File   Edit   View   Window   Help', 26, 22);
      ctx.textAlign = 'right';
      ctx.fillText('100%   Thu 13 Dec   09:41', w - 26, 22);
      ctx.textAlign = 'left';

      // Frosted macOS Dock
      var dw = w * 0.52;
      var dx = (w - dw) / 2;
      ctx.fillStyle = 'rgba(255, 255, 255, 0.13)';
      roundRectPath(ctx, dx, h - 72, dw, 54, 18);
      ctx.fill();
      ctx.strokeStyle = 'rgba(255,255,255,0.22)';
      ctx.lineWidth = 1.5;
      ctx.stroke();

      var icons = ['#38bdf8', '#22c55e', '#f59e0b', '#ef4444', '#6366f1', '#ec4899', '#14b8a6', '#f97316', '#3b82f6', '#e2e8f0', '#a855f7'];
      for (var ic = 0; ic < icons.length; ic++) {
        var ix = dx + 22 + ic * ((dw - 44) / icons.length);
        var ig = ctx.createLinearGradient(ix, h - 62, ix, h - 26);
        ig.addColorStop(0, icons[ic]);
        ig.addColorStop(1, '#0f172a');
        ctx.fillStyle = ig;
        roundRectPath(ctx, ix, h - 62, 34, 34, 9);
        ctx.fill();
      }
    } else if (cfg.type === 'ipad') {
      // Tandem OLED Sculpted Gold & Titanium Silk Waves
      var g1 = ctx.createRadialGradient(w * 0.35, h * 0.44, 30, w * 0.48, h * 0.5, w * 0.68);
      g1.addColorStop(0, 'rgba(250, 224, 150, 0.9)');
      g1.addColorStop(0.28, 'rgba(196, 146, 68, 0.45)');
      g1.addColorStop(0.6, 'rgba(56, 189, 248, 0.25)');
      g1.addColorStop(1, 'rgba(2, 3, 6, 0)');
      ctx.fillStyle = g1;
      ctx.fillRect(0, 0, w, h);

      ctx.save();
      var wGrad = ctx.createLinearGradient(0, h * 0.7, w, h * 0.2);
      wGrad.addColorStop(0, '#090b10');
      wGrad.addColorStop(0.32, '#f5d576');
      wGrad.addColorStop(0.55, '#fff7db');
      wGrad.addColorStop(0.78, '#38bdf8');
      wGrad.addColorStop(1, '#080b12');
      ctx.strokeStyle = wGrad;
      ctx.lineWidth = 110;
      ctx.lineCap = 'round';
      ctx.beginPath();
      ctx.moveTo(-60, h * 0.76);
      ctx.bezierCurveTo(w * 0.28, h * 0.14, w * 0.68, h * 0.92, w + 60, h * 0.22);
      ctx.stroke();

      ctx.strokeStyle = 'rgba(255, 250, 232, 0.65)';
      ctx.lineWidth = 22;
      ctx.stroke();
      ctx.restore();
    } else {
      // Flagship iPhone Pro Sculpted Desert-Gold / Silver / Ultramarine OLED Wallpaper
      var p1 = cfg.theme === 'blue' ? '#60a5fa' : (cfg.theme === 'pink' ? '#f472b6' : (cfg.theme === 'silver' ? '#e2e8f0' : '#f2c48d'));
      var p2 = cfg.theme === 'blue' ? '#1d4ed8' : (cfg.theme === 'pink' ? '#be185d' : (cfg.theme === 'silver' ? '#475569' : '#8c4318'));
      var p3 = cfg.theme === 'blue' ? '#1e1b4b' : (cfg.theme === 'pink' ? '#4a044e' : (cfg.theme === 'silver' ? '#0f172a' : '#2b1206'));

      var baseG = ctx.createRadialGradient(w * 0.45, h * 0.48, 30, w * 0.5, h * 0.52, h * 0.62);
      baseG.addColorStop(0, p2);
      baseG.addColorStop(0.45, p3);
      baseG.addColorStop(1, '#020306');
      ctx.fillStyle = baseG;
      ctx.fillRect(0, 0, w, h);

      // Sculpted overlapping metallic spheres (signature iPhone 16 Pro / 17 Pro aesthetic)
      function drawSphereGlow(cx, cy, rad, colA, colB) {
        ctx.save();
        var sg = ctx.createRadialGradient(cx - rad * 0.25, cy - rad * 0.25, rad * 0.08, cx, cy, rad);
        sg.addColorStop(0, colA);
        sg.addColorStop(0.52, colB);
        sg.addColorStop(0.92, '#06070a');
        sg.addColorStop(1, 'rgba(0,0,0,0)');
        ctx.fillStyle = sg;
        ctx.beginPath(); ctx.arc(cx, cy, rad, 0, Math.PI * 2); ctx.fill();

        // Crisp illuminated rim arc
        ctx.strokeStyle = colA;
        ctx.lineWidth = 7;
        ctx.globalAlpha = 0.82;
        ctx.beginPath(); ctx.arc(cx, cy, rad * 0.96, -Math.PI * 0.85, Math.PI * 0.35); ctx.stroke();
        ctx.restore();
      }
      drawSphereGlow(w * 0.22, h * 0.36, w * 0.54, p1, p2);
      drawSphereGlow(w * 0.86, h * 0.68, w * 0.52, '#ffffff', p2);
      drawSphereGlow(w * 0.54, h * 0.54, w * 0.38, p1, '#12151e');

      // Status bar icons
      ctx.fillStyle = 'rgba(255,255,255,0.92)';
      ctx.font = '600 26px Inter, system-ui, sans-serif';
      ctx.fillText('5G', w - 148, 66);
      roundRectPath(ctx, w - 92, 46, 46, 22, 6);
      ctx.strokeStyle = 'rgba(255,255,255,0.85)';
      ctx.lineWidth = 2.5;
      ctx.stroke();
      ctx.fillStyle = '#ffffff';
      roundRectPath(ctx, w - 88, 50, 36, 14, 3);
      ctx.fill();

      // Dynamic Island with visible optic dot
      ctx.fillStyle = '#000000';
      var diW = w * 0.31;
      var diH = 52;
      var diX = (w - diW) / 2;
      roundRectPath(ctx, diX, 34, diW, diH, 26);
      ctx.fill();
      ctx.fillStyle = '#172554';
      ctx.beginPath(); ctx.arc(diX + diW - 32, 60, 10, 0, Math.PI * 2); ctx.fill();
      ctx.fillStyle = '#60a5fa';
      ctx.beginPath(); ctx.arc(diX + diW - 35, 57, 3, 0, Math.PI * 2); ctx.fill();

      // Crisp iOS 18 Lock Screen Date & Time
      ctx.fillStyle = 'rgba(255,255,255,0.86)';
      ctx.font = '500 32px Inter, system-ui, sans-serif';
      ctx.textAlign = 'center';
      ctx.fillText('Thứ Sáu, 13 Tháng 12', w / 2, 175);
      ctx.fillStyle = 'rgba(255,255,255,0.96)';
      ctx.font = '700 162px Inter, system-ui, sans-serif';
      ctx.fillText('09:41', w / 2, 336);

      // Lock Screen bottom glass quick buttons (Flashlight & Camera)
      ctx.fillStyle = 'rgba(255,255,255,0.16)';
      ctx.beginPath(); ctx.arc(130, h - 148, 44, 0, Math.PI * 2); ctx.fill();
      ctx.beginPath(); ctx.arc(w - 130, h - 148, 44, 0, Math.PI * 2); ctx.fill();
      ctx.strokeStyle = 'rgba(255,255,255,0.28)';
      ctx.lineWidth = 2;
      ctx.beginPath(); ctx.arc(130, h - 148, 44, 0, Math.PI * 2); ctx.stroke();
      ctx.beginPath(); ctx.arc(w - 130, h - 148, 44, 0, Math.PI * 2); ctx.stroke();

      // Home indicator
      ctx.fillStyle = 'rgba(255,255,255,0.85)';
      roundRectPath(ctx, w * 0.31, h - 38, w * 0.38, 10, 5);
      ctx.fill();
    }

    var tex = new THREE.CanvasTexture(canvas);
    return applySRGB(THREE, tex);
  }

  // High-Res 2048px Backlit Magic Keyboard Texture with Crisp Key Legends & Touch ID Ring
  function createDetailedKeyboardTexture(THREE, isDarkBody) {
    var canvas = document.createElement('canvas');
    canvas.width = 1536;
    canvas.height = 960;
    var ctx = canvas.getContext('2d');

    ctx.fillStyle = isDarkBody ? '#1c1f26' : '#d5d8de';
    ctx.fillRect(0, 0, 1536, 960);

    // Subtle brushed deck sheen
    var sg = ctx.createLinearGradient(0, 0, 1536, 960);
    sg.addColorStop(0, 'rgba(255,255,255,0.06)');
    sg.addColorStop(0.5, 'rgba(255,255,255,0)');
    sg.addColorStop(1, 'rgba(0,0,0,0.12)');
    ctx.fillStyle = sg;
    ctx.fillRect(0, 0, 1536, 960);

    // Deep jet-black anodized recessed keyboard well
    ctx.fillStyle = '#080a0e';
    roundRectPath(ctx, 174, 58, 1188, 470, 18);
    ctx.fill();
    ctx.strokeStyle = 'rgba(255,255,255,0.08)';
    ctx.lineWidth = 2;
    ctx.stroke();

    var rows = [
      ['esc', 'F1', 'F2', 'F3', 'F4', 'F5', 'F6', 'F7', 'F8', 'F9', 'F10', 'F11', 'F12', '○'],
      ['~', '1', '2', '3', '4', '5', '6', '7', '8', '9', '0', '-', '=', '⌫'],
      ['⇥', 'Q', 'W', 'E', 'R', 'T', 'Y', 'U', 'I', 'O', 'P', '[', ']', '\\'],
      ['⇪', 'A', 'S', 'D', 'F', 'G', 'H', 'J', 'K', 'L', ';', "'", '⏎'],
      ['⇧', 'Z', 'X', 'C', 'V', 'B', 'N', 'M', ',', '.', '/', '⇧'],
      ['fn', '⌃', '⌥', '⌘', '', '⌘', '⌥', '◀', '▲▼', '▶']
    ];
    var y = 76;
    ctx.textAlign = 'center';
    ctx.textBaseline = 'middle';

    for (var r = 0; r < rows.length; r++) {
      var keys = rows[r];
      var rowH = r === 0 ? 52 : 66;
      var gap = 10;
      var innerW = 1148;
      var weights = keys.map(function (k) {
        if (k === '') return 5.2;
        if (k === '⌫' || k === '⇥' || k === '⇪' || k === '⏎') return 1.55;
        if (k === '⇧') return 2.1;
        if (k === '⌘') return 1.3;
        return 1;
      });
      var sumW = weights.reduce(function (a, b) { return a + b; }, 0);
      var unitW = (innerW - gap * (keys.length - 1)) / sumW;
      var x = 194;

      for (var c = 0; c < keys.length; c++) {
        var kw = unitW * weights[c];
        ctx.fillStyle = '#14171f';
        roundRectPath(ctx, x, y, kw, rowH, 8);
        ctx.fill();
        ctx.strokeStyle = 'rgba(255,255,255,0.12)';
        ctx.lineWidth = 1.2;
        ctx.stroke();

        // Crisp backlit white key legend
        if (keys[c] === '○') {
          ctx.strokeStyle = 'rgba(255,255,255,0.45)';
          ctx.lineWidth = 2;
          ctx.beginPath(); ctx.arc(x + kw / 2, y + rowH / 2, 16, 0, Math.PI * 2); ctx.stroke();
        } else if (keys[c]) {
          ctx.fillStyle = 'rgba(255,255,255,0.72)';
          ctx.font = (keys[c].length > 1 ? '500 15px' : '600 18px') + ' Inter, system-ui, sans-serif';
          ctx.fillText(keys[c], x + kw / 2, y + rowH / 2);
        }
        x += kw + gap;
      }
      y += rowH + 10;
    }

    // Precision Left & Right Laser-Drilled Speaker Grilles
    ctx.fillStyle = 'rgba(0, 0, 0, 0.58)';
    for (var sy = 76; sy < 516; sy += 11) {
      for (var sx = 58; sx < 146; sx += 11) {
        ctx.beginPath(); ctx.arc(sx, sy, 2.2, 0, Math.PI * 2); ctx.fill();
        ctx.beginPath(); ctx.arc(1536 - sx, sy, 2.2, 0, Math.PI * 2); ctx.fill();
      }
    }

    // Force Touch Glass Trackpad
    ctx.fillStyle = isDarkBody ? '#171a22' : '#c9cdd4';
    roundRectPath(ctx, 488, 560, 560, 356, 18);
    ctx.fill();
    ctx.strokeStyle = isDarkBody ? 'rgba(255,255,255,0.12)' : 'rgba(0,0,0,0.18)';
    ctx.lineWidth = 2;
    ctx.stroke();

    var tex = new THREE.CanvasTexture(canvas);
    return applySRGB(THREE, tex);
  }

  function buildTitaniumPlinth(THREE, brushedMap) {
    var group = new THREE.Group();

    // Sculpted Chamfered Brushed Dark Titanium Pedestal
    var shape = createRoundedRectShape(THREE, 3.15, 2.42, 0.25);
    var extrude = new THREE.ExtrudeGeometry(shape, {
      depth: 0.36,
      bevelEnabled: true,
      bevelThickness: 0.052,
      bevelSize: 0.052,
      bevelSegments: 6,
      curveSegments: 22
    });
    extrude.center();

    var titaniumMat = new THREE.MeshStandardMaterial({
      color: 0x262932,
      metalness: 0.9,
      roughness: 0.28,
      bumpMap: brushedMap,
      bumpScale: 0.005,
      envMapIntensity: 1.35
    });
    var plinthMesh = new THREE.Mesh(extrude, titaniumMat);
    plinthMesh.rotation.x = Math.PI / 2;
    group.add(plinthMesh);

    // Gleaming Machined Champagne Gold Bevel Rim
    var rimShape = createRoundedRectShape(THREE, 3.17, 2.44, 0.25);
    var hole = createRoundedRectShape(THREE, 3.09, 2.36, 0.22);
    rimShape.holes.push(hole);
    var rimGeo = new THREE.ExtrudeGeometry(rimShape, {
      depth: 0.016,
      bevelEnabled: false,
      curveSegments: 22
    });
    rimGeo.center();
    var goldMat = new THREE.MeshStandardMaterial({
      color: 0xf1d074,
      metalness: 0.98,
      roughness: 0.14,
      emissive: 0x453209,
      emissiveIntensity: 0.32,
      envMapIntensity: 1.65
    });
    var rimMesh = new THREE.Mesh(rimGeo, goldMat);
    rimMesh.rotation.x = Math.PI / 2;
    rimMesh.position.y = 0.228;
    group.add(rimMesh);

    // Realistic Soft Grounded Contact Shadow
    var shCanvas = document.createElement('canvas');
    shCanvas.width = 256;
    shCanvas.height = 256;
    var sctx = shCanvas.getContext('2d');
    var sg = sctx.createRadialGradient(128, 128, 10, 128, 128, 120);
    sg.addColorStop(0, 'rgba(0,0,0,0.86)');
    sg.addColorStop(0.5, 'rgba(0,0,0,0.4)');
    sg.addColorStop(1, 'rgba(0,0,0,0)');
    sctx.fillStyle = sg;
    sctx.fillRect(0, 0, 256, 256);
    var shTex = new THREE.CanvasTexture(shCanvas);
    var shMesh = new THREE.Mesh(
      new THREE.PlaneGeometry(2.35, 1.8),
      new THREE.MeshBasicMaterial({ map: shTex, transparent: true, depthWrite: false })
    );
    shMesh.rotation.x = -Math.PI / 2;
    shMesh.position.y = 0.238;
    group.add(shMesh);

    group.position.y = -1.32;
    return group;
  }

  // Multi-Element 7-Part Sapphire Pro Optical Camera Lens
  function buildProCameraLens(THREE, radius, railHex) {
    var lg = new THREE.Group();

    // 1. Machined Titanium Outer Ring
    var ringMat = new THREE.MeshStandardMaterial({
      color: new THREE.Color(railHex),
      metalness: 0.96,
      roughness: 0.15,
      envMapIntensity: 1.7
    });
    var outerRing = new THREE.Mesh(new THREE.CylinderGeometry(radius, radius * 1.05, 0.062, 36), ringMat);
    outerRing.rotation.x = Math.PI / 2;
    lg.add(outerRing);

    // 2. Dark Anodized Inner Bevel Ring
    var innerRing = new THREE.Mesh(
      new THREE.CylinderGeometry(radius * 0.87, radius * 0.9, 0.066, 32),
      new THREE.MeshStandardMaterial({ color: 0x111318, metalness: 0.85, roughness: 0.22 })
    );
    innerRing.rotation.x = Math.PI / 2;
    lg.add(innerRing);

    // 3. Deep Optical Barrel Cavity
    var cavity = new THREE.Mesh(
      new THREE.CylinderGeometry(radius * 0.72, radius * 0.72, 0.068, 28),
      new THREE.MeshStandardMaterial({ color: 0x03050a, metalness: 0.3, roughness: 0.12 })
    );
    cavity.rotation.x = Math.PI / 2;
    lg.add(cavity);

    // 4. Curved Multi-Coated Blue-Violet Optical Dome
    var opticDome = new THREE.Mesh(
      new THREE.SphereGeometry(radius * 0.56, 24, 16, 0, Math.PI * 2, 0, Math.PI * 0.45),
      new THREE.MeshPhysicalMaterial({
        color: 0x172554,
        metalness: 0.75,
        roughness: 0.04,
        clearcoat: 1.0,
        clearcoatRoughness: 0.02,
        envMapIntensity: 2.0
      })
    );
    opticDome.rotation.x = -Math.PI / 2;
    opticDome.position.z = -0.012;
    lg.add(opticDome);

    // 5. Center Dark Aperture Pupil
    var pupil = new THREE.Mesh(
      new THREE.CylinderGeometry(radius * 0.24, radius * 0.24, 0.072, 20),
      new THREE.MeshStandardMaterial({ color: 0x010204, metalness: 0.9, roughness: 0.05 })
    );
    pupil.rotation.x = Math.PI / 2;
    lg.add(pupil);

    // 6. Protective Sapphire Crystal Cover Glass
    var coverGlass = new THREE.Mesh(
      new THREE.CylinderGeometry(radius * 0.85, radius * 0.85, 0.008, 32),
      new THREE.MeshPhysicalMaterial({
        color: 0xdbeafe,
        metalness: 0.1,
        roughness: 0.02,
        transparent: true,
        opacity: 0.22,
        clearcoat: 1.0,
        clearcoatRoughness: 0.02,
        envMapIntensity: 2.2
      })
    );
    coverGlass.rotation.x = Math.PI / 2;
    coverGlass.position.z = -0.036;
    lg.add(coverGlass);

    return lg;
  }

  function buildIPhoneModel(THREE, cfg, brushedMap, frostedBump) {
    var group = new THREE.Group();
    var w = 1.18;
    var h = 2.44;
    var d = 0.132;

    // 1. Brushed Grade-5 Titanium Perimeter Frame
    var frameShape = createRoundedRectShape(THREE, w, h, 0.215);
    var frameGeo = new THREE.ExtrudeGeometry(frameShape, {
      depth: d,
      bevelEnabled: true,
      bevelThickness: 0.024,
      bevelSize: 0.02,
      bevelSegments: 6,
      curveSegments: 28
    });
    frameGeo.center();

    var railMat = new THREE.MeshStandardMaterial({
      color: new THREE.Color(cfg.railHex),
      metalness: 0.92,
      roughness: 0.24,
      bumpMap: brushedMap,
      bumpScale: 0.003,
      envMapIntensity: 1.55
    });
    group.add(new THREE.Mesh(frameGeo, railMat));

    // Antenna bands (4 subtle matte polymer breaks on left/right rails)
    var antMat = new THREE.MeshStandardMaterial({ color: 0x3b3f4a, roughness: 0.65, metalness: 0.15 });
    [-0.92, 0.92].forEach(function (ay) {
      [-w / 2 - 0.017, w / 2 + 0.017].forEach(function (ax) {
        var band = new THREE.Mesh(new THREE.BoxGeometry(0.012, 0.032, d * 0.92), antMat);
        band.position.set(ax, ay, 0);
        group.add(band);
      });
    });

    // 2. Pitch-Black Ceramic Shield Front Glass Bezel + Luminous Retina Display
    var bezelShape = createRoundedRectShape(THREE, w - 0.03, h - 0.03, 0.2);
    var bezelGeo = new THREE.ShapeGeometry(bezelShape, 24);
    var bezelMat = new THREE.MeshPhysicalMaterial({
      color: 0x030407,
      metalness: 0.1,
      roughness: 0.04,
      clearcoat: 1.0,
      clearcoatRoughness: 0.02,
      envMapIntensity: 1.6
    });
    var bezelMesh = new THREE.Mesh(bezelGeo, bezelMat);
    bezelMesh.position.z = d / 2 + 0.0245;
    group.add(bezelMesh);

    var screenW = w - 0.088;
    var screenH = h - 0.088;
    var screenShape = createRoundedRectShape(THREE, screenW, screenH, 0.17);
    var screenGeo = new THREE.ShapeGeometry(screenShape, 24);
    var pos = screenGeo.attributes.position;
    var uvs = new Float32Array(pos.count * 2);
    for (var i = 0; i < pos.count; i++) {
      uvs[i * 2] = (pos.getX(i) / screenW) + 0.5;
      uvs[i * 2 + 1] = (pos.getY(i) / screenH) + 0.5;
    }
    screenGeo.setAttribute('uv', new THREE.BufferAttribute(uvs, 2));

    var screenTex = createRetinaScreenTexture(THREE, cfg);
    var screenMat = new THREE.MeshPhysicalMaterial({
      map: screenTex,
      emissiveMap: screenTex,
      emissive: new THREE.Color(0xffffff),
      emissiveIntensity: 0.72,
      roughness: 0.06,
      metalness: 0.05,
      clearcoat: 1.0,
      clearcoatRoughness: 0.03,
      envMapIntensity: 1.35
    });
    var screenMesh = new THREE.Mesh(screenGeo, screenMat);
    screenMesh.position.z = d / 2 + 0.0265;
    group.add(screenMesh);

    // Top Earpiece Micro-Speaker Slit
    var earSlit = new THREE.Mesh(
      new THREE.BoxGeometry(0.19, 0.012, 0.004),
      new THREE.MeshStandardMaterial({ color: 0x171920, roughness: 0.8 })
    );
    earSlit.position.set(0, h / 2 - 0.028, d / 2 + 0.027);
    group.add(earSlit);

    // 3. Textured Matte Frosted Back Glass + Separate Mirror-Chrome Apple Logo
    var backMat = new THREE.MeshPhysicalMaterial({
      color: new THREE.Color(cfg.bodyHex),
      metalness: 0.24,
      roughness: 0.44,
      bumpMap: frostedBump,
      bumpScale: 0.0022,
      clearcoat: 0.22,
      clearcoatRoughness: 0.38,
      envMapIntensity: 1.1
    });
    var backMesh = new THREE.Mesh(bezelGeo.clone(), backMat);
    backMesh.rotation.y = Math.PI;
    backMesh.position.z = -(d / 2 + 0.025);
    group.add(backMesh);

    var appleLogo = buildMirrorAppleLogoMesh(THREE, 0.0044, cfg.theme === 'obsidian');
    appleLogo.rotation.y = Math.PI;
    appleLogo.position.set(0, 0.02, -(d / 2 + 0.0272));
    group.add(appleLogo);

    // 4. Sculpted Glossy Camera Plateau (Wide Horizontal for 17 Pro / 18 Pro; Squircle for 16 Pro / 15 Pro)
    var islandW = cfg.is17Pro ? (w - 0.13) : 0.57;
    var islandH = cfg.is17Pro ? 0.56 : 0.57;
    var islandShape = createRoundedRectShape(THREE, islandW, islandH, 0.135);
    var islandGeo = new THREE.ExtrudeGeometry(islandShape, {
      depth: 0.044,
      bevelEnabled: true,
      bevelThickness: 0.012,
      bevelSize: 0.012,
      bevelSegments: 4,
      curveSegments: 18
    });
    islandGeo.center();
    var islandMat = new THREE.MeshPhysicalMaterial({
      color: new THREE.Color(cfg.bodyHex),
      metalness: cfg.is17Pro ? 0.82 : 0.45,
      roughness: cfg.is17Pro ? 0.22 : 0.14,
      clearcoat: 0.92,
      clearcoatRoughness: 0.06,
      envMapIntensity: 1.55
    });
    var islandMesh = new THREE.Mesh(islandGeo, islandMat);
    islandMesh.position.set(cfg.is17Pro ? 0 : 0.23, h / 2 - 0.39, -(d / 2 + 0.046));
    group.add(islandMesh);

    // Multi-Element 7-Part Sapphire Lenses
    var cxBase = 0.23;
    var cyTop = h / 2 - 0.255;
    if (cfg.isSingleCam) {
      var l0 = buildProCameraLens(THREE, 0.125, cfg.railHex);
      l0.position.set(cxBase + 0.11, cyTop - 0.12, -(d / 2 + 0.075));
      group.add(l0);
    } else if (cfg.isDualCam) {
      [cyTop - 0.01, cyTop - 0.27].forEach(function (ly) {
        var l = buildProCameraLens(THREE, 0.118, cfg.railHex);
        l.position.set(cxBase + 0.11, ly, -(d / 2 + 0.075));
        group.add(l);
      });
    } else {
      [
        [cxBase + 0.125, cyTop - 0.005],
        [cxBase + 0.125, cyTop - 0.265],
        [cxBase - 0.115, cyTop - 0.135]
      ].forEach(function (pt) {
        var l = buildProCameraLens(THREE, 0.122, cfg.railHex);
        l.position.set(pt[0], pt[1], -(d / 2 + 0.078));
        group.add(l);
      });
    }

    // True Tone Flash + LiDAR Scanner + Rear Mic
    var fx = cfg.is17Pro ? -0.34 : (cxBase - 0.115);
    var flash = new THREE.Mesh(
      new THREE.CylinderGeometry(0.045, 0.045, 0.018, 20),
      new THREE.MeshPhysicalMaterial({ color: 0xfef3c7, roughness: 0.18, metalness: 0.1, clearcoat: 1.0, emissive: 0x5c4414, emissiveIntensity: 0.45 })
    );
    flash.rotation.x = Math.PI / 2;
    flash.position.set(fx, cyTop + 0.025, -(d / 2 + 0.068));
    group.add(flash);

    var lidar = new THREE.Mesh(
      new THREE.CylinderGeometry(0.043, 0.043, 0.018, 20),
      new THREE.MeshPhysicalMaterial({ color: 0x06080c, roughness: 0.06, metalness: 0.65, clearcoat: 1.0 })
    );
    lidar.rotation.x = Math.PI / 2;
    lidar.position.set(fx, cyTop - 0.265, -(d / 2 + 0.068));
    group.add(lidar);

    var rearMic = new THREE.Mesh(
      new THREE.CylinderGeometry(0.013, 0.013, 0.018, 12),
      new THREE.MeshStandardMaterial({ color: 0x07090e, roughness: 0.8 })
    );
    rearMic.rotation.x = Math.PI / 2;
    rearMic.position.set(fx, cyTop - 0.12, -(d / 2 + 0.068));
    group.add(rearMic);

    // 5. CNC Buttons (Power, Camera Control, Volume, Action) + Bottom USB-C & Speaker Holes
    var btnMat = new THREE.MeshStandardMaterial({ color: new THREE.Color(cfg.railHex), metalness: 0.95, roughness: 0.18, envMapIntensity: 1.6 });
    var powerBtn = new THREE.Mesh(new THREE.BoxGeometry(0.026, 0.34, 0.04), btnMat);
    powerBtn.position.set(w / 2 + 0.022, 0.24, 0);
    group.add(powerBtn);

    if (cfg.is16OrNewer) {
      var camCtrl = new THREE.Mesh(
        new THREE.BoxGeometry(0.014, 0.22, 0.036),
        new THREE.MeshPhysicalMaterial({ color: 0x1c2028, metalness: 0.6, roughness: 0.1, clearcoat: 1.0 })
      );
      camCtrl.position.set(w / 2 + 0.018, -0.46, 0);
      group.add(camCtrl);
    }

    var volUp = new THREE.Mesh(new THREE.BoxGeometry(0.026, 0.21, 0.04), btnMat);
    volUp.position.set(-(w / 2 + 0.022), 0.36, 0);
    group.add(volUp);

    var volDn = new THREE.Mesh(new THREE.BoxGeometry(0.026, 0.21, 0.04), btnMat);
    volDn.position.set(-(w / 2 + 0.022), 0.1, 0);
    group.add(volDn);

    var actionBtn = new THREE.Mesh(new THREE.BoxGeometry(0.026, 0.11, 0.04), btnMat);
    actionBtn.position.set(-(w / 2 + 0.022), 0.59, 0);
    group.add(actionBtn);

    var portDark = new THREE.MeshStandardMaterial({ color: 0x050608, roughness: 0.5, metalness: 0.4 });
    var usbc = new THREE.Mesh(new THREE.BoxGeometry(0.19, 0.024, 0.056), portDark);
    usbc.position.set(0, -(h / 2 + 0.016), 0);
    group.add(usbc);

    [-0.32, -0.26, -0.2, 0.2, 0.26, 0.32, 0.38].forEach(function (hx) {
      var hole = new THREE.Mesh(new THREE.CylinderGeometry(0.011, 0.011, 0.022, 10), portDark);
      hole.position.set(hx, -(h / 2 + 0.015), 0);
      group.add(hole);
    });

    group.position.y = 0.08;
    return group;
  }

  function buildMacBookModel(THREE, cfg, brushedMap) {
    var group = new THREE.Group();
    var baseW = 2.52;
    var baseD = 1.76;
    var baseH = 0.088;
    var isDark = cfg.theme === 'obsidian';

    var aluMat = new THREE.MeshStandardMaterial({
      color: new THREE.Color(cfg.bodyHex),
      metalness: 0.9,
      roughness: 0.24,
      bumpMap: brushedMap,
      bumpScale: 0.0028,
      envMapIntensity: 1.5
    });

    // 1. Machined Unibody Aluminum Base
    var baseShape = createRoundedRectShape(THREE, baseW, baseD, 0.12);
    var baseGeo = new THREE.ExtrudeGeometry(baseShape, {
      depth: baseH,
      bevelEnabled: true,
      bevelThickness: 0.018,
      bevelSize: 0.018,
      bevelSegments: 5,
      curveSegments: 20
    });
    baseGeo.center();
    var baseMesh = new THREE.Mesh(baseGeo, aluMat);
    baseMesh.rotation.x = Math.PI / 2;
    group.add(baseMesh);

    // 4 Matte Rubber Feet Underneath
    var footMat = new THREE.MeshStandardMaterial({ color: 0x090b0f, roughness: 0.85, metalness: 0.1 });
    [[-1.02, -0.66], [1.02, -0.66], [-1.02, 0.66], [1.02, 0.66]].forEach(function (pt) {
      var foot = new THREE.Mesh(new THREE.CylinderGeometry(0.085, 0.085, 0.018, 18), footMat);
      foot.position.set(pt[0], -(baseH / 2 + 0.022), pt[1]);
      group.add(foot);
    });

    // Side CNC Ports (Left: MagSafe 3 + 2x USB-C + 3.5mm; Right: HDMI + USB-C + SDXC)
    var portMat = new THREE.MeshStandardMaterial({ color: 0x040507, roughness: 0.4, metalness: 0.5 });
    [[-baseW / 2 - 0.014, -0.44, 0.14], [-baseW / 2 - 0.014, -0.22, 0.09], [-baseW / 2 - 0.014, -0.06, 0.09],
     [baseW / 2 + 0.014, -0.42, 0.16], [baseW / 2 + 0.014, -0.18, 0.09], [baseW / 2 + 0.014, 0.06, 0.22]].forEach(function (p) {
      var pm = new THREE.Mesh(new THREE.BoxGeometry(0.016, 0.032, p[2]), portMat);
      pm.position.set(p[0], 0.005, p[1]);
      group.add(pm);
    });

    // Front Thumb-Scoop Notch
    var scoop = new THREE.Mesh(new THREE.BoxGeometry(0.42, 0.026, 0.024), portMat);
    scoop.position.set(0, baseH / 2 + 0.004, baseD / 2 + 0.012);
    group.add(scoop);

    // 2. Crisp 1536px Backlit Magic Keyboard & Trackpad Deck
    var kbTex = createDetailedKeyboardTexture(THREE, isDark);
    var kbMesh = new THREE.Mesh(
      new THREE.PlaneGeometry(baseW - 0.1, baseD - 0.1),
      new THREE.MeshStandardMaterial({ map: kbTex, roughness: 0.42, metalness: 0.35, envMapIntensity: 1.15 })
    );
    kbMesh.rotation.x = -Math.PI / 2;
    kbMesh.position.y = baseH / 2 + 0.0195;
    group.add(kbMesh);

    // 3. Clutch Hinge Barrel
    var hinge = new THREE.Mesh(
      new THREE.CylinderGeometry(0.04, 0.04, baseW * 0.68, 20),
      new THREE.MeshStandardMaterial({ color: 0x090b0f, metalness: 0.5, roughness: 0.35 })
    );
    hinge.rotation.z = Math.PI / 2;
    hinge.position.set(0, baseH / 2 + 0.024, -baseD / 2 + 0.085);
    group.add(hinge);

    // 4. Display Lid Opened 106°
    var lidPivot = new THREE.Group();
    lidPivot.position.set(0, baseH / 2 + 0.024, -baseD / 2 + 0.085);
    lidPivot.rotation.x = -0.28;

    var lidH = 1.66;
    var lidShape = createRoundedRectShape(THREE, baseW, lidH, 0.1);
    var lidGeo = new THREE.ExtrudeGeometry(lidShape, {
      depth: 0.036,
      bevelEnabled: true,
      bevelThickness: 0.009,
      bevelSize: 0.009,
      bevelSegments: 4,
      curveSegments: 20
    });
    lidGeo.center();
    var lidMesh = new THREE.Mesh(lidGeo, aluMat);
    lidMesh.position.set(0, lidH / 2, 0);
    lidPivot.add(lidMesh);

    // Black Glass Bezel + Luminous Liquid Retina XDR Screen
    var lidBezel = new THREE.Mesh(
      new THREE.PlaneGeometry(baseW - 0.045, lidH - 0.045),
      new THREE.MeshPhysicalMaterial({ color: 0x030407, roughness: 0.04, clearcoat: 1.0, clearcoatRoughness: 0.02 })
    );
    lidBezel.position.set(0, lidH / 2, 0.028);
    lidPivot.add(lidBezel);

    var screenTex = createRetinaScreenTexture(THREE, cfg);
    var screenMesh = new THREE.Mesh(
      new THREE.PlaneGeometry(baseW - 0.12, lidH - 0.12),
      new THREE.MeshPhysicalMaterial({
        map: screenTex,
        emissiveMap: screenTex,
        emissive: new THREE.Color(0xffffff),
        emissiveIntensity: 0.72,
        roughness: 0.06,
        clearcoat: 1.0,
        clearcoatRoughness: 0.03,
        envMapIntensity: 1.35
      })
    );
    screenMesh.position.set(0, lidH / 2, 0.03);
    lidPivot.add(screenMesh);

    // Mirror Chrome Apple Logo on Outer Lid
    var lidLogo = buildMirrorAppleLogoMesh(THREE, 0.0052, isDark);
    lidLogo.rotation.y = Math.PI;
    lidLogo.position.set(0, lidH / 2 + 0.02, -0.0285);
    lidPivot.add(lidLogo);

    group.add(lidPivot);
    group.position.set(0, -1.02, 0.14);
    return group;
  }

  function buildIPadModel(THREE, cfg, brushedMap) {
    var group = new THREE.Group();
    var w = 2.38;
    var h = 1.74;
    var d = 0.068;
    var isDark = cfg.theme === 'obsidian';

    var shape = createRoundedRectShape(THREE, w, h, 0.15);
    var bodyGeo = new THREE.ExtrudeGeometry(shape, {
      depth: d,
      bevelEnabled: true,
      bevelThickness: 0.013,
      bevelSize: 0.013,
      bevelSegments: 5,
      curveSegments: 22
    });
    bodyGeo.center();

    var aluMat = new THREE.MeshStandardMaterial({
      color: new THREE.Color(cfg.bodyHex),
      metalness: 0.9,
      roughness: 0.24,
      bumpMap: brushedMap,
      bumpScale: 0.0025,
      envMapIntensity: 1.5
    });
    group.add(new THREE.Mesh(bodyGeo, aluMat));

    // Symmetrical Black Glass Bezel + Tandem OLED Screen
    var bezelMesh = new THREE.Mesh(
      new THREE.PlaneGeometry(w - 0.04, h - 0.04),
      new THREE.MeshPhysicalMaterial({ color: 0x030407, roughness: 0.04, clearcoat: 1.0, clearcoatRoughness: 0.02 })
    );
    bezelMesh.position.z = d / 2 + 0.014;
    group.add(bezelMesh);

    var screenTex = createRetinaScreenTexture(THREE, cfg);
    var screenMesh = new THREE.Mesh(
      new THREE.PlaneGeometry(w - 0.16, h - 0.16),
      new THREE.MeshPhysicalMaterial({
        map: screenTex,
        emissiveMap: screenTex,
        emissive: new THREE.Color(0xffffff),
        emissiveIntensity: 0.74,
        roughness: 0.05,
        clearcoat: 1.0,
        clearcoatRoughness: 0.02,
        envMapIntensity: 1.4
      })
    );
    screenMesh.position.z = d / 2 + 0.016;
    group.add(screenMesh);

    // Mirror Apple Logo + Smart Connector Gold Pins on Back
    var logo = buildMirrorAppleLogoMesh(THREE, 0.005, isDark);
    logo.rotation.y = Math.PI;
    logo.position.set(0, 0.02, -(d / 2 + 0.0155));
    group.add(logo);

    var pinMat = new THREE.MeshStandardMaterial({ color: 0xe5c158, metalness: 0.96, roughness: 0.18 });
    [-0.1, 0, 0.1].forEach(function (px) {
      var pin = new THREE.Mesh(new THREE.CylinderGeometry(0.014, 0.014, 0.008, 12), pinMat);
      pin.rotation.x = Math.PI / 2;
      pin.position.set(px, -h / 2 + 0.16, -(d / 2 + 0.014));
      group.add(pin);
    });

    // Pro Camera Module with Sapphire Lens + LiDAR + Flash
    var camShape = createRoundedRectShape(THREE, 0.34, 0.34, 0.08);
    var camGeo = new THREE.ExtrudeGeometry(camShape, { depth: 0.032, bevelEnabled: true, bevelThickness: 0.007, bevelSize: 0.007, bevelSegments: 3, curveSegments: 14 });
    camGeo.center();
    var camIsland = new THREE.Mesh(camGeo, new THREE.MeshPhysicalMaterial({ color: 0x101319, metalness: 0.65, roughness: 0.14, clearcoat: 0.9 }));
    camIsland.position.set(w / 2 - 0.28, h / 2 - 0.28, -(d / 2 + 0.03));
    group.add(camIsland);

    var proLens = buildProCameraLens(THREE, 0.072, cfg.railHex);
    proLens.position.set(w / 2 - 0.21, h / 2 - 0.21, -(d / 2 + 0.052));
    group.add(proLens);

    // Magnetic Apple Pencil Pro Attached on Top Edge
    var pencilMat = new THREE.MeshPhysicalMaterial({ color: 0xf4f5f7, roughness: 0.22, metalness: 0.05, clearcoat: 0.6 });
    var pencil = new THREE.Mesh(new THREE.CylinderGeometry(0.036, 0.036, 1.56, 20), pencilMat);
    pencil.rotation.z = Math.PI / 2;
    pencil.position.set(0, h / 2 + 0.05, 0);
    group.add(pencil);
    var tip = new THREE.Mesh(new THREE.ConeGeometry(0.036, 0.14, 20), pencilMat);
    tip.rotation.z = -Math.PI / 2;
    tip.position.set(0.85, h / 2 + 0.05, 0);
    group.add(tip);

    group.position.y = -0.06;
    return group;
  }

  function create360Instance(container, initialMeta) {
    var destroyed = false;
    var renderer = null;
    var scene = null;
    var camera = null;
    var productGroup = null;
    var plinthGroup = null;
    var turntableRoot = null;
    var brushedMap = null;
    var frostedBump = null;
    var rafId = 0;

    var targetYaw = -0.46;
    var currentYaw = -0.46;
    var targetPitch = 0.16;
    var currentPitch = 0.16;
    var targetZoom = 5.95;
    var currentZoom = 5.95;
    var defaultZoom = 5.95;
    var autoSpin = true;
    var isDragging = false;
    var lastX = 0;
    var lastY = 0;
    var velocityYaw = 0;
    var currentMeta = initialMeta || {};

    container.innerHTML =
      '<div class="shop-360-viewport">' +
        '<div class="shop-360-loading"><span class="shop-360-spinner"></span><span>Đang khởi tạo mô hình 3D Studio 360°...</span></div>' +
        '<canvas class="shop-360-canvas"></canvas>' +
        '<div class="shop-360-hud-top">' +
          '<div class="shop-360-tools">' +
            '<button type="button" class="shop-360-tool-btn is-active js-360-autospin" title="Tự động xoay 360°">&#8635; Tự xoay</button>' +
            '<button type="button" class="shop-360-tool-btn js-360-zoom-in" title="Phóng to">+</button>' +
            '<button type="button" class="shop-360-tool-btn js-360-zoom-out" title="Thu nhỏ">&minus;</button>' +
            '<button type="button" class="shop-360-tool-btn js-360-reset" title="Đặt lại góc nhìn">&#8634;</button>' +
          '</div>' +
        '</div>' +
        '<div class="shop-360-hud-bottom">' +
          '<div class="shop-360-snaps">' +
            '<button type="button" class="shop-360-snap js-360-snap" data-yaw="0">Mặt trước</button>' +
            '<button type="button" class="shop-360-snap js-360-snap" data-yaw="1.5708">Cạnh phải</button>' +
            '<button type="button" class="shop-360-snap js-360-snap" data-yaw="3.1416">Mặt sau</button>' +
            '<button type="button" class="shop-360-snap js-360-snap" data-yaw="-1.5708">Cạnh trái</button>' +
          '</div>' +
          '<span class="shop-360-hint">Kéo để xoay tự do 360°</span>' +
        '</div>' +
      '</div>';

    var viewport = container.querySelector('.shop-360-viewport');
    var canvas = container.querySelector('.shop-360-canvas');
    var loadingEl = container.querySelector('.shop-360-loading');
    var degEl = container.querySelector('.js-360-deg');
    var autoBtn = container.querySelector('.js-360-autospin');
    var zoomInBtn = container.querySelector('.js-360-zoom-in');
    var zoomOutBtn = container.querySelector('.js-360-zoom-out');
    var resetBtn = container.querySelector('.js-360-reset');
    var snapBtns = container.querySelectorAll('.js-360-snap');

    function setProductMesh(THREE, meta) {
      if (!turntableRoot) return;
      if (productGroup) {
        turntableRoot.remove(productGroup);
        productGroup = null;
      }
      currentMeta = meta || {};
      var cfg = detectDeviceConfig(currentMeta);
      if (cfg.type === 'macbook') {
        productGroup = buildMacBookModel(THREE, cfg, brushedMap);
        defaultZoom = 6.25;
      } else if (cfg.type === 'ipad') {
        productGroup = buildIPadModel(THREE, cfg, brushedMap);
        defaultZoom = 5.9;
      } else {
        productGroup = buildIPhoneModel(THREE, cfg, brushedMap, frostedBump);
        defaultZoom = 6.05;
      }
      targetZoom = defaultZoom;
      currentZoom = defaultZoom;
      turntableRoot.add(productGroup);
    }

    function resize() {
      if (!renderer || !camera || !viewport) return;
      var w = Math.max(240, viewport.clientWidth);
      var h = Math.max(220, viewport.clientHeight);
      camera.aspect = w / h;
      camera.updateProjectionMatrix();
      renderer.setSize(w, h, false);
    }

    function animate() {
      if (destroyed) return;
      rafId = window.requestAnimationFrame(animate);
      if (!renderer || !scene || !camera || !turntableRoot) return;

      if (!isDragging) {
        if (Math.abs(velocityYaw) > 0.0005) {
          targetYaw += velocityYaw;
          velocityYaw *= 0.93;
        } else if (autoSpin) {
          targetYaw += 0.006;
        }
      }

      currentYaw += (targetYaw - currentYaw) * 0.12;
      currentPitch += (targetPitch - currentPitch) * 0.12;
      currentZoom += (targetZoom - currentZoom) * 0.12;

      turntableRoot.rotation.y = currentYaw;
      turntableRoot.rotation.x = currentPitch;
      camera.position.z = currentZoom;
      camera.lookAt(0, -0.04, 0);

      if (degEl) {
        var deg = Math.round(((currentYaw * 180 / Math.PI) % 360 + 360) % 360);
        degEl.textContent = deg + '°';
      }

      renderer.render(scene, camera);
    }

    canvas.addEventListener('pointerdown', function (e) {
      if (e.button !== undefined && e.button !== 0 && e.pointerType === 'mouse') return;
      isDragging = true;
      lastX = e.clientX;
      lastY = e.clientY;
      velocityYaw = 0;
      canvas.classList.add('is-grabbing');
      if (canvas.setPointerCapture) {
        try { canvas.setPointerCapture(e.pointerId); } catch (_) {}
      }
    });

    canvas.addEventListener('pointermove', function (e) {
      if (!isDragging) return;
      var dx = e.clientX - lastX;
      var dy = e.clientY - lastY;
      lastX = e.clientX;
      lastY = e.clientY;
      var dYaw = dx * 0.011;
      targetYaw += dYaw;
      velocityYaw = dYaw * 0.65;
      targetPitch = Math.max(-0.55, Math.min(0.68, targetPitch + dy * 0.0075));
    });

    function endDrag(e) {
      if (!isDragging) return;
      isDragging = false;
      canvas.classList.remove('is-grabbing');
      if (e && canvas.releasePointerCapture) {
        try { canvas.releasePointerCapture(e.pointerId); } catch (_) {}
      }
    }

    canvas.addEventListener('pointerup', endDrag);
    canvas.addEventListener('pointercancel', endDrag);

    if (autoBtn) {
      autoBtn.addEventListener('click', function () {
        autoSpin = !autoSpin;
        autoBtn.classList.toggle('is-active', autoSpin);
      });
    }
    if (zoomInBtn) {
      zoomInBtn.addEventListener('click', function () {
        targetZoom = Math.max(3.9, targetZoom - 0.5);
      });
    }
    if (zoomOutBtn) {
      zoomOutBtn.addEventListener('click', function () {
        targetZoom = Math.min(8.2, targetZoom + 0.5);
      });
    }
    if (resetBtn) {
      resetBtn.addEventListener('click', function () {
        targetYaw = -0.46;
        targetPitch = 0.16;
        targetZoom = defaultZoom;
        velocityYaw = 0;
      });
    }
    snapBtns.forEach(function (btn) {
      btn.addEventListener('click', function () {
        var yaw = parseFloat(btn.getAttribute('data-yaw') || '0');
        autoSpin = false;
        if (autoBtn) autoBtn.classList.remove('is-active');
        velocityYaw = 0;
        var twoPi = Math.PI * 2;
        var baseRev = Math.round((targetYaw - yaw) / twoPi) * twoPi;
        targetYaw = baseRev + yaw;
        targetPitch = 0.08;
      });
    });

    var resizeHandler = function () { resize(); };
    window.addEventListener('resize', resizeHandler);

    loadThreeJs().then(function (THREE) {
      if (destroyed) return;
      try {
        renderer = new THREE.WebGLRenderer({ canvas: canvas, antialias: true, alpha: true, powerPreference: 'high-performance' });
        renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));
        if (THREE.ACESFilmicToneMapping) {
          renderer.toneMapping = THREE.ACESFilmicToneMapping;
          renderer.toneMappingExposure = 1.24;
        }
        if (THREE.sRGBEncoding !== undefined) {
          renderer.outputEncoding = THREE.sRGBEncoding;
        }
        renderer.physicallyCorrectLights = true;

        scene = new THREE.Scene();
        camera = new THREE.PerspectiveCamera(34, 1.35, 0.1, 60);
        camera.position.set(0, 0.36, currentZoom);

        var envTex = createStudioEquirectEnv(THREE, renderer);
        if (envTex) scene.environment = envTex;

        brushedMap = createBrushedMetalMap(THREE);
        frostedBump = createFrostedGlassBump(THREE);

        // Multi-Point Apple Keynote Studio Lighting
        scene.add(new THREE.HemisphereLight(0xfff4d6, 0x151822, 0.72));

        var keyLight = new THREE.DirectionalLight(0xfff0c7, 2.4);
        keyLight.position.set(3.5, 5.8, 4.6);
        scene.add(keyLight);

        var coolRim = new THREE.DirectionalLight(0xb8d4ff, 1.45);
        coolRim.position.set(-5.0, 2.6, -2.8);
        scene.add(coolRim);

        var goldRim = new THREE.DirectionalLight(0xf3d078, 1.65);
        goldRim.position.set(4.8, 1.8, -3.6);
        scene.add(goldRim);

        var frontFill = new THREE.PointLight(0xffffff, 0.85, 16);
        frontFill.position.set(0, 0.8, 5.2);
        scene.add(frontFill);

        turntableRoot = new THREE.Group();
        plinthGroup = buildTitaniumPlinth(THREE, brushedMap);
        turntableRoot.add(plinthGroup);
        setProductMesh(THREE, currentMeta);
        scene.add(turntableRoot);

        resize();
        if (loadingEl) loadingEl.classList.add('d-none');
        animate();
      } catch (err) {
        if (loadingEl) {
          loadingEl.innerHTML = '<span>Trình duyệt không hỗ trợ WebGL 3D.</span>';
        }
      }
    }).catch(function () {
      if (loadingEl) {
        loadingEl.innerHTML = '<span>Không thể tải bộ dựng 3D 360°. Kiểm tra kết nối mạng và thử lại.</span>';
      }
    });

    return {
      setProduct: function (meta) {
        currentMeta = meta || {};
        if (window.THREE && turntableRoot) {
          setProductMesh(window.THREE, currentMeta);
        }
      },
      resize: resize,
      destroy: function () {
        destroyed = true;
        if (rafId) window.cancelAnimationFrame(rafId);
        window.removeEventListener('resize', resizeHandler);
        if (renderer) {
          try { renderer.dispose(); } catch (_) {}
        }
      }
    };
  }

  function createGlbModelViewerInstance(container, initialMeta) {
    var destroyed = false;
    var autoSpin = true;
    var animPlaying = false;
    var currentFov = 32;
    var currentMeta = initialMeta || {};

    container.innerHTML =
      '<div class="shop-360-viewport is-glb-mode">' +
        '<div class="shop-360-loading js-glb-loading">' +
          '<span class="shop-360-spinner"></span>' +
          '<span class="js-glb-progress-txt">Đang tải mô hình 3D... 0%</span>' +
          '<div class="shop-360-progress-track"><div class="shop-360-progress-fill js-glb-progress-bar"></div></div>' +
        '</div>' +
        '<model-viewer class="shop-360-mv" ' +
          'camera-controls ' +
          'auto-rotate ' +
          'auto-rotate-delay="0" ' +
          'rotation-per-second="20deg" ' +
          'environment-image="neutral" ' +
          'tone-mapping="aces" ' +
          'exposure="1.15" ' +
          'shadow-intensity="1.2" ' +
          'shadow-softness="0.85" ' +
          'interaction-prompt="none" ' +
          'bounds="tight" ' +
          'camera-orbit="25deg 76deg auto" ' +
          'field-of-view="32deg" ' +
          'min-field-of-view="16deg" ' +
          'max-field-of-view="48deg">' +
        '</model-viewer>' +
        '<div class="shop-360-hud-top">' +
          '<div class="shop-360-tools">' +
            '<button type="button" class="shop-360-tool-btn d-none js-glb-anim" title="Phát/Dừng hiệu ứng mở gập">&#9654; Mở / Gập</button>' +
            '<button type="button" class="shop-360-tool-btn is-active js-360-autospin" title="Tự động xoay 360°">&#8635; Tự xoay</button>' +
            '<button type="button" class="shop-360-tool-btn js-360-zoom-in" title="Phóng to">+</button>' +
            '<button type="button" class="shop-360-tool-btn js-360-zoom-out" title="Thu nhỏ">&minus;</button>' +
            '<button type="button" class="shop-360-tool-btn js-360-reset" title="Đặt lại góc nhìn">&#8634;</button>' +
          '</div>' +
        '</div>' +
        '<div class="shop-360-hud-bottom">' +
          '<div class="shop-360-snaps">' +
            '<button type="button" class="shop-360-snap js-360-snap" data-orbit="0deg 78deg auto">Mặt trước</button>' +
            '<button type="button" class="shop-360-snap js-360-snap" data-orbit="90deg 78deg auto">Cạnh phải</button>' +
            '<button type="button" class="shop-360-snap js-360-snap" data-orbit="180deg 78deg auto">Mặt sau</button>' +
            '<button type="button" class="shop-360-snap js-360-snap" data-orbit="270deg 78deg auto">Cạnh trái</button>' +
          '</div>' +
          '<span class="shop-360-hint">Kéo để xoay tự do 360°</span>' +
        '</div>' +
      '</div>';

    var mv = container.querySelector('.shop-360-mv');
    var loadingEl = container.querySelector('.js-glb-loading');
    var progressTxt = container.querySelector('.js-glb-progress-txt');
    var progressBar = container.querySelector('.js-glb-progress-bar');
    var degEl = container.querySelector('.js-360-deg');
    var animBtn = container.querySelector('.js-glb-anim');
    var autoBtn = container.querySelector('.js-360-autospin');
    var zoomInBtn = container.querySelector('.js-360-zoom-in');
    var zoomOutBtn = container.querySelector('.js-360-zoom-out');
    var resetBtn = container.querySelector('.js-360-reset');
    var snapBtns = container.querySelectorAll('.js-360-snap');

    function applyMeta(meta) {
      currentMeta = meta || {};
      if (!mv) return;
      if (loadingEl) {
        loadingEl.classList.remove('d-none');
        if (progressTxt) progressTxt.textContent = 'Đang tải mô hình 3D... 0%';
        if (progressBar) progressBar.style.width = '8%';
      }
      if (animBtn) {
        animBtn.classList.add('d-none');
        animBtn.classList.remove('is-active');
      }
      animPlaying = false;
      mv.setAttribute('alt', currentMeta.name || 'Mô hình 3D Apple');
      if (currentMeta.poster) mv.setAttribute('poster', currentMeta.poster);
      mv.setAttribute('src', currentMeta.glbUrl || '');
    }

    if (mv) {
      mv.addEventListener('progress', function (e) {
        var p = e && e.detail ? Math.round((e.detail.totalProgress || 0) * 100) : 0;
        if (progressTxt) progressTxt.textContent = 'Đang tải mô hình 3D... ' + p + '%';
        if (progressBar) progressBar.style.width = Math.max(8, p) + '%';
        if (p >= 100 && loadingEl) {
          loadingEl.classList.add('d-none');
        }
      });

      mv.addEventListener('load', function () {
        if (loadingEl) loadingEl.classList.add('d-none');
        var anims = mv.availableAnimations || [];
        if (animBtn && anims.length > 0) {
          animBtn.classList.remove('d-none');
          mv.animationName = anims[0];
          if (typeof mv.pause === 'function') mv.pause();
        }
      });

      mv.addEventListener('error', function () {
        if (loadingEl) {
          loadingEl.classList.remove('d-none');
          if (progressTxt) progressTxt.textContent = 'Không thể tải file 3D .glb. Vui lòng thử lại.';
        }
      });

      mv.addEventListener('camera-change', function () {
        if (!degEl || typeof mv.getCameraOrbit !== 'function') return;
        try {
          var orb = mv.getCameraOrbit();
          if (orb && typeof orb.theta === 'number') {
            var deg = Math.round(((orb.theta * 180 / Math.PI) % 360 + 360) % 360);
            degEl.textContent = deg + '°';
          }
        } catch (_) {}
      });
    }

    if (animBtn && mv) {
      animBtn.addEventListener('click', function () {
        animPlaying = !animPlaying;
        animBtn.classList.toggle('is-active', animPlaying);
        animBtn.innerHTML = animPlaying ? '&#10074;&#10074; Dừng gập' : '&#9654; Mở / Gập';
        if (animPlaying && typeof mv.play === 'function') {
          mv.play();
        } else if (!animPlaying && typeof mv.pause === 'function') {
          mv.pause();
        }
      });
    }

    if (autoBtn && mv) {
      autoBtn.addEventListener('click', function () {
        autoSpin = !autoSpin;
        autoBtn.classList.toggle('is-active', autoSpin);
        if (autoSpin) mv.setAttribute('auto-rotate', '');
        else mv.removeAttribute('auto-rotate');
      });
    }

    if (zoomInBtn && mv) {
      zoomInBtn.addEventListener('click', function () {
        currentFov = Math.max(16, currentFov - 4);
        mv.setAttribute('field-of-view', currentFov + 'deg');
      });
    }
    if (zoomOutBtn && mv) {
      zoomOutBtn.addEventListener('click', function () {
        currentFov = Math.min(48, currentFov + 4);
        mv.setAttribute('field-of-view', currentFov + 'deg');
      });
    }
    if (resetBtn && mv) {
      resetBtn.addEventListener('click', function () {
        currentFov = 32;
        mv.setAttribute('field-of-view', '32deg');
        mv.setAttribute('camera-orbit', '25deg 76deg auto');
        if (typeof mv.jumpCameraToGoal === 'function') {
          try { mv.jumpCameraToGoal(); } catch (_) {}
        }
      });
    }

    snapBtns.forEach(function (btn) {
      btn.addEventListener('click', function () {
        var orbit = btn.getAttribute('data-orbit') || '0deg 78deg auto';
        autoSpin = false;
        if (autoBtn) autoBtn.classList.remove('is-active');
        if (mv) {
          mv.removeAttribute('auto-rotate');
          mv.setAttribute('camera-orbit', orbit);
        }
      });
    });

    loadModelViewer().then(function () {
      if (!destroyed) applyMeta(currentMeta);
    }).catch(function () {
      if (progressTxt) progressTxt.textContent = 'Không thể tải trình xem Google model-viewer.';
    });

    return {
      mode: 'glb',
      setProduct: function (meta) {
        applyMeta(meta);
      },
      resize: function () {},
      destroy: function () {
        destroyed = true;
        container.innerHTML = '';
      }
    };
  }

  function createSmart360Controller(container, initialMeta) {
    var active = null;

    function mountMode(meta) {
      var wantGlb = Boolean(meta && meta.glbUrl && String(meta.glbUrl).trim().length > 0);
      var targetMode = wantGlb ? 'glb' : 'three';
      if (active && active.mode === targetMode) {
        active.setProduct(meta);
        return;
      }
      if (active && typeof active.destroy === 'function') {
        active.destroy();
      }
      active = wantGlb
        ? createGlbModelViewerInstance(container, meta)
        : create360Instance(container, meta);
      if (active) active.mode = targetMode;
      var viewport = container.querySelector('.shop-360-viewport');
      var toolbar = container.querySelector('.shop-360-hud-top');
      if (viewport && toolbar) {
        var light = document.createElement('button');
        light.type = 'button';
        light.className = 'shop-360-tool-btn studio-light';
        light.setAttribute('aria-label', 'Nền sáng');
        light.setAttribute('aria-pressed', 'false');
        light.title = 'Đổi ánh sáng phòng trưng bày';
        light.textContent = '☀';
        light.addEventListener('click', function () {
          var isLight = viewport.classList.toggle('studio-day');
          light.setAttribute('aria-pressed', String(isLight));
          light.textContent = isLight ? '☾' : '☀';
        });
        toolbar.prepend(light);
      }
    }

    mountMode(initialMeta || {});

    return {
      setProduct: function (meta) {
        mountMode(meta || {});
      },
      resize: function () {
        if (active && typeof active.resize === 'function') active.resize();
      },
      destroy: function () {
        if (active && typeof active.destroy === 'function') active.destroy();
        active = null;
      }
    };
  }

  window.Shop360Viewer = {
    mount: createSmart360Controller,
    preload: loadModelViewer
  };
})();
