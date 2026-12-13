(function () {
  'use strict';

  var THREE_CDNS = [
    'https://cdn.jsdelivr.net/npm/three@0.160.0/build/three.min.js',
    'https://cdnjs.cloudflare.com/ajax/libs/three.js/r128/three.min.js',
    'https://unpkg.com/three@0.160.0/build/three.min.js'
  ];

  var threeLoadPromise = null;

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
        s.onerror = function () {
          tryNext();
        };
        document.head.appendChild(s);
      }
      tryNext();
    });
    return threeLoadPromise;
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
    var isDualCam = type === 'iphone' && !is17Pro && name.indexOf('pro') < 0 && code.indexOf('PM') < 0 && code.indexOf('16P') < 0 && code.indexOf('17P') < 0;
    var isSingleCam = type === 'iphone' && (name.indexOf('iphone 8') >= 0 || name.indexOf('17 air') >= 0 || code.indexOf('IP08') === 0);

    // Resolve authentic Apple metallic finish
    var bodyHex = '#c8b39a';
    var railHex = '#b59d82';
    var theme = 'desert';

    if (colorHex && /^#[0-9a-fA-F]{6}$/.test(colorHex)) {
      bodyHex = colorHex;
      railHex = colorHex;
      theme = 'custom';
    } else if (name.indexOf('đen') >= 0 || name.indexOf('black') >= 0 || name.indexOf('đêm') >= 0 || name.indexOf('space') >= 0) {
      bodyHex = type === 'macbook' ? '#1e2128' : '#252830';
      railHex = '#323640';
      theme = 'obsidian';
    } else if (name.indexOf('bạc') >= 0 || name.indexOf('silver') >= 0 || name.indexOf('trắng') >= 0 || name.indexOf('ánh sao') >= 0) {
      bodyHex = '#dcdfe4';
      railHex = '#c5cad3';
      theme = 'silver';
    } else if (name.indexOf('sa mạc') >= 0 || name.indexOf('gold') >= 0 || name.indexOf('vàng') >= 0) {
      bodyHex = '#cbb49a';
      railHex = '#b89c7d';
      theme = 'desert';
    } else if (name.indexOf('tự nhiên') >= 0) {
      bodyHex = '#bab4a9';
      railHex = '#a6a095';
      theme = 'natural';
    } else if (name.indexOf('xanh') >= 0 || name.indexOf('lưu ly') >= 0 || name.indexOf('blue') >= 0) {
      bodyHex = '#5674de';
      railHex = '#4862c7';
      theme = 'blue';
    } else if (name.indexOf('hồng') >= 0 || name.indexOf('pink') >= 0) {
      bodyHex = '#f2bfd0';
      railHex = '#e0a5ba';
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
      isDualCam: isDualCam,
      isSingleCam: isSingleCam
    };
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

  function drawAppleLogo(ctx, cx, cy, scale, color) {
    ctx.save();
    ctx.translate(cx, cy);
    ctx.scale(scale, scale);
    ctx.fillStyle = color;
    // Clean stylized bitten apple silhouette
    ctx.beginPath();
    ctx.moveTo(0, -14);
    ctx.bezierCurveTo(11, -24, 30, -21, 33, -4);
    ctx.bezierCurveTo(22, 0, 21, 16, 33, 22);
    ctx.bezierCurveTo(29, 34, 21, 44, 12, 44);
    ctx.bezierCurveTo(6, 44, 4, 40, 0, 40);
    ctx.bezierCurveTo(-4, 40, -6, 44, -12, 44);
    ctx.bezierCurveTo(-22, 44, -33, 28, -33, 8);
    ctx.bezierCurveTo(-33, -12, -20, -24, -8, -21);
    ctx.bezierCurveTo(-3, -20, -1, -17, 0, -14);
    ctx.closePath();
    ctx.fill();
    // Leaf
    ctx.beginPath();
    ctx.moveTo(1, -22);
    ctx.bezierCurveTo(2, -33, 12, -41, 20, -40);
    ctx.bezierCurveTo(20, -30, 11, -21, 1, -22);
    ctx.closePath();
    ctx.fill();
    ctx.restore();
  }

  function createScreenTexture(THREE, cfg) {
    var canvas = document.createElement('canvas');
    var isWide = cfg.type === 'macbook' || cfg.type === 'ipad';
    canvas.width = isWide ? 1024 : 512;
    canvas.height = isWide ? 660 : 1024;
    var ctx = canvas.getContext('2d');
    var w = canvas.width;
    var h = canvas.height;

    // Deep OLED obsidian base
    var bg = ctx.createLinearGradient(0, 0, w, h);
    bg.addColorStop(0, '#07090f');
    bg.addColorStop(0.5, '#0d111a');
    bg.addColorStop(1, '#05070b');
    ctx.fillStyle = bg;
    ctx.fillRect(0, 0, w, h);

    if (cfg.type === 'macbook') {
      // Sculpted Space Black MacBook Pro M4 metallic ribbon wallpaper
      ctx.save();
      var grad1 = ctx.createLinearGradient(w * 0.1, h * 0.1, w * 0.9, h * 0.9);
      grad1.addColorStop(0, '#12151c');
      grad1.addColorStop(0.35, '#525866');
      grad1.addColorStop(0.55, '#9ea5b5');
      grad1.addColorStop(0.75, '#2b2f3a');
      grad1.addColorStop(1, '#090b10');
      ctx.strokeStyle = grad1;
      ctx.lineWidth = 82;
      ctx.lineCap = 'round';
      ctx.lineJoin = 'round';
      ctx.beginPath();
      ctx.moveTo(w * 0.12, h * 0.85);
      ctx.lineTo(w * 0.12, h * 0.28);
      ctx.bezierCurveTo(w * 0.12, h * 0.12, w * 0.56, h * 0.12, w * 0.56, h * 0.34);
      ctx.bezierCurveTo(w * 0.56, h * 0.55, w * 0.25, h * 0.45, w * 0.25, h * 0.68);
      ctx.bezierCurveTo(w * 0.25, h * 0.86, w * 0.84, h * 0.86, w * 0.84, h * 0.56);
      ctx.lineTo(w * 0.84, h * 0.16);
      ctx.stroke();

      // Inner specular core highlight
      ctx.strokeStyle = 'rgba(255,255,255,0.22)';
      ctx.lineWidth = 14;
      ctx.stroke();
      ctx.restore();

      // Subtle macOS Menu bar + Notch
      ctx.fillStyle = 'rgba(10,12,18,0.68)';
      ctx.fillRect(0, 0, w, 26);
      ctx.fillStyle = '#040508';
      ctx.fillRect(w * 0.44, 0, w * 0.12, 30);

      // Subtle floating macOS Dock at bottom
      ctx.fillStyle = 'rgba(255,255,255,0.12)';
      var dw = w * 0.54;
      var dx = (w - dw) / 2;
      ctx.beginPath();
      ctx.roundRect ? ctx.roundRect(dx, h - 54, dw, 38, 12) : ctx.rect(dx, h - 54, dw, 38);
      ctx.fill();
      var dockColors = ['#38bdf8', '#f43f5e', '#fbbf24', '#34d399', '#818cf8', '#f97316', '#60a5fa', '#e879f9', '#2dd4bf', '#f8fafc'];
      for (var d = 0; d < dockColors.length; d++) {
        ctx.fillStyle = dockColors[d];
        var ix = dx + 18 + d * ((dw - 36) / dockColors.length);
        ctx.fillRect(ix, h - 46, 22, 22);
      }
    } else if (cfg.type === 'ipad') {
      // Tandem OLED luminous gold-obsidian-cyan silk waves
      var r1 = ctx.createRadialGradient(w * 0.32, h * 0.45, 20, w * 0.45, h * 0.48, w * 0.62);
      r1.addColorStop(0, 'rgba(245, 213, 118, 0.82)');
      r1.addColorStop(0.32, 'rgba(180, 130, 52, 0.38)');
      r1.addColorStop(0.65, 'rgba(56, 189, 248, 0.24)');
      r1.addColorStop(1, 'rgba(6, 8, 14, 0)');
      ctx.fillStyle = r1;
      ctx.fillRect(0, 0, w, h);

      ctx.strokeStyle = 'rgba(254, 240, 138, 0.68)';
      ctx.lineWidth = 42;
      ctx.lineCap = 'round';
      ctx.beginPath();
      ctx.moveTo(-40, h * 0.72);
      ctx.bezierCurveTo(w * 0.28, h * 0.16, w * 0.68, h * 0.88, w + 40, h * 0.24);
      ctx.stroke();

      ctx.strokeStyle = 'rgba(125, 211, 252, 0.55)';
      ctx.lineWidth = 18;
      ctx.beginPath();
      ctx.moveTo(-40, h * 0.55);
      ctx.bezierCurveTo(w * 0.34, h * 0.88, w * 0.62, h * 0.12, w + 40, h * 0.58);
      ctx.stroke();
    } else {
      // Flagship iPhone OLED glowing metallic curves
      var accentA = cfg.theme === 'blue' ? 'rgba(96, 165, 250, 0.85)'
        : (cfg.theme === 'pink' ? 'rgba(244, 114, 182, 0.82)'
          : (cfg.theme === 'silver' ? 'rgba(226, 232, 240, 0.82)' : 'rgba(235, 193, 118, 0.88)'));
      var accentB = cfg.theme === 'blue' ? 'rgba(59, 130, 246, 0.35)'
        : (cfg.theme === 'pink' ? 'rgba(236, 72, 153, 0.32)'
          : (cfg.theme === 'silver' ? 'rgba(148, 163, 184, 0.32)' : 'rgba(180, 108, 42, 0.42)'));

      var gOrb = ctx.createRadialGradient(w * 0.42, h * 0.46, 18, w * 0.5, h * 0.5, w * 0.92);
      gOrb.addColorStop(0, accentA);
      gOrb.addColorStop(0.42, accentB);
      gOrb.addColorStop(1, 'rgba(5, 7, 12, 0)');
      ctx.fillStyle = gOrb;
      ctx.fillRect(0, 0, w, h);

      // Sweeping dark glass titanium spheres
      ctx.strokeStyle = accentA;
      ctx.lineWidth = 8;
      ctx.beginPath();
      ctx.arc(w * 0.32, h * 0.36, w * 0.52, 0, Math.PI * 2);
      ctx.stroke();

      ctx.strokeStyle = 'rgba(255,255,255,0.45)';
      ctx.lineWidth = 4;
      ctx.beginPath();
      ctx.arc(w * 0.78, h * 0.68, w * 0.44, 0, Math.PI * 2);
      ctx.stroke();

      // Dynamic Island pill at top
      ctx.fillStyle = '#020305';
      var diW = w * 0.32;
      var diH = 34;
      var diX = (w - diW) / 2;
      ctx.beginPath();
      ctx.roundRect ? ctx.roundRect(diX, 24, diW, diH, 17) : ctx.rect(diX, 24, diW, diH);
      ctx.fill();
      ctx.fillStyle = '#172554';
      ctx.beginPath();
      ctx.arc(diX + diW - 22, 41, 6, 0, Math.PI * 2);
      ctx.fill();

      // Crisp Lock Screen clock
      ctx.fillStyle = 'rgba(255,255,255,0.92)';
      ctx.font = '700 96px Inter, system-ui, sans-serif';
      ctx.textAlign = 'center';
      ctx.fillText('09:41', w / 2, 186);

      // Home indicator bar
      ctx.fillStyle = 'rgba(255,255,255,0.7)';
      ctx.fillRect(w * 0.32, h - 22, w * 0.36, 7);
    }

    var tex = new THREE.CanvasTexture(canvas);
    if (THREE.SRGBColorSpace) tex.colorSpace = THREE.SRGBColorSpace;
    tex.anisotropy = 4;
    return tex;
  }

  function createBackGlassTexture(THREE, cfg) {
    var canvas = document.createElement('canvas');
    canvas.width = 512;
    canvas.height = 1024;
    var ctx = canvas.getContext('2d');
    ctx.fillStyle = cfg.bodyHex;
    ctx.fillRect(0, 0, 512, 1024);

    // Subtle frosted satin vertical sheen
    var sheen = ctx.createLinearGradient(0, 0, 512, 1024);
    sheen.addColorStop(0, 'rgba(255,255,255,0.14)');
    sheen.addColorStop(0.5, 'rgba(255,255,255,0)');
    sheen.addColorStop(1, 'rgba(0,0,0,0.16)');
    ctx.fillStyle = sheen;
    ctx.fillRect(0, 0, 512, 1024);

    // Subtle Apple logo centered
    var isDarkBody = cfg.theme === 'obsidian';
    drawAppleLogo(ctx, 256, 515, 1.35, isDarkBody ? 'rgba(255,255,255,0.22)' : 'rgba(255,255,255,0.42)');

    var tex = new THREE.CanvasTexture(canvas);
    if (THREE.SRGBColorSpace) tex.colorSpace = THREE.SRGBColorSpace;
    return tex;
  }

  function createKeyboardTexture(THREE) {
    var canvas = document.createElement('canvas');
    canvas.width = 1024;
    canvas.height = 640;
    var ctx = canvas.getContext('2d');
    ctx.fillStyle = '#1b1e25';
    ctx.fillRect(0, 0, 1024, 640);

    // Recessed keyboard well
    ctx.fillStyle = '#0d0f14';
    ctx.fillRect(118, 42, 788, 306);

    // Keycaps grid (6 rows)
    var rows = [14, 14, 14, 13, 12, 8];
    var y = 54;
    for (var r = 0; r < rows.length; r++) {
      var cols = rows[r];
      var rowH = r === 0 ? 34 : 44;
      var gap = 8;
      var totalW = 764;
      var keyW = (totalW - gap * (cols - 1)) / cols;
      for (var c = 0; c < cols; c++) {
        var kx = 130 + c * (keyW + gap);
        ctx.fillStyle = '#181b22';
        ctx.fillRect(kx, y, keyW, rowH);
        ctx.strokeStyle = 'rgba(255,255,255,0.08)';
        ctx.lineWidth = 1;
        ctx.strokeRect(kx + 0.5, y + 0.5, keyW - 1, rowH - 1);
      }
      y += rowH + 8;
    }

    // Speaker grilles left & right
    ctx.fillStyle = 'rgba(0,0,0,0.55)';
    for (var sy = 56; sy < 330; sy += 9) {
      for (var sx = 46; sx < 98; sx += 9) {
        ctx.fillRect(sx, sy, 3, 3);
        ctx.fillRect(926 + (sx - 46), sy, 3, 3);
      }
    }

    // Force Touch Trackpad
    ctx.fillStyle = '#161920';
    ctx.fillRect(326, 376, 372, 232);
    ctx.strokeStyle = 'rgba(255,255,255,0.09)';
    ctx.lineWidth = 2;
    ctx.strokeRect(326, 376, 372, 232);

    var tex = new THREE.CanvasTexture(canvas);
    if (THREE.SRGBColorSpace) tex.colorSpace = THREE.SRGBColorSpace;
    return tex;
  }

  function createStudioEnvironment(THREE, renderer) {
    if (!THREE.PMREMGenerator) return null;
    var pmrem = new THREE.PMREMGenerator(renderer);
    var envScene = new THREE.Scene();
    envScene.background = new THREE.Color(0x0f1117);

    // Overhead warm champagne softbox
    var topBox = new THREE.Mesh(
      new THREE.PlaneGeometry(14, 14),
      new THREE.MeshBasicMaterial({ color: 0xffe9b3, side: THREE.DoubleSide })
    );
    topBox.position.set(0, 7, 1);
    topBox.rotation.x = Math.PI / 2;
    envScene.add(topBox);

    // Left cool titanium rim strip
    var leftStrip = new THREE.Mesh(
      new THREE.PlaneGeometry(3, 12),
      new THREE.MeshBasicMaterial({ color: 0xcbd8f5, side: THREE.DoubleSide })
    );
    leftStrip.position.set(-7, 2, 2);
    leftStrip.rotation.y = Math.PI / 2;
    envScene.add(leftStrip);

    // Right warm champagne rim strip
    var rightStrip = new THREE.Mesh(
      new THREE.PlaneGeometry(3, 12),
      new THREE.MeshBasicMaterial({ color: 0xf4d482, side: THREE.DoubleSide })
    );
    rightStrip.position.set(7, 2, 2);
    rightStrip.rotation.y = -Math.PI / 2;
    envScene.add(rightStrip);

    // Front soft fill panel
    var frontFill = new THREE.Mesh(
      new THREE.PlaneGeometry(10, 6),
      new THREE.MeshBasicMaterial({ color: 0x4b5263, side: THREE.DoubleSide })
    );
    frontFill.position.set(0, 1.5, 8);
    frontFill.rotation.y = Math.PI;
    envScene.add(frontFill);

    var rt = pmrem.fromScene(envScene, 0.04);
    pmrem.dispose();
    return rt.texture;
  }

  function buildTitaniumPlinth(THREE) {
    var group = new THREE.Group();

    // Chamfered brushed dark titanium pedestal block
    var shape = createRoundedRectShape(THREE, 3.05, 2.35, 0.24);
    var extrude = new THREE.ExtrudeGeometry(shape, {
      depth: 0.34,
      bevelEnabled: true,
      bevelThickness: 0.045,
      bevelSize: 0.045,
      bevelSegments: 4,
      curveSegments: 18
    });
    extrude.center();

    var titaniumMat = new THREE.MeshStandardMaterial({
      color: 0x252831,
      metalness: 0.86,
      roughness: 0.32
    });
    var plinthMesh = new THREE.Mesh(extrude, titaniumMat);
    plinthMesh.rotation.x = Math.PI / 2;
    group.add(plinthMesh);

    // Gleaming Champagne Gold Top Bevel Rim
    var rimShape = createRoundedRectShape(THREE, 3.07, 2.37, 0.24);
    var hole = createRoundedRectShape(THREE, 2.97, 2.27, 0.2);
    rimShape.holes.push(hole);
    var rimGeo = new THREE.ExtrudeGeometry(rimShape, {
      depth: 0.018,
      bevelEnabled: false,
      curveSegments: 18
    });
    rimGeo.center();
    var goldMat = new THREE.MeshStandardMaterial({
      color: 0xe5c158,
      metalness: 0.95,
      roughness: 0.18,
      emissive: 0x402f08,
      emissiveIntensity: 0.35
    });
    var rimMesh = new THREE.Mesh(rimGeo, goldMat);
    rimMesh.rotation.x = Math.PI / 2;
    rimMesh.position.y = 0.21;
    group.add(rimMesh);

    // Subtle soft contact shadow decal on top deck
    var shCanvas = document.createElement('canvas');
    shCanvas.width = 256;
    shCanvas.height = 256;
    var sctx = shCanvas.getContext('2d');
    var sg = sctx.createRadialGradient(128, 128, 12, 128, 128, 118);
    sg.addColorStop(0, 'rgba(0,0,0,0.78)');
    sg.addColorStop(0.55, 'rgba(0,0,0,0.32)');
    sg.addColorStop(1, 'rgba(0,0,0,0)');
    sctx.fillStyle = sg;
    sctx.fillRect(0, 0, 256, 256);
    var shTex = new THREE.CanvasTexture(shCanvas);
    var shMesh = new THREE.Mesh(
      new THREE.PlaneGeometry(2.3, 1.75),
      new THREE.MeshBasicMaterial({ map: shTex, transparent: true, depthWrite: false })
    );
    shMesh.rotation.x = -Math.PI / 2;
    shMesh.position.y = 0.222;
    group.add(shMesh);

    group.position.y = -1.24;
    return group;
  }

  function buildIPhoneModel(THREE, cfg) {
    var group = new THREE.Group();
    var w = 1.18;
    var h = 2.42;
    var d = 0.135;

    // 1. CNC Grade-5 Titanium Chassis
    var shape = createRoundedRectShape(THREE, w, h, 0.21);
    var bodyGeo = new THREE.ExtrudeGeometry(shape, {
      depth: d,
      bevelEnabled: true,
      bevelThickness: 0.022,
      bevelSize: 0.018,
      bevelSegments: 5,
      curveSegments: 22
    });
    bodyGeo.center();

    var railMat = new THREE.MeshStandardMaterial({
      color: new THREE.Color(cfg.railHex),
      metalness: 0.88,
      roughness: 0.26
    });
    var bodyMesh = new THREE.Mesh(bodyGeo, railMat);
    group.add(bodyMesh);

    // 2. Front Luminous OLED Screen + Glass
    var screenTex = createScreenTexture(THREE, cfg);
    var screenShape = createRoundedRectShape(THREE, w - 0.065, h - 0.065, 0.18);
    var screenGeo = new THREE.ShapeGeometry(screenShape, 20);
    // Normalize UVs [0..1]
    var pos = screenGeo.attributes.position;
    var uvs = new Float32Array(pos.count * 2);
    for (var i = 0; i < pos.count; i++) {
      uvs[i * 2] = (pos.getX(i) / (w - 0.065)) + 0.5;
      uvs[i * 2 + 1] = (pos.getY(i) / (h - 0.065)) + 0.5;
    }
    screenGeo.setAttribute('uv', new THREE.BufferAttribute(uvs, 2));

    var screenMat = new THREE.MeshStandardMaterial({
      map: screenTex,
      roughness: 0.08,
      metalness: 0.08,
      emissiveMap: screenTex,
      emissive: new THREE.Color(0xffffff),
      emissiveIntensity: 0.55
    });
    var screenMesh = new THREE.Mesh(screenGeo, screenMat);
    screenMesh.position.z = d / 2 + 0.0235;
    group.add(screenMesh);

    // 3. Matte Textured Back Glass Panel with Apple Logo
    var backTex = createBackGlassTexture(THREE, cfg);
    var backGeo = screenGeo.clone();
    var backMat = new THREE.MeshStandardMaterial({
      map: backTex,
      roughness: 0.42,
      metalness: 0.28
    });
    var backMesh = new THREE.Mesh(backGeo, backMat);
    backMesh.rotation.y = Math.PI;
    backMesh.position.z = -(d / 2 + 0.0235);
    group.add(backMesh);

    // 4. Pro Camera Island / Plateau (Rear, -Z side)
    var islandW = cfg.is17Pro ? (w - 0.16) : 0.56;
    var islandH = cfg.is17Pro ? 0.54 : 0.56;
    var islandShape = createRoundedRectShape(THREE, islandW, islandH, 0.12);
    var islandGeo = new THREE.ExtrudeGeometry(islandShape, {
      depth: 0.042,
      bevelEnabled: true,
      bevelThickness: 0.01,
      bevelSize: 0.01,
      bevelSegments: 3,
      curveSegments: 14
    });
    islandGeo.center();
    var islandMat = new THREE.MeshStandardMaterial({
      color: new THREE.Color(cfg.bodyHex),
      metalness: 0.62,
      roughness: 0.22
    });
    var islandMesh = new THREE.Mesh(islandGeo, islandMat);
    islandMesh.position.set(cfg.is17Pro ? 0 : 0.24, h / 2 - 0.38, -(d / 2 + 0.044));
    group.add(islandMesh);

    // 3D Pro Optical Camera Lenses
    var ringMat = new THREE.MeshStandardMaterial({
      color: new THREE.Color(cfg.railHex),
      metalness: 0.94,
      roughness: 0.16
    });
    var lensGlassMat = new THREE.MeshStandardMaterial({
      color: 0x0b1020,
      metalness: 0.45,
      roughness: 0.05
    });
    var opticMat = new THREE.MeshStandardMaterial({
      color: 0x1e3a8a,
      metalness: 0.9,
      roughness: 0.08
    });

    function addLens(lx, ly, radius) {
      var lg = new THREE.Group();
      var barrel = new THREE.Mesh(new THREE.CylinderGeometry(radius, radius * 1.04, 0.055, 28), ringMat);
      barrel.rotation.x = Math.PI / 2;
      lg.add(barrel);

      var glass = new THREE.Mesh(new THREE.CylinderGeometry(radius * 0.82, radius * 0.82, 0.06, 24), lensGlassMat);
      glass.rotation.x = Math.PI / 2;
      lg.add(glass);

      var pupil = new THREE.Mesh(new THREE.CylinderGeometry(radius * 0.42, radius * 0.42, 0.064, 20), opticMat);
      pupil.rotation.x = Math.PI / 2;
      lg.add(pupil);

      lg.position.set(lx, ly, -(d / 2 + 0.072));
      group.add(lg);
    }

    var cxBase = cfg.is17Pro ? 0.24 : 0.24;
    var cyTop = h / 2 - 0.25;
    if (cfg.isSingleCam) {
      addLens(cxBase + 0.11, cyTop - 0.12, 0.115);
    } else if (cfg.isDualCam) {
      addLens(cxBase + 0.11, cyTop - 0.02, 0.11);
      addLens(cxBase + 0.11, cyTop - 0.27, 0.11);
    } else {
      addLens(cxBase + 0.12, cyTop - 0.01, 0.115);
      addLens(cxBase + 0.12, cyTop - 0.26, 0.115);
      addLens(cxBase - 0.12, cyTop - 0.135, 0.115);
    }

    // Flash & LiDAR scanner dots
    var flashMesh = new THREE.Mesh(
      new THREE.CylinderGeometry(0.042, 0.042, 0.02, 16),
      new THREE.MeshStandardMaterial({ color: 0xfef3c7, roughness: 0.25, metalness: 0.2, emissive: 0x453411, emissiveIntensity: 0.4 })
    );
    flashMesh.rotation.x = Math.PI / 2;
    flashMesh.position.set(cfg.is17Pro ? -0.32 : (cxBase - 0.12), cyTop + 0.02, -(d / 2 + 0.062));
    group.add(flashMesh);

    var lidarMesh = new THREE.Mesh(
      new THREE.CylinderGeometry(0.04, 0.04, 0.02, 16),
      new THREE.MeshStandardMaterial({ color: 0x090b10, roughness: 0.15, metalness: 0.6 })
    );
    lidarMesh.rotation.x = Math.PI / 2;
    lidarMesh.position.set(cfg.is17Pro ? -0.32 : (cxBase - 0.12), cyTop - 0.26, -(d / 2 + 0.062));
    group.add(lidarMesh);

    // 5. Physical CNC Side Buttons + Bottom USB-C Port
    var btnMat = new THREE.MeshStandardMaterial({ color: new THREE.Color(cfg.railHex), metalness: 0.92, roughness: 0.2 });
    var powerBtn = new THREE.Mesh(new THREE.BoxGeometry(0.03, 0.34, 0.042), btnMat);
    powerBtn.position.set(w / 2 + 0.016, 0.24, 0);
    group.add(powerBtn);

    var volUp = new THREE.Mesh(new THREE.BoxGeometry(0.03, 0.2, 0.042), btnMat);
    volUp.position.set(-(w / 2 + 0.016), 0.36, 0);
    group.add(volUp);

    var volDn = new THREE.Mesh(new THREE.BoxGeometry(0.03, 0.2, 0.042), btnMat);
    volDn.position.set(-(w / 2 + 0.016), 0.1, 0);
    group.add(volDn);

    var actionBtn = new THREE.Mesh(new THREE.BoxGeometry(0.03, 0.11, 0.042), btnMat);
    actionBtn.position.set(-(w / 2 + 0.016), 0.58, 0);
    group.add(actionBtn);

    var usbc = new THREE.Mesh(new THREE.BoxGeometry(0.18, 0.022, 0.056), new THREE.MeshStandardMaterial({ color: 0x08090c, roughness: 0.5 }));
    usbc.position.set(0, -(h / 2 + 0.014), 0);
    group.add(usbc);

    group.position.y = 0.26;
    return group;
  }

  function buildMacBookModel(THREE, cfg) {
    var group = new THREE.Group();
    var baseW = 2.46;
    var baseD = 1.72;
    var baseH = 0.085;

    var aluMat = new THREE.MeshStandardMaterial({
      color: new THREE.Color(cfg.bodyHex),
      metalness: 0.86,
      roughness: 0.28
    });

    // 1. Machined Unibody Base
    var baseShape = createRoundedRectShape(THREE, baseW, baseD, 0.11);
    var baseGeo = new THREE.ExtrudeGeometry(baseShape, {
      depth: baseH,
      bevelEnabled: true,
      bevelThickness: 0.016,
      bevelSize: 0.016,
      bevelSegments: 4,
      curveSegments: 16
    });
    baseGeo.center();
    var baseMesh = new THREE.Mesh(baseGeo, aluMat);
    baseMesh.rotation.x = Math.PI / 2;
    group.add(baseMesh);

    // 2. Keyboard & Trackpad Deck Texture
    var kbTex = createKeyboardTexture(THREE);
    var kbMesh = new THREE.Mesh(
      new THREE.PlaneGeometry(baseW - 0.12, baseD - 0.12),
      new THREE.MeshStandardMaterial({ map: kbTex, roughness: 0.55, metalness: 0.3 })
    );
    kbMesh.rotation.x = -Math.PI / 2;
    kbMesh.position.y = baseH / 2 + 0.0175;
    group.add(kbMesh);

    // 3. Hinge Bar
    var hinge = new THREE.Mesh(
      new THREE.CylinderGeometry(0.036, 0.036, baseW * 0.68, 16),
      new THREE.MeshStandardMaterial({ color: 0x0c0e13, metalness: 0.6, roughness: 0.4 })
    );
    hinge.rotation.z = Math.PI / 2;
    hinge.position.set(0, baseH / 2 + 0.02, -baseD / 2 + 0.08);
    group.add(hinge);

    // 4. Display Lid Assembly (pivoted at rear hinge, opened 108 degrees)
    var lidPivot = new THREE.Group();
    lidPivot.position.set(0, baseH / 2 + 0.02, -baseD / 2 + 0.08);
    lidPivot.rotation.x = -0.26; // Open ~105°

    var lidH = 1.62;
    var lidShape = createRoundedRectShape(THREE, baseW, lidH, 0.09);
    var lidGeo = new THREE.ExtrudeGeometry(lidShape, {
      depth: 0.036,
      bevelEnabled: true,
      bevelThickness: 0.008,
      bevelSize: 0.008,
      bevelSegments: 3,
      curveSegments: 16
    });
    lidGeo.center();
    var lidMesh = new THREE.Mesh(lidGeo, aluMat);
    lidMesh.position.set(0, lidH / 2, 0);
    lidPivot.add(lidMesh);

    // Liquid Retina XDR Screen inside lid
    var screenTex = createScreenTexture(THREE, cfg);
    var screenMesh = new THREE.Mesh(
      new THREE.PlaneGeometry(baseW - 0.14, lidH - 0.14),
      new THREE.MeshStandardMaterial({
        map: screenTex,
        roughness: 0.08,
        metalness: 0.1,
        emissiveMap: screenTex,
        emissive: new THREE.Color(0xffffff),
        emissiveIntensity: 0.58
      })
    );
    screenMesh.position.set(0, lidH / 2, 0.027);
    lidPivot.add(screenMesh);

    // Outer Lid Mirror Apple Logo
    var logoCanvas = document.createElement('canvas');
    logoCanvas.width = 512;
    logoCanvas.height = 340;
    var lctx = logoCanvas.getContext('2d');
    lctx.fillStyle = cfg.bodyHex;
    lctx.fillRect(0, 0, 512, 340);
    drawAppleLogo(lctx, 256, 170, 1.05, cfg.theme === 'obsidian' ? 'rgba(255,255,255,0.22)' : 'rgba(255,255,255,0.52)');
    var logoTex = new THREE.CanvasTexture(logoCanvas);
    if (THREE.SRGBColorSpace) logoTex.colorSpace = THREE.SRGBColorSpace;
    var outerLid = new THREE.Mesh(
      new THREE.PlaneGeometry(baseW - 0.16, lidH - 0.16),
      new THREE.MeshStandardMaterial({ map: logoTex, metalness: 0.85, roughness: 0.25 })
    );
    outerLid.rotation.y = Math.PI;
    outerLid.position.set(0, lidH / 2, -0.027);
    lidPivot.add(outerLid);

    group.add(lidPivot);
    group.position.set(0, -0.92, 0.14);
    return group;
  }

  function buildIPadModel(THREE, cfg) {
    var group = new THREE.Group();
    var w = 2.32;
    var h = 1.72;
    var d = 0.072;

    var shape = createRoundedRectShape(THREE, w, h, 0.14);
    var bodyGeo = new THREE.ExtrudeGeometry(shape, {
      depth: d,
      bevelEnabled: true,
      bevelThickness: 0.012,
      bevelSize: 0.012,
      bevelSegments: 4,
      curveSegments: 18
    });
    bodyGeo.center();

    var aluMat = new THREE.MeshStandardMaterial({
      color: new THREE.Color(cfg.bodyHex),
      metalness: 0.88,
      roughness: 0.24
    });
    group.add(new THREE.Mesh(bodyGeo, aluMat));

    // Tandem OLED Front Screen
    var screenTex = createScreenTexture(THREE, cfg);
    var screenMesh = new THREE.Mesh(
      new THREE.PlaneGeometry(w - 0.16, h - 0.16),
      new THREE.MeshStandardMaterial({
        map: screenTex,
        roughness: 0.07,
        metalness: 0.1,
        emissiveMap: screenTex,
        emissive: new THREE.Color(0xffffff),
        emissiveIntensity: 0.62
      })
    );
    screenMesh.position.z = d / 2 + 0.0135;
    group.add(screenMesh);

    // Back Metallic Panel + Apple Logo
    var backCanvas = document.createElement('canvas');
    backCanvas.width = 512;
    backCanvas.height = 384;
    var bctx = backCanvas.getContext('2d');
    bctx.fillStyle = cfg.bodyHex;
    bctx.fillRect(0, 0, 512, 384);
    drawAppleLogo(bctx, 256, 192, 1.0, cfg.theme === 'obsidian' ? 'rgba(255,255,255,0.22)' : 'rgba(255,255,255,0.48)');
    var backTex = new THREE.CanvasTexture(backCanvas);
    if (THREE.SRGBColorSpace) backTex.colorSpace = THREE.SRGBColorSpace;
    var backMesh = new THREE.Mesh(
      new THREE.PlaneGeometry(w - 0.14, h - 0.14),
      new THREE.MeshStandardMaterial({ map: backTex, metalness: 0.84, roughness: 0.28 })
    );
    backMesh.rotation.y = Math.PI;
    backMesh.position.z = -(d / 2 + 0.0135);
    group.add(backMesh);

    // Rear Camera Module
    var camIsland = new THREE.Mesh(
      new THREE.BoxGeometry(0.32, 0.32, 0.036),
      new THREE.MeshStandardMaterial({ color: 0x111318, metalness: 0.7, roughness: 0.2 })
    );
    camIsland.position.set(w / 2 - 0.28, h / 2 - 0.28, -(d / 2 + 0.022));
    group.add(camIsland);

    var lens = new THREE.Mesh(
      new THREE.CylinderGeometry(0.068, 0.068, 0.046, 20),
      new THREE.MeshStandardMaterial({ color: 0x1e293b, metalness: 0.9, roughness: 0.1 })
    );
    lens.rotation.x = Math.PI / 2;
    lens.position.set(w / 2 - 0.22, h / 2 - 0.22, -(d / 2 + 0.032));
    group.add(lens);

    group.position.y = 0.02;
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
    var rafId = 0;

    // Orbit physics state (radians)
    var targetYaw = -0.42;
    var currentYaw = -0.42;
    var targetPitch = 0.14;
    var currentPitch = 0.14;
    var targetZoom = 4.6;
    var currentZoom = 4.6;
    var autoSpin = true;
    var isDragging = false;
    var lastX = 0;
    var lastY = 0;
    var velocityYaw = 0;
    var currentMeta = initialMeta || {};

    // Build clean HUD shell inside container
    container.innerHTML =
      '<div class="shop-360-viewport">' +
        '<div class="shop-360-loading"><span class="shop-360-spinner"></span><span>Đang khởi tạo mô hình 3D 360°...</span></div>' +
        '<canvas class="shop-360-canvas"></canvas>' +
        '<div class="shop-360-hud-top">' +
          '<span class="shop-360-badge"><span class="shop-360-pulse"></span><span>3D 360°</span><strong class="js-360-deg shop-num">336°</strong></span>' +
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
        productGroup = buildMacBookModel(THREE, cfg);
        targetZoom = 4.9;
      } else if (cfg.type === 'ipad') {
        productGroup = buildIPadModel(THREE, cfg);
        targetZoom = 4.65;
      } else {
        productGroup = buildIPhoneModel(THREE, cfg);
        targetZoom = 4.45;
      }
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
          targetYaw += 0.0065;
        }
      }

      currentYaw += (targetYaw - currentYaw) * 0.12;
      currentPitch += (targetPitch - currentPitch) * 0.12;
      currentZoom += (targetZoom - currentZoom) * 0.12;

      turntableRoot.rotation.y = currentYaw;
      turntableRoot.rotation.x = currentPitch;
      camera.position.z = currentZoom;
      camera.lookAt(0, -0.05, 0);

      if (degEl) {
        var deg = Math.round(((currentYaw * 180 / Math.PI) % 360 + 360) % 360);
        degEl.textContent = deg + '°';
      }

      renderer.render(scene, camera);
    }

    // Bind pure click-drag / touch-swipe (ZERO hover distortion!)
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
        targetZoom = Math.max(3.1, targetZoom - 0.45);
      });
    }
    if (zoomOutBtn) {
      zoomOutBtn.addEventListener('click', function () {
        targetZoom = Math.min(6.4, targetZoom + 0.45);
      });
    }
    if (resetBtn) {
      resetBtn.addEventListener('click', function () {
        targetYaw = -0.42;
        targetPitch = 0.14;
        targetZoom = 4.6;
        velocityYaw = 0;
      });
    }
    snapBtns.forEach(function (btn) {
      btn.addEventListener('click', function () {
        var yaw = parseFloat(btn.getAttribute('data-yaw') || '0');
        autoSpin = false;
        if (autoBtn) autoBtn.classList.remove('is-active');
        velocityYaw = 0;
        // Shortest angular path around current revolution
        var twoPi = Math.PI * 2;
        var baseRev = Math.round((targetYaw - yaw) / twoPi) * twoPi;
        targetYaw = baseRev + yaw;
        targetPitch = 0.1;
      });
    });

    var resizeHandler = function () { resize(); };
    window.addEventListener('resize', resizeHandler);

    // Boot Three.js asynchronously
    loadThreeJs().then(function (THREE) {
      if (destroyed) return;
      try {
        renderer = new THREE.WebGLRenderer({ canvas: canvas, antialias: true, alpha: true, powerPreference: 'high-performance' });
        renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));
        if (THREE.ACESFilmicToneMapping) {
          renderer.toneMapping = THREE.ACESFilmicToneMapping;
          renderer.toneMappingExposure = 1.18;
        }
        scene = new THREE.Scene();
        camera = new THREE.PerspectiveCamera(34, 1.35, 0.1, 50);
        camera.position.set(0, 0.48, currentZoom);

        var envTex = createStudioEnvironment(THREE, renderer);
        if (envTex) scene.environment = envTex;

        // Executive Champagne & Cool Titanium Studio Lighting
        scene.add(new THREE.AmbientLight(0xffffff, 0.48));
        var keyLight = new THREE.DirectionalLight(0xffe8b5, 1.65);
        keyLight.position.set(3.2, 5.2, 4.4);
        scene.add(keyLight);

        var rimLeft = new THREE.DirectionalLight(0x9ec5fe, 0.95);
        rimLeft.position.set(-4.5, 2.2, -2.5);
        scene.add(rimLeft);

        var rimRight = new THREE.DirectionalLight(0xe5c158, 1.05);
        rimRight.position.set(4.2, 1.5, -3.2);
        scene.add(rimRight);

        turntableRoot = new THREE.Group();
        plinthGroup = buildTitaniumPlinth(THREE);
        turntableRoot.add(plinthGroup);
        setProductMesh(THREE, currentMeta);
        scene.add(turntableRoot);

        resize();
        if (loadingEl) loadingEl.classList.add('d-none');
        animate();
      } catch (err) {
        if (loadingEl) {
          loadingEl.innerHTML = '<span>Trình duyệt không hỗ trợ WebGL 3D. Vui lòng thử trình duyệt khác.</span>';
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

  window.Shop360Viewer = {
    mount: create360Instance,
    preload: loadThreeJs
  };
})();
