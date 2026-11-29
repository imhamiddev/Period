/* Luna "خونه‌مون": cartoon low-poly 3D room (three.js r149, no extra assets).
 * Kotlin <-> JS:  JS calls Android.post(json);  Kotlin calls House.init / setState / place / rotate / store / ...
 * Everything in the scene is built from primitives, so the whole game is a few files. */
(function () {
  'use strict';
  var T = THREE;
  var R = 8;            // room is R x R cells (1 cell = 1 unit), walls at z=0 (back) and x=0 (left)
  var WALL_H = 4;

  function post(o) {
    try {
      var s = JSON.stringify(o);
      if (window.Android && window.Android.post) window.Android.post(s);
      else if (window.__post) window.__post(o);
    } catch (e) { /* ignore */ }
  }

  // ------------------------------------------------------------------ small helpers
  var matCache = {}, geoCache = {};
  function M(c, o) {
    var k = c + (o ? JSON.stringify(o) : '');
    if (!matCache[k]) matCache[k] = new T.MeshStandardMaterial(Object.assign({ color: c, roughness: 0.78, metalness: 0 }, o || {}));
    return matCache[k];
  }
  function shade(c, amt) { return new T.Color(c).offsetHSL(0, 0, amt).getStyle(); }

  /** Box with rounded (bevelled) edges: exactly w x h x d. */
  function rboxGeo(w, h, d, r) {
    var k = [w, h, d, r].join(',');
    if (geoCache[k]) return geoCache[k];
    r = Math.max(0.004, Math.min(r, w / 2 - 0.001, h / 2 - 0.001, d / 2 - 0.001));
    var ww = w - 2 * r, hh = h - 2 * r, dd = Math.max(0.001, d - 2 * r);
    var s = new T.Shape();
    s.moveTo(-ww / 2, -hh / 2); s.lineTo(ww / 2, -hh / 2); s.lineTo(ww / 2, hh / 2); s.lineTo(-ww / 2, hh / 2); s.closePath();
    var g = new T.ExtrudeGeometry(s, { depth: dd, bevelEnabled: true, bevelThickness: r, bevelSize: r, bevelSegments: 2, curveSegments: 2 });
    g.translate(0, 0, -dd / 2);
    geoCache[k] = g;
    return g;
  }
  function put(g, m, x, y, z, shadow) {
    m.position.set(x || 0, y || 0, z || 0);
    m.castShadow = shadow !== false; m.receiveShadow = true;
    g.add(m); return m;
  }
  function rb(g, w, h, d, c, x, y, z, r, o) { return put(g, new T.Mesh(rboxGeo(w, h, d, r == null ? 0.05 : r), M(c, o)), x, y, z); }
  function cy(g, rt, rbt, h, c, x, y, z, seg, o) { return put(g, new T.Mesh(new T.CylinderGeometry(rt, rbt, h, seg || 20), M(c, o)), x, y, z); }
  function sp(g, r, c, x, y, z, sx, sy, sz, o) {
    var m = put(g, new T.Mesh(new T.SphereGeometry(r, 18, 14), M(c, o)), x, y, z);
    m.scale.set(sx || 1, sy || 1, sz || 1); return m;
  }
  function cone(g, r, h, c, x, y, z, seg, o) { return put(g, new T.Mesh(new T.ConeGeometry(r, h, seg || 12), M(c, o)), x, y, z); }
  /** Flat disc that faces +z (for wall art). */
  function disc(g, r, c, x, y, z, o) {
    var m = put(g, new T.Mesh(new T.CylinderGeometry(r, r, 0.02, 28), M(c, o)), x, y, z, false);
    m.rotation.x = Math.PI / 2; return m;
  }
  function rng(seed) { var s = seed || 1; return function () { s = (s * 16807) % 2147483647; return (s - 1) / 2147483646; }; }
  var WOOD = '#d7a86e', WOOD_D = '#a1887f';
  function heartGeo(depth) {
    var s = new T.Shape();
    s.moveTo(0.25, 0.25); s.bezierCurveTo(0.25, 0.25, 0.2, 0, 0, 0); s.bezierCurveTo(-0.3, 0, -0.3, 0.35, -0.3, 0.35);
    s.bezierCurveTo(-0.3, 0.55, -0.1, 0.77, 0.25, 0.95); s.bezierCurveTo(0.6, 0.77, 0.8, 0.55, 0.8, 0.35);
    s.bezierCurveTo(0.8, 0.35, 0.8, 0, 0.5, 0); s.bezierCurveTo(0.35, 0, 0.25, 0.25, 0.25, 0.25);
    var g = new T.ExtrudeGeometry(s, { depth: depth, bevelEnabled: true, bevelThickness: 0.02, bevelSize: 0.02, bevelSegments: 2, curveSegments: 10 });
    g.translate(-0.25, -0.475, -depth / 2);
    g.rotateZ(Math.PI); // the path is drawn tip-up
    return g;
  }

  // ------------------------------------------------------------------ furniture builders
  // Every builder fills group g. Origin = centre of the footprint on the floor (wall items: on the wall surface, +z points into the room).
  var B = {};

  B.sofa = function (g, o) {
    var c = o.c, dk = shade(c, -0.1), lt = shade(c, 0.07);
    rb(g, 2.9, 0.38, 0.9, c, 0, 0.32, 0.03, 0.08);
    rb(g, 2.9, 0.78, 0.28, c, 0, 0.8, -0.33, 0.1);
    rb(g, 0.3, 0.64, 0.9, dk, -1.3, 0.58, 0.03, 0.1);
    rb(g, 0.3, 0.64, 0.9, dk, 1.3, 0.58, 0.03, 0.1);
    rb(g, 1.15, 0.22, 0.66, lt, -0.58, 0.6, 0.12, 0.09);
    rb(g, 1.15, 0.22, 0.66, lt, 0.58, 0.6, 0.12, 0.09);
    var b1 = rb(g, 1.1, 0.5, 0.2, lt, -0.58, 0.86, -0.12, 0.09); b1.rotation.x = -0.18;
    var b2 = rb(g, 1.1, 0.5, 0.2, lt, 0.58, 0.86, -0.12, 0.09); b2.rotation.x = -0.18;
    [[-1.3, -0.33], [1.3, -0.33], [-1.3, 0.38], [1.3, 0.38]].forEach(function (p) { cy(g, 0.05, 0.04, 0.14, '#8d6e63', p[0], 0.07, p[1]); });
    var pl = rb(g, 0.38, 0.38, 0.14, '#fff59d', -1.0, 0.82, 0.12, 0.07); pl.rotation.z = 0.35; pl.rotation.x = -0.2;
  };

  B.armchair = function (g, o) {
    var c = o.c, dk = shade(c, -0.1), lt = shade(c, 0.07);
    rb(g, 0.9, 0.35, 0.85, c, 0, 0.32, 0.03, 0.08);
    rb(g, 0.9, 0.78, 0.26, c, 0, 0.8, -0.3, 0.1);
    rb(g, 0.2, 0.56, 0.82, dk, -0.4, 0.55, 0.04, 0.08);
    rb(g, 0.2, 0.56, 0.82, dk, 0.4, 0.55, 0.04, 0.08);
    rb(g, 0.6, 0.2, 0.55, lt, 0, 0.58, 0.1, 0.08);
    [[-0.38, -0.3], [0.38, -0.3], [-0.38, 0.36], [0.38, 0.36]].forEach(function (p) { cy(g, 0.04, 0.03, 0.14, '#8d6e63', p[0], 0.07, p[1]); });
  };

  B.beanbag = function (g, o) {
    sp(g, 0.46, o.c, 0, 0.34, 0, 1, 0.78, 1);
    sp(g, 0.34, shade(o.c, 0.06), 0, 0.62, -0.02, 1, 0.5, 1);
  };

  B.coffee_table = function (g) {
    rb(g, 1.8, 0.12, 0.8, WOOD, 0, 0.5, 0, 0.05);
    [[-0.8, -0.3], [0.8, -0.3], [-0.8, 0.3], [0.8, 0.3]].forEach(function (p) { cy(g, 0.05, 0.04, 0.46, WOOD_D, p[0], 0.23, p[1]); });
    rb(g, 1.6, 0.05, 0.6, WOOD_D, 0, 0.18, 0, 0.02);
    cy(g, 0.07, 0.06, 0.12, '#ffffff', -0.5, 0.62, 0.1);
    rb(g, 0.34, 0.05, 0.26, '#64b5f6', 0.3, 0.59, 0.0, 0.02);
    rb(g, 0.3, 0.05, 0.22, '#f06292', 0.3, 0.64, 0.0, 0.02);
    cy(g, 0.06, 0.09, 0.22, '#80cbc4', 0.65, 0.68, -0.15);
    sp(g, 0.1, '#ff8a80', 0.65, 0.86, -0.15);
  };

  B.tv_stand = function (g) {
    rb(g, 2.9, 0.55, 0.7, '#8d6e63', 0, 0.3, 0, 0.06);
    rb(g, 0.02, 0.45, 0.02, '#5d4037', -0.5, 0.3, 0.36, 0.005);
    rb(g, 0.02, 0.45, 0.02, '#5d4037', 0.5, 0.3, 0.36, 0.005);
    rb(g, 0.3, 0.05, 0.03, '#ffcc80', -0.7, 0.4, 0.37, 0.01);
    rb(g, 0.3, 0.05, 0.03, '#ffcc80', 0.7, 0.4, 0.37, 0.01);
    cy(g, 0.05, 0.05, 0.3, '#37474f', 0, 0.72, 0);
    rb(g, 0.5, 0.04, 0.25, '#37474f', 0, 0.6, 0, 0.01);
    rb(g, 2.1, 1.2, 0.1, '#263238', 0, 1.38, 0, 0.04);
    var scr = rb(g, 1.95, 1.05, 0.02, '#4fc3f7', 0, 1.38, 0.055, 0.01, { emissive: '#29b6f6', emissiveIntensity: 0.5 });
    scr.material = scr.material.clone();
    rb(g, 0.5, 0.06, 0.1, '#455a64', -1.2, 0.62, 0.1, 0.02);
    g.userData.anim = function (t) {
      var k = 0.5 + 0.2 * Math.sin(t * 1.3) + 0.1 * Math.sin(t * 3.1);
      scr.material.emissiveIntensity = k;
      scr.material.color.setHSL(0.55 + 0.08 * Math.sin(t * 0.4), 0.7, 0.62);
    };
  };

  B.bookshelf = function (g) {
    var r = rng(7), cols = ['#ef5350', '#42a5f5', '#ffca28', '#66bb6a', '#ab47bc', '#ff7043', '#26a69a', '#ec407a'];
    rb(g, 0.1, 2.2, 0.6, WOOD, -0.95, 1.1, 0, 0.03);
    rb(g, 0.1, 2.2, 0.6, WOOD, 0.95, 1.1, 0, 0.03);
    rb(g, 1.8, 2.2, 0.04, '#c8a27a', 0, 1.1, -0.28, 0.01);
    [0.04, 0.6, 1.15, 1.7, 2.18].forEach(function (y, si) {
      rb(g, 1.9, 0.08, 0.6, WOOD, 0, y, 0, 0.03);
      if (si > 3) return;
      var x = -0.82;
      while (x < 0.72) {
        var w = 0.1 + r() * 0.12, h = 0.32 + r() * 0.16;
        if (r() < 0.12) { x += 0.2; continue; }
        rb(g, w, h, 0.34, cols[Math.floor(r() * cols.length)], x + w / 2, y + 0.04 + h / 2, 0, 0.012);
        x += w + 0.012;
      }
    });
    sp(g, 0.09, '#ffd54f', 0.62, 1.25, 0.05);
  };

  B.floor_lamp = function (g) {
    cy(g, 0.22, 0.25, 0.06, '#546e7a', 0, 0.03, 0);
    cy(g, 0.03, 0.03, 1.7, '#78909c', 0, 0.9, 0);
    var sh = cy(g, 0.28, 0.44, 0.5, '#fff3c4', 0, 1.9, 0, 24, { emissive: '#ffe082', emissiveIntensity: 0.55 });
    g.userData.anim = function (t) { sh.material.emissiveIntensity = 0.5 + 0.05 * Math.sin(t * 2); };
    sh.material = sh.material.clone();
    g.userData.anim = function (t) { sh.material.emissiveIntensity = 0.55 + 0.05 * Math.sin(t * 2); };
  };

  B.plant_big = function (g) {
    cy(g, 0.3, 0.22, 0.42, '#e57373', 0, 0.21, 0);
    cy(g, 0.3, 0.3, 0.04, '#8d6e63', 0, 0.42, 0);
    var lv = new T.Group(); lv.position.y = 0.42; g.add(lv);
    var r = rng(11);
    for (var i = 0; i < 9; i++) {
      var a = i / 9 * Math.PI * 2, tilt = 0.35 + r() * 0.5, len = 0.8 + r() * 0.55;
      var arm = new T.Group(); arm.rotation.y = a; arm.rotation.z = tilt; lv.add(arm);
      var leaf = sp(arm, 0.17, i % 2 ? '#43a047' : '#66bb6a', 0, len / 2, 0, 0.55, len / 0.34, 0.25);
      leaf.position.y = len / 2;
    }
    sp(lv, 0.2, '#2e7d32', 0, 0.35, 0, 1, 1.6, 1);
    g.userData.anim = function (t) { lv.rotation.z = Math.sin(t * 0.9) * 0.035; lv.rotation.x = Math.cos(t * 0.7) * 0.03; };
  };

  B.plant_small = function (g) {
    cy(g, 0.2, 0.15, 0.28, '#ffcc80', 0, 0.14, 0);
    cy(g, 0.2, 0.2, 0.03, '#6d4c41', 0, 0.28, 0);
    var c = cy(g, 0.12, 0.13, 0.5, '#66bb6a', 0, 0.55, 0, 16);
    sp(g, 0.12, '#66bb6a', 0, 0.8, 0);
    var a1 = cy(g, 0.055, 0.055, 0.25, '#66bb6a', -0.19, 0.58, 0, 12); a1.rotation.z = 0.9;
    var a2 = cy(g, 0.055, 0.055, 0.22, '#66bb6a', 0.18, 0.52, 0, 12); a2.rotation.z = -0.9;
    sp(g, 0.06, '#f48fb1', 0, 0.93, 0);
  };

  B.cat = function (g, o) {
    var c = o.c, dk = shade(c, -0.15);
    var body = new T.Group(); g.add(body);
    sp(body, 0.3, c, 0, 0.27, 0, 0.95, 0.82, 1.35);
    sp(body, 0.21, c, 0, 0.52, 0.3);
    cone(body, 0.075, 0.16, c, -0.12, 0.72, 0.3, 4).rotation.z = 0.2;
    cone(body, 0.075, 0.16, c, 0.12, 0.72, 0.3, 4).rotation.z = -0.2;
    sp(body, 0.035, '#212121', -0.08, 0.55, 0.48); sp(body, 0.035, '#212121', 0.08, 0.55, 0.48);
    sp(body, 0.03, '#f48fb1', 0, 0.5, 0.52);
    rb(body, 0.05, 0.12, 0.02, dk, 0, 0.72, 0.4, 0.005);
    rb(body, 0.28, 0.04, 0.06, dk, 0, 0.42, 0.0, 0.01);
    rb(body, 0.28, 0.04, 0.06, dk, 0, 0.36, -0.15, 0.01);
    var tail = cy(body, 0.05, 0.035, 0.55, c, 0.28, 0.2, -0.28); tail.rotation.z = -0.9; tail.rotation.x = 0.6;
    g.userData.tap = function () { g.userData.jump = 0.0001; post({ t: 'meow' }); };
    g.userData.anim = function (t, dt) {
      body.scale.y = 1 + Math.sin(t * 2.2) * 0.025;
      tail.rotation.y = Math.sin(t * 2.6) * 0.5;
      if (g.userData.jump) {
        g.userData.jump += dt * 2.2;
        var k = g.userData.jump; if (k >= 1) { g.userData.jump = 0; g.position.y = 0; } else g.position.y = Math.sin(k * Math.PI) * 0.7;
      }
    };
  };

  B.bed = function (g, o) {
    var c = o.c, lt = shade(c, 0.05);
    rb(g, 1.95, 0.36, 2.9, WOOD_D, 0, 0.26, 0, 0.05);
    rb(g, 1.8, 0.32, 2.6, '#ffffff', 0, 0.6, 0.12, 0.1);
    rb(g, 1.86, 0.36, 1.55, c, 0, 0.66, 0.6, 0.12);
    rb(g, 1.86, 0.1, 0.3, lt, 0, 0.84, -0.2, 0.05);
    rb(g, 0.74, 0.22, 0.48, '#ffffff', -0.45, 0.86, -1.0, 0.1);
    rb(g, 0.74, 0.22, 0.48, '#fff8e1', 0.45, 0.86, -1.0, 0.1);
    rb(g, 2.0, 1.15, 0.14, '#8d6e63', 0, 0.9, -1.42, 0.06);
    rb(g, 1.7, 0.5, 0.05, shade('#8d6e63', 0.06), 0, 1.0, -1.34, 0.02);
    [[-0.9, 1.35], [0.9, 1.35], [-0.9, -1.35], [0.9, -1.35]].forEach(function (p) { cy(g, 0.06, 0.05, 0.12, '#6d4c41', p[0], 0.06, p[1]); });
    sp(g, 0.14, '#fff59d', 0.6, 0.92, 0.2, 1, 0.8, 1);
  };

  B.nightstand = function (g) {
    rb(g, 0.8, 0.62, 0.68, WOOD, 0, 0.34, 0, 0.05);
    rb(g, 0.66, 0.2, 0.03, '#c58f55', 0, 0.48, 0.34, 0.01);
    rb(g, 0.66, 0.2, 0.03, '#c58f55', 0, 0.2, 0.34, 0.01);
    sp(g, 0.035, '#5d4037', 0, 0.48, 0.37); sp(g, 0.035, '#5d4037', 0, 0.2, 0.37);
    cy(g, 0.1, 0.13, 0.05, '#ffffff', 0, 0.68, 0);
    cy(g, 0.02, 0.02, 0.2, '#b0bec5', 0, 0.8, 0);
    cy(g, 0.1, 0.17, 0.2, '#fff3c4', 0, 0.98, 0, 16, { emissive: '#ffe082', emissiveIntensity: 0.4 });
  };

  B.wardrobe = function (g) {
    rb(g, 1.9, 2.8, 0.85, '#f5ede0', 0, 1.4, 0, 0.06);
    rb(g, 0.9, 2.55, 0.04, '#e8d5bd', -0.46, 1.38, 0.43, 0.02);
    rb(g, 0.9, 2.55, 0.04, '#e8d5bd', 0.46, 1.38, 0.43, 0.02);
    rb(g, 0.05, 0.4, 0.05, '#8d6e63', -0.1, 1.4, 0.47, 0.01);
    rb(g, 0.05, 0.4, 0.05, '#8d6e63', 0.1, 1.4, 0.47, 0.01);
    rb(g, 1.96, 0.1, 0.9, '#d9c4a5', 0, 2.82, 0, 0.03);
    rb(g, 1.96, 0.12, 0.9, '#d9c4a5', 0, 0.06, 0, 0.03);
    heartPlate(g, 0.2, '#f48fb1', -0.46, 1.9, 0.46);
  };
  function heartPlate(g, s, c, x, y, z) {
    var m = new T.Mesh(heartGeo(0.04), M(c)); m.scale.set(s * 2.2, s * 2.2, 1); m.position.set(x, y, z); m.castShadow = true; g.add(m);
  }

  B.desk = function (g) {
    rb(g, 1.9, 0.1, 0.8, '#f5deb3', 0, 0.8, 0, 0.04);
    rb(g, 0.1, 0.78, 0.7, '#e0c590', -0.88, 0.39, 0, 0.03);
    rb(g, 0.1, 0.78, 0.7, '#e0c590', 0.88, 0.39, 0, 0.03);
    rb(g, 0.5, 0.45, 0.62, '#e0c590', 0.6, 0.55, 0, 0.03);
    rb(g, 0.42, 0.04, 0.03, '#8d6e63', 0.6, 0.55, 0.32, 0.01);
    rb(g, 0.62, 0.04, 0.42, '#cfd8dc', -0.2, 0.87, 0.08, 0.02);
    var s = rb(g, 0.62, 0.42, 0.03, '#37474f', -0.2, 1.09, -0.13, 0.015); s.rotation.x = -0.12;
    rb(g, 0.52, 0.32, 0.01, '#81d4fa', -0.2, 1.09, -0.115, 0.005, { emissive: '#4fc3f7', emissiveIntensity: 0.35 }).rotation.x = -0.12;
    cy(g, 0.06, 0.05, 0.12, '#ffab91', 0.45, 0.91, 0.18);
    cy(g, 0.01, 0.01, 0.25, '#4caf50', 0.2, 0.98, -0.2).rotation.z = 0.2;
  };

  B.desk_chair = function (g, o) {
    cy(g, 0.28, 0.28, 0.1, o.c, 0, 0.55, 0.02, 24);
    rb(g, 0.52, 0.5, 0.08, o.c, 0, 0.92, -0.24, 0.05);
    cy(g, 0.04, 0.04, 0.3, '#607d8b', 0, 0.32, 0.02);
    for (var i = 0; i < 5; i++) {
      var a = i / 5 * Math.PI * 2;
      var sp1 = rb(g, 0.34, 0.04, 0.05, '#607d8b', Math.cos(a) * 0.17, 0.14, Math.sin(a) * 0.17 + 0.02, 0.01); sp1.rotation.y = -a;
      sp(g, 0.05, '#37474f', Math.cos(a) * 0.32, 0.06, Math.sin(a) * 0.32 + 0.02);
    }
  };

  B.fridge = function (g) {
    rb(g, 0.92, 2.5, 0.86, '#eceff1', 0, 1.25, 0, 0.07);
    rb(g, 0.88, 0.04, 0.03, '#b0bec5', 0, 1.62, 0.44, 0.01);
    rb(g, 0.05, 0.5, 0.06, '#90a4ae', -0.32, 1.95, 0.47, 0.015);
    rb(g, 0.05, 0.7, 0.06, '#90a4ae', -0.32, 1.15, 0.47, 0.015);
    rb(g, 0.16, 0.16, 0.02, '#ef5350', 0.1, 2.0, 0.44, 0.01);
    rb(g, 0.16, 0.16, 0.02, '#ffee58', 0.28, 1.85, 0.44, 0.01);
    rb(g, 0.2, 0.14, 0.02, '#42a5f5', 0.12, 1.75, 0.44, 0.01);
  };

  B.counter = function (g) {
    rb(g, 2.9, 0.88, 0.78, '#ffe0b2', 0, 0.46, 0, 0.05);
    rb(g, 3.0, 0.1, 0.86, '#eceff1', 0, 0.93, 0, 0.04);
    [-1.0, 0, 1.0].forEach(function (x) { rb(g, 0.85, 0.7, 0.03, '#ffcc80', x, 0.46, 0.4, 0.01); rb(g, 0.3, 0.04, 0.04, '#8d6e63', x, 0.7, 0.43, 0.01); });
    rb(g, 0.7, 0.03, 0.5, '#b0bec5', -0.8, 0.99, 0, 0.01);
    cy(g, 0.02, 0.02, 0.28, '#90a4ae', -0.8, 1.12, -0.22);
    cy(g, 0.02, 0.02, 0.15, '#90a4ae', -0.8, 1.26, -0.14).rotation.x = Math.PI / 2;
    cy(g, 0.17, 0.17, 0.03, '#37474f', 0.75, 1.0, 0.05, 20);
    cy(g, 0.17, 0.17, 0.03, '#37474f', 1.15, 1.0, 0.05, 20);
    cy(g, 0.15, 0.15, 0.2, '#ef9a9a', 0.75, 1.12, 0.05, 20);
    cy(g, 0.15, 0.15, 0.03, '#e57373', 0.75, 1.23, 0.05, 20);
    sp(g, 0.18, '#ffffff', 0.0, 1.14, 0.1, 1, 0.65, 1);
    sp(g, 0.07, '#ff7043', 0.0, 1.28, 0.1);
  };

  B.dining_table = function (g) {
    cy(g, 0.92, 0.92, 0.1, WOOD, 0, 0.78, 0, 36);
    cy(g, 0.12, 0.2, 0.7, WOOD_D, 0, 0.4, 0, 16);
    cy(g, 0.5, 0.5, 0.06, WOOD_D, 0, 0.03, 0, 24);
    cy(g, 0.2, 0.15, 0.1, '#ffffff', 0.25, 0.88, 0.1, 20);
    sp(g, 0.07, '#ef5350', 0.2, 0.97, 0.1); sp(g, 0.07, '#ffa726', 0.3, 0.97, 0.14); sp(g, 0.07, '#9ccc65', 0.28, 0.97, 0.04);
    cy(g, 0.07, 0.09, 0.25, '#80cbc4', -0.35, 1.0, -0.2);
    sp(g, 0.11, '#f48fb1', -0.35, 1.2, -0.2); sp(g, 0.08, '#fff176', -0.28, 1.17, -0.15);
  };

  B.chair_wood = function (g) {
    rb(g, 0.56, 0.08, 0.56, WOOD, 0, 0.5, 0.02, 0.03);
    rb(g, 0.56, 0.62, 0.07, WOOD, 0, 0.86, -0.24, 0.03);
    [[-0.22, -0.22], [0.22, -0.22], [-0.22, 0.24], [0.22, 0.24]].forEach(function (p) { cy(g, 0.035, 0.03, 0.48, WOOD_D, p[0], 0.24, p[1]); });
    rb(g, 0.4, 0.04, 0.4, '#f48fb1', 0, 0.56, 0.03, 0.02);
  };

  B.rug_round = function (g, o) {
    var a = cy(g, 1.45, 1.45, 0.04, o.c2, 0, 0.02, 0, 44, { roughness: 1 }); a.castShadow = false;
    var b = cy(g, 1.22, 1.22, 0.05, o.c, 0, 0.025, 0, 44, { roughness: 1 }); b.castShadow = false;
    var c = cy(g, 0.8, 0.8, 0.06, o.c2, 0, 0.03, 0, 40, { roughness: 1 }); c.castShadow = false;
    var d = cy(g, 0.62, 0.62, 0.065, o.c, 0, 0.032, 0, 40, { roughness: 1 }); d.castShadow = false;
  };

  B.rug_rect = function (g, o) {
    rb(g, 2.9, 0.04, 1.9, o.c2, 0, 0.02, 0, 0.015, { roughness: 1 }).castShadow = false;
    rb(g, 2.62, 0.05, 1.62, o.c, 0, 0.025, 0, 0.015, { roughness: 1 }).castShadow = false;
    rb(g, 2.3, 0.06, 1.3, o.c2, 0, 0.03, 0, 0.015, { roughness: 1 }).castShadow = false;
    rb(g, 2.1, 0.065, 1.1, o.c, 0, 0.032, 0, 0.015, { roughness: 1 }).castShadow = false;
  };

  B.aquarium = function (g) {
    rb(g, 1.9, 0.72, 0.75, '#8d6e63', 0, 0.36, 0, 0.05);
    rb(g, 1.8, 0.04, 0.03, '#6d4c41', 0, 0.5, 0.38, 0.01);
    var glass = rb(g, 1.8, 0.86, 0.66, '#b3e5fc', 0, 1.17, 0, 0.04, { transparent: true, opacity: 0.28, roughness: 0.05, depthWrite: false });
    glass.castShadow = false;
    rb(g, 1.7, 0.7, 0.56, '#4fc3f7', 0, 1.12, 0, 0.03, { transparent: true, opacity: 0.4, depthWrite: false }).castShadow = false;
    rb(g, 1.7, 0.1, 0.56, '#ffe0b2', 0, 0.82, 0, 0.03);
    rb(g, 1.84, 0.06, 0.7, '#37474f', 0, 1.63, 0, 0.02);
    cone(g, 0.09, 0.4, '#66bb6a', -0.6, 1.07, -0.1, 8); cone(g, 0.07, 0.3, '#43a047', -0.5, 1.02, -0.05, 8); cone(g, 0.08, 0.35, '#66bb6a', 0.65, 1.04, -0.12, 8);
    sp(g, 0.12, '#ef9a9a', 0.2, 0.92, 0.1, 1, 0.7, 1);
    var fish = [];
    [['#ff7043', 0], ['#ffee58', 2.1], ['#ec407a', 4.2]].forEach(function (f, i) {
      var fg = new T.Group(); g.add(fg);
      sp(fg, 0.09, f[0], 0, 0, 0, 1.4, 1, 0.55);
      cone(fg, 0.06, 0.12, f[0], -0.17, 0, 0, 4).rotation.z = Math.PI / 2;
      sp(fg, 0.02, '#212121', 0.1, 0.02, 0.04);
      fish.push({ g: fg, ph: f[1], y: 1.05 + i * 0.14, z: -0.1 + i * 0.1 });
    });
    g.userData.anim = function (t) {
      fish.forEach(function (f, i) {
        var p = Math.sin(t * (0.5 + i * 0.1) + f.ph);
        f.g.position.set(p * 0.65, f.y + Math.sin(t * 1.5 + f.ph) * 0.05, f.z);
        f.g.rotation.y = Math.cos(t * (0.5 + i * 0.1) + f.ph) > 0 ? 0 : Math.PI;
      });
    };
  };

  B.teddy = function (g, o) {
    var c = o.c, lt = shade(c, 0.12);
    sp(g, 0.27, c, 0, 0.3, 0, 1, 1.05, 0.9);
    sp(g, 0.2, c, 0, 0.7, 0.03);
    sp(g, 0.08, c, -0.15, 0.88, 0.0); sp(g, 0.08, c, 0.15, 0.88, 0.0);
    sp(g, 0.09, lt, 0, 0.66, 0.2, 1, 0.8, 0.8);
    sp(g, 0.03, '#212121', -0.07, 0.74, 0.19); sp(g, 0.03, '#212121', 0.07, 0.74, 0.19);
    sp(g, 0.035, '#3e2723', 0, 0.69, 0.27);
    sp(g, 0.1, c, -0.3, 0.38, 0.05, 1, 1.3, 1); sp(g, 0.1, c, 0.3, 0.38, 0.05, 1, 1.3, 1);
    sp(g, 0.12, c, -0.16, 0.08, 0.15, 1, 0.8, 1.3); sp(g, 0.12, c, 0.16, 0.08, 0.15, 1, 0.8, 1.3);
    sp(g, 0.14, '#f06292', 0, 0.5, 0.2, 1.4, 0.5, 0.5);
  };

  B.gift_box = function (g, o) {
    rb(g, 0.7, 0.55, 0.7, o.c, 0, 0.28, 0, 0.04);
    rb(g, 0.78, 0.14, 0.78, shade(o.c, -0.06), 0, 0.62, 0, 0.04);
    rb(g, 0.13, 0.57, 0.72, o.c2, 0, 0.29, 0, 0.01);
    rb(g, 0.72, 0.57, 0.13, o.c2, 0, 0.29, 0, 0.01);
    var l = sp(g, 0.13, o.c2, -0.12, 0.76, 0, 1, 0.6, 0.6); l.rotation.z = 0.5;
    var r2 = sp(g, 0.13, o.c2, 0.12, 0.76, 0, 1, 0.6, 0.6); r2.rotation.z = -0.5;
    sp(g, 0.06, o.c2, 0, 0.74, 0);
  };

  // ---- wall decor (origin on the wall surface, +z into the room)
  B.frame_art = function (g) {
    rb(g, 1.7, 1.2, 0.08, '#8d6e63', 0, 0, 0.04, 0.03);
    rb(g, 1.5, 1.0, 0.02, '#bfe8ff', 0, 0, 0.09, 0.005);
    disc(g, 0.14, '#ffd54f', 0.4, 0.22, 0.105);
    sp(g, 0.3, '#81c784', -0.35, -0.34, 0.1, 1.5, 0.6, 0.1);
    sp(g, 0.34, '#a5d6a7', 0.3, -0.36, 0.11, 1.5, 0.55, 0.1);
    sp(g, 0.14, '#ffffff', -0.35, 0.28, 0.105, 1.5, 0.7, 0.1); sp(g, 0.1, '#ffffff', -0.2, 0.25, 0.105, 1.4, 0.7, 0.1);
  };
  B.frame_heart = function (g) {
    rb(g, 0.95, 0.95, 0.06, '#ffffff', 0, 0, 0.03, 0.03);
    var m = new T.Mesh(heartGeo(0.05), M('#ff6f91')); m.scale.set(0.62, 0.62, 1); m.position.set(0, 0.02, 0.08); m.castShadow = true; g.add(m);
    g.userData.anim = function (t) { var s = 0.62 + Math.sin(t * 3.2) * 0.025; m.scale.set(s, s, 1); };
  };
  B.window_day = function (g, o) {
    rb(g, 1.74, 1.55, 0.12, '#ffffff', 0, 0, 0.06, 0.04);
    rb(g, 1.5, 1.3, 0.02, '#bfe9ff', 0, 0, 0.12, 0.005, { emissive: '#9fd8ff', emissiveIntensity: 0.55 });
    rb(g, 0.06, 1.3, 0.04, '#ffffff', 0, 0, 0.13, 0.01); rb(g, 1.5, 0.06, 0.04, '#ffffff', 0, 0, 0.13, 0.01);
    disc(g, 0.16, '#ffe082', 0.42, 0.38, 0.135, { emissive: '#ffd54f', emissiveIntensity: 0.6 });
    sp(g, 0.17, '#ffffff', -0.45, 0.3, 0.14, 1.6, 0.7, 0.1); sp(g, 0.12, '#ffffff', -0.28, 0.27, 0.14, 1.5, 0.7, 0.1);
    rb(g, 1.95, 0.08, 0.3, '#ffffff', 0, -0.82, 0.18, 0.03);
    var cl = new T.Group(); g.add(cl);
    rb(cl, 0.34, 1.7, 0.1, o.c, -0.98, 0, 0.17, 0.05); rb(cl, 0.34, 1.7, 0.1, o.c, 0.98, 0, 0.17, 0.05);
    rb(cl, 2.3, 0.06, 0.06, '#8d6e63', 0, 0.86, 0.17, 0.02);
    sp(g, 0.1, '#ff8a80', -0.4, -0.95, 0.2, 1, 0.9, 1); cy(g, 0.07, 0.06, 0.1, '#fff', -0.4, -0.88, 0.2);
  };
  B.wall_clock = function (g) {
    var d0 = disc(g, 0.42, '#ffffff', 0, 0, 0.04);
    var ring = new T.Mesh(new T.TorusGeometry(0.42, 0.05, 8, 28), M('#f48fb1')); ring.position.set(0, 0, 0.05); ring.castShadow = true; g.add(ring);
    for (var i = 0; i < 4; i++) { var a = i * Math.PI / 2; rb(g, 0.04, 0.09, 0.02, '#546e7a', Math.sin(a) * 0.32, Math.cos(a) * 0.32, 0.07, 0.005); }
    var hr = new T.Group(), mn = new T.Group(); hr.position.z = 0.085; mn.position.z = 0.095; g.add(hr); g.add(mn);
    rb(hr, 0.05, 0.22, 0.015, '#37474f', 0, 0.09, 0, 0.005); rb(mn, 0.035, 0.32, 0.015, '#546e7a', 0, 0.13, 0, 0.005);
    sp(g, 0.035, '#f06292', 0, 0, 0.1);
    g.userData.anim = function () { var d = new Date(); mn.rotation.z = -(d.getMinutes() + d.getSeconds() / 60) / 60 * Math.PI * 2; hr.rotation.z = -((d.getHours() % 12) + d.getMinutes() / 60) / 12 * Math.PI * 2; };
  };
  B.wall_shelf = function (g) {
    rb(g, 1.85, 0.08, 0.32, WOOD, 0, 0, 0.16, 0.03);
    rb(g, 0.06, 0.28, 0.2, WOOD_D, -0.7, -0.17, 0.1, 0.02); rb(g, 0.06, 0.28, 0.2, WOOD_D, 0.7, -0.17, 0.1, 0.02);
    cy(g, 0.12, 0.09, 0.18, '#ffcc80', -0.55, 0.13, 0.17); sp(g, 0.13, '#66bb6a', -0.55, 0.3, 0.17); sp(g, 0.05, '#f48fb1', -0.5, 0.38, 0.2);
    rb(g, 0.08, 0.3, 0.2, '#42a5f5', 0.1, 0.19, 0.16, 0.01); rb(g, 0.08, 0.26, 0.2, '#ffca28', 0.19, 0.17, 0.16, 0.01); rb(g, 0.08, 0.32, 0.2, '#ef5350', 0.28, 0.2, 0.16, 0.01);
    rb(g, 0.34, 0.28, 0.04, '#ffffff', 0.68, 0.18, 0.2, 0.01); rb(g, 0.26, 0.2, 0.01, '#ffab91', 0.68, 0.18, 0.225, 0.003);
  };
  B.mirror_round = function (g) {
    var ring = new T.Mesh(new T.TorusGeometry(0.46, 0.055, 10, 32), M('#ffca28', { metalness: 0.5, roughness: 0.35 })); ring.position.set(0, 0, 0.06); ring.castShadow = true; g.add(ring);
    disc(g, 0.46, '#e6f7ff', 0, 0, 0.05, { metalness: 0.4, roughness: 0.12, emissive: '#cdeeff', emissiveIntensity: 0.3 });
    var sh = rb(g, 0.1, 0.55, 0.01, '#ffffff', -0.15, 0.1, 0.07, 0.003, { transparent: true, opacity: 0.55 }); sh.rotation.z = 0.5;
  };
  B.string_lights = function (g) {
    var pts = [];
    for (var i = 0; i <= 12; i++) { var u = i / 12; pts.push(new T.Vector3((u - 0.5) * 2.9, -Math.sin(u * Math.PI) * 0.35, 0.05)); }
    var wire = new T.Mesh(new T.TubeGeometry(new T.CatmullRomCurve3(pts), 24, 0.012, 4), M('#546e7a')); g.add(wire);
    var cols = ['#ff8a80', '#ffd180', '#fff59d', '#a5d6a7', '#80d8ff', '#ce93d8'], bulbs = [];
    for (var j = 1; j < 12; j++) {
      var p = pts[j], b = sp(g, 0.065, cols[j % cols.length], p.x, p.y - 0.07, 0.07, 1, 1.2, 1, { emissive: cols[j % cols.length], emissiveIntensity: 0.8 });
      b.material = b.material.clone(); b.castShadow = false; bulbs.push(b);
    }
    g.userData.anim = function (t) { bulbs.forEach(function (b, k) { b.material.emissiveIntensity = 0.55 + 0.45 * Math.sin(t * 2 + k * 0.9); }); };
  };

  // expose for the second part of the file
  window.__HouseKit = { T: T, R: R, WALL_H: WALL_H, post: post, M: M, shade: shade, rb: rb, cy: cy, sp: sp, cone: cone, put: put, B: B, rng: rng, heartGeo: heartGeo };
})();
