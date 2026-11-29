/* Luna "خونه‌مون" part 2: scene, room, placing/dragging, avatars, API used by Kotlin. */
(function () {
  'use strict';
  var K = window.__HouseKit, T = K.T, R = K.R, WALL_H = K.WALL_H, post = K.post, M = K.M, rb = K.rb, cy = K.cy, sp = K.sp, B = K.B;

  var CAT = {}, items = {}, theme = { wall: 'wall_cream', floor: 'floor_wood' };
  var scene, camera, renderer, canvas, floorMesh, wallBack, wallLeft, sun, ring, ringMat;
  var sel = null, drag = null, ready = false, names = { her: 'او', partner: 'من' };
  var avatars = [], hearts = [], clock = new T.Clock(), uidSeq = 0;
  var cam = { az: Math.PI / 4, el: 0.62, zoom: 1, base: 22 };
  var TARGET = new T.Vector3(4, 0.9, 4);

  // ------------------------------------------------------------------ textures (drawn on a canvas, no image files)
  var texCache = {};
  function makeTex(spec, rx, ry) {
    var key = JSON.stringify(spec) + rx + ry;
    if (texCache[key]) return texCache[key];
    var c = document.createElement('canvas'); c.width = c.height = 256;
    var g = c.getContext('2d'), col = spec.c, r = K.rng(5), i, j;
    g.fillStyle = col[0]; g.fillRect(0, 0, 256, 256);
    if (spec.t === 'planks') {
      for (i = 0; i < 8; i++) {
        g.fillStyle = i % 2 ? col[1] : col[0]; g.fillRect(0, i * 32, 256, 32);
        g.fillStyle = 'rgba(0,0,0,0.12)'; g.fillRect(0, i * 32, 256, 2);
        var off = (i * 97) % 256; g.fillRect(off, i * 32, 2, 32);
        g.fillStyle = 'rgba(255,255,255,0.12)'; g.fillRect(((off + 128) % 256), i * 32 + 8, 40, 2);
      }
    } else if (spec.t === 'checker') {
      for (i = 0; i < 4; i++) for (j = 0; j < 4; j++) { g.fillStyle = (i + j) % 2 ? col[1] : col[0]; g.fillRect(i * 64, j * 64, 64, 64); }
    } else if (spec.t === 'carpet') {
      for (i = 0; i < 900; i++) { g.fillStyle = r() > 0.5 ? 'rgba(255,255,255,0.18)' : 'rgba(0,0,0,0.06)'; g.fillRect(r() * 256, r() * 256, 3, 3); }
    } else if (spec.t === 'stone') {
      for (i = 0; i < 2; i++) for (j = 0; j < 2; j++) { g.fillStyle = (i + j) % 2 ? col[1] : col[0]; g.fillRect(i * 128, j * 128, 128, 128); }
      g.fillStyle = 'rgba(0,0,0,0.12)'; g.fillRect(0, 0, 256, 3); g.fillRect(0, 128, 256, 3); g.fillRect(0, 0, 3, 256); g.fillRect(128, 0, 3, 256);
    } else if (spec.t === 'stripe') {
      for (i = 0; i < 8; i++) { g.fillStyle = i % 2 ? col[1] : col[0]; g.fillRect(i * 32, 0, 32, 256); }
    }
    var t = new T.CanvasTexture(c); t.wrapS = t.wrapT = T.RepeatWrapping; t.repeat.set(rx || 1, ry || 1); t.anisotropy = 4;
    texCache[key] = t; return t;
  }

  // ------------------------------------------------------------------ room (diorama: floor slab + two walls)
  function buildRoom() {
    var room = new T.Group(); scene.add(room);
    var slab = rb(room, R + 0.5, 0.5, R + 0.5, '#e8d6c4', R / 2, -0.25, R / 2, 0.08);
    slab.castShadow = false;
    floorMesh = new T.Mesh(new T.PlaneGeometry(R, R), new T.MeshStandardMaterial({ roughness: 0.9 }));
    floorMesh.rotation.x = -Math.PI / 2; floorMesh.position.set(R / 2, 0.01, R / 2); floorMesh.receiveShadow = true; room.add(floorMesh);
    wallBack = new T.Mesh(new T.BoxGeometry(R + 0.25, WALL_H, 0.25), new T.MeshStandardMaterial({ roughness: 0.95 }));
    wallBack.position.set(R / 2 - 0.125, WALL_H / 2, -0.125); wallBack.receiveShadow = true; wallBack.castShadow = true; room.add(wallBack);
    wallLeft = new T.Mesh(new T.BoxGeometry(0.25, WALL_H, R), new T.MeshStandardMaterial({ roughness: 0.95 }));
    wallLeft.position.set(-0.125, WALL_H / 2, R / 2); wallLeft.receiveShadow = true; wallLeft.castShadow = true; room.add(wallLeft);
    // baseboards + top trim
    rb(room, R + 0.25, 0.22, 0.1, '#ffffff', R / 2 - 0.125, 0.11, 0.05, 0.02);
    rb(room, 0.1, 0.22, R, '#ffffff', 0.05, 0.11, R / 2, 0.02);
    rb(room, R + 0.4, 0.14, 0.4, '#ffffff', R / 2 - 0.125, WALL_H + 0.05, -0.12, 0.04);
    rb(room, 0.4, 0.14, R + 0.1, '#ffffff', -0.12, WALL_H + 0.05, R / 2, 0.04);
    // soft shadow under the diorama
    var sc = document.createElement('canvas'); sc.width = sc.height = 128;
    var g = sc.getContext('2d'), gr = g.createRadialGradient(64, 64, 8, 64, 64, 62);
    gr.addColorStop(0, 'rgba(60,30,50,0.35)'); gr.addColorStop(1, 'rgba(60,30,50,0)');
    g.fillStyle = gr; g.fillRect(0, 0, 128, 128);
    var sh = new T.Mesh(new T.PlaneGeometry(R * 1.9, R * 1.9), new T.MeshBasicMaterial({ map: new T.CanvasTexture(sc), transparent: true, depthWrite: false }));
    sh.rotation.x = -Math.PI / 2; sh.position.set(R / 2, -0.52, R / 2); room.add(sh);
  }

  function applyTheme() {
    var w = CAT[theme.wall], f = CAT[theme.floor];
    if (w && w.t) {
      var wm = makeTex(w.t, w.t.t === 'stripe' ? 1 : 1, 1);
      [wallBack, wallLeft].forEach(function (m) { m.material.map = wm; m.material.color.set('#ffffff'); m.material.needsUpdate = true; });
      if (w.t.t === 'plain') [wallBack, wallLeft].forEach(function (m) { m.material.map = null; m.material.color.set(w.t.c[0]); m.material.needsUpdate = true; });
    }
    if (f && f.t) {
      floorMesh.material.map = makeTex(f.t, f.t.t === 'checker' ? 2 : 2, 2); floorMesh.material.color.set('#ffffff'); floorMesh.material.needsUpdate = true;
    }
  }

  // ------------------------------------------------------------------ placement rules
  function dims(e, r) { return (r === 90 || r === 270) ? { w: e.d, d: e.w } : { w: e.w, d: e.d }; }
  function isInt(v) { return Math.abs(v - Math.round(v)) < 1e-6; }
  function overlap(a0, aw, b0, bw) { return a0 < b0 + bw - 1e-6 && b0 < a0 + aw - 1e-6; }

  function canPlace(e, x, z, r, ign) {
    var uid, it, ie, d;
    if (e.kind === 'wall') {
      if (r !== 0 && r !== 90) return false;
      var back = r === 0, along = back ? x : z, off = back ? z : x;
      if (Math.abs(off) > 1e-6) return false;
      var a0 = along - e.w / 2;
      if (a0 < -1e-6 || a0 + e.w > R + 1e-6 || !isInt(a0)) return false;
      for (uid in items) {
        if (uid === ign) continue;
        it = items[uid]; ie = CAT[it.id];
        if (!ie || ie.kind !== 'wall' || it.r !== r) continue;
        if (overlap(a0, e.w, (back ? it.x : it.z) - ie.w / 2, ie.w) && Math.abs((ie.y || 2) - (e.y || 2)) < 1.2) return false;
      }
      return true;
    }
    d = dims(e, r);
    var ox = x - d.w / 2, oz = z - d.d / 2;
    if (!isInt(ox) || !isInt(oz) || ox < -1e-6 || oz < -1e-6 || ox + d.w > R + 1e-6 || oz + d.d > R + 1e-6) return false;
    for (uid in items) {
      if (uid === ign) continue;
      it = items[uid]; ie = CAT[it.id];
      if (!ie || ie.kind !== e.kind) continue;
      var id = dims(ie, it.r);
      if (overlap(ox, d.w, it.x - id.w / 2, id.w) && overlap(oz, d.d, it.z - id.d / 2, id.d)) return false;
    }
    return true;
  }

  function snap(e, r, px, pz) {
    var d = dims(e, r);
    var ox = Math.max(0, Math.min(R - d.w, Math.round(px - d.w / 2)));
    var oz = Math.max(0, Math.min(R - d.d, Math.round(pz - d.d / 2)));
    return { x: ox + d.w / 2, z: oz + d.d / 2 };
  }
  function snapWall(e, hit) { // hit: {wall:'b'|'l', a: along coordinate}
    var a = Math.max(0, Math.min(R - e.w, Math.round(hit.a - e.w / 2))) + e.w / 2;
    return hit.wall === 'b' ? { x: a, z: 0, r: 0 } : { x: 0, z: a, r: 90 };
  }

  function findSpot(e) {
    var tries = [], cx = R / 2, cz = R / 2, x, z, r = 0;
    if (e.kind === 'wall') {
      for (var a = 0; a <= R - e.w; a++) {
        if (canPlace(e, a + e.w / 2, 0, 0, null)) return { x: a + e.w / 2, z: 0, r: 0 };
        if (canPlace(e, 0, a + e.w / 2, 90, null)) return { x: 0, z: a + e.w / 2, r: 90 };
      }
      return null;
    }
    for (x = 0; x <= R - e.w; x++) for (z = 0; z <= R - e.d; z++) tries.push({ x: x + e.w / 2, z: z + e.d / 2, k: Math.abs(x + e.w / 2 - cx) + Math.abs(z + e.d / 2 - cz) });
    tries.sort(function (a, b) { return a.k - b.k; });
    for (var i = 0; i < tries.length; i++) if (canPlace(e, tries[i].x, tries[i].z, 0, null)) return { x: tries[i].x, z: tries[i].z, r: 0 };
    return null;
  }

  // ------------------------------------------------------------------ items
  function buildItem(e) { var g = new T.Group(); var f = B[e.b]; if (f) f(g, e.o || {}, e); return g; }
  function ryOf(it) { return it.r * Math.PI / 180; }
  function targetY(e) { return e.kind === 'wall' ? (e.y || 2) : 0; }

  function addItem(uid, id, x, z, r, pop) {
    var e = CAT[id]; if (!e || items[uid]) return null;
    var g = buildItem(e); g.userData.uid = uid;
    var it = { uid: uid, id: id, x: x, z: z, r: r, g: g, ry: r * Math.PI / 180, spawn: pop ? 0.001 : 1 };
    g.position.set(x, targetY(e), z); g.rotation.y = it.ry;
    if (pop) g.scale.setScalar(0.01);
    scene.add(g); items[uid] = it; refreshGrid();
    return it;
  }
  function removeItem(uid, pop) {
    var it = items[uid]; if (!it) return;
    delete items[uid]; if (sel === uid) setSel(null);
    if (pop) { it.dying = 1; dying.push(it); } else scene.remove(it.g);
    refreshGrid();
  }
  var dying = [];

  function setSel(uid) {
    if (sel === uid) return;
    sel = uid;
    var it = uid ? items[uid] : null;
    post({ t: 'sel', uid: uid, id: it ? it.id : null });
    updateRing();
  }

  function updateRing(valid) {
    if (!ring) {
      ringMat = new T.MeshBasicMaterial({ color: 0xffffff, transparent: true, opacity: 0.5, depthWrite: false, side: T.DoubleSide });
      ring = new T.Mesh(new T.PlaneGeometry(1, 1), ringMat); ring.renderOrder = 5; scene.add(ring);
    }
    var it = sel ? items[sel] : null;
    if (!it) { ring.visible = false; return; }
    var e = CAT[it.id], ok = valid !== false;
    ringMat.color.set(ok ? '#ffffff' : '#ff5252'); ringMat.opacity = ok ? 0.55 : 0.6;
    ring.visible = true;
    if (e.kind === 'wall') {
      ring.rotation.set(0, ryOf(it), 0); ring.scale.set(e.w + 0.2, 1.5, 1);
      ring.position.set(it.x, targetY(e), it.z); ring.translateZ(0.2);
    } else {
      var d = dims(e, it.r);
      ring.rotation.set(-Math.PI / 2, 0, 0); ring.scale.set(d.w + 0.1, d.d + 0.1, 1);
      ring.position.set(it.x, 0.045, it.z);
    }
  }

  // ------------------------------------------------------------------ avatars: the two of you, walking around the free cells
  function makeAvatar(color, hair, her) {
    var g = new T.Group(), body = new T.Group(); g.add(body);
    var skin = '#ffd9b8';
    cy(body, 0.15, 0.2, 0.42, color, 0, 0.46, 0, 14);
    sp(body, 0.17, skin, 0, 0.88, 0);
    sp(body, 0.185, hair, 0, 0.93, -0.03, 1, 0.9, 1);
    sp(body, 0.025, '#37474f', -0.07, 0.89, 0.155); sp(body, 0.025, '#37474f', 0.07, 0.89, 0.155);
    sp(body, 0.03, '#ff8a80', -0.12, 0.83, 0.13, 1, 0.6, 0.4); sp(body, 0.03, '#ff8a80', 0.12, 0.83, 0.13, 1, 0.6, 0.4);
    if (her) { sp(body, 0.07, hair, -0.19, 0.86, -0.02); sp(body, 0.07, hair, 0.19, 0.86, -0.02); sp(body, 0.05, '#f06292', 0.17, 0.97, 0.0); }
    var l = sp(g, 0.07, '#5d4037', -0.08, 0.05, 0.02, 1, 0.8, 1.3), rgt = sp(g, 0.07, '#5d4037', 0.08, 0.05, 0.02, 1, 0.8, 1.3);
    var al = sp(body, 0.055, skin, -0.2, 0.5, 0, 1, 1.5, 1), ar = sp(body, 0.055, skin, 0.2, 0.5, 0, 1, 1.5, 1);
    g.userData = { body: body, l: l, r: rgt, al: al, ar: ar };
    return g;
  }
  function refreshGrid() {
    var blocked = [], i, j;
    for (i = 0; i < R; i++) { blocked[i] = []; for (j = 0; j < R; j++) blocked[i][j] = false; }
    for (var u in items) {
      var it = items[u], e = CAT[it.id]; if (!e || e.kind !== 'floor') continue;
      var d = dims(e, it.r), ox = Math.round(it.x - d.w / 2), oz = Math.round(it.z - d.d / 2);
      for (i = ox; i < ox + d.w; i++) for (j = oz; j < oz + d.d; j++) if (blocked[i]) blocked[i][j] = true;
    }
    grid = blocked;
  }
  var grid = null;
  function cellFree(i, j) { return grid && i >= 0 && j >= 0 && i < R && j < R && !grid[i][j]; }
  function bfs(si, sj) {
    var dist = {}, q = [[si, sj]], prev = {}; dist[si + ',' + sj] = 0;
    while (q.length) {
      var c = q.shift(), ds = [[1, 0], [-1, 0], [0, 1], [0, -1]];
      for (var k = 0; k < 4; k++) {
        var ni = c[0] + ds[k][0], nj = c[1] + ds[k][1], key = ni + ',' + nj;
        if (dist[key] !== undefined || !cellFree(ni, nj)) continue;
        dist[key] = dist[c[0] + ',' + c[1]] + 1; prev[key] = c; q.push([ni, nj]);
      }
    }
    return { dist: dist, prev: prev };
  }
  function pickNearestFree(i, j) {
    for (var rad = 0; rad < R; rad++) for (var a = -rad; a <= rad; a++) for (var b = -rad; b <= rad; b++) if (cellFree(i + a, j + b)) return [i + a, j + b];
    return [0, 0];
  }
  function updateAvatar(av, dt, t) {
    var g = av.g, u = g.userData;
    if (!grid) return;
    var ci = Math.floor(g.position.x), cj = Math.floor(g.position.z);
    if (!cellFree(ci, cj)) { var n = pickNearestFree(ci, cj); g.position.set(n[0] + 0.5, 0, n[1] + 0.5); av.path = []; }
    if (av.path && av.path.length) {
      var tg = av.path[0], dx = tg[0] + 0.5 - g.position.x, dz = tg[1] + 0.5 - g.position.z, len = Math.sqrt(dx * dx + dz * dz), step = dt * 1.25;
      if (!cellFree(tg[0], tg[1])) { av.path = []; return; }
      if (len <= step) { g.position.x = tg[0] + 0.5; g.position.z = tg[1] + 0.5; av.path.shift(); }
      else { g.position.x += dx / len * step; g.position.z += dz / len * step; }
      var want = Math.atan2(dx, dz), diff = Math.atan2(Math.sin(want - g.rotation.y), Math.cos(want - g.rotation.y));
      g.rotation.y += diff * Math.min(1, dt * 10);
      var s = Math.sin(t * 11 + av.ph);
      u.body.position.y = Math.abs(s) * 0.06; u.l.position.z = 0.02 + s * 0.09; u.r.position.z = 0.02 - s * 0.09;
      u.al.position.z = -s * 0.07; u.ar.position.z = s * 0.07;
      av.wait = 1 + Math.random() * 3;
    } else {
      u.body.position.y = Math.sin(t * 2 + av.ph) * 0.012; u.body.scale.y = 1 + Math.sin(t * 2 + av.ph) * 0.02;
      av.wait -= dt;
      if (av.wait <= 0) {
        var res = bfs(ci, cj), keys = Object.keys(res.dist).filter(function (k) { return res.dist[k] > 1; });
        if (keys.length) {
          var key = keys[Math.floor(Math.random() * keys.length)], path = [], cur = key.split(',').map(Number);
          while (res.prev[cur[0] + ',' + cur[1]]) { path.unshift(cur); cur = res.prev[cur[0] + ',' + cur[1]]; }
          av.path = path;
        }
        av.wait = 2 + Math.random() * 4;
      }
    }
  }

  function spawnHearts() {
    avatars.forEach(function (av) {
      for (var i = 0; i < 4; i++) {
        var m = new T.Mesh(K.heartGeo(0.06), new T.MeshBasicMaterial({ color: i % 2 ? 0xff6f91 : 0xff8fab, transparent: true }));
        m.scale.setScalar(0.22 + Math.random() * 0.1);
        m.position.set(av.g.position.x + (Math.random() - 0.5) * 0.3, 1.2, av.g.position.z + (Math.random() - 0.5) * 0.3);
        scene.add(m); hearts.push({ m: m, age: -i * 0.18, vx: (Math.random() - 0.5) * 0.3 });
        m.visible = false;
      }
    });
  }

  // ------------------------------------------------------------------ camera + input
  var ray = new T.Raycaster(), ndc = new T.Vector2(), planeY = new T.Plane(new T.Vector3(0, 1, 0), 0);
  function updateCam() {
    var w = canvas.clientWidth || 1, h = canvas.clientHeight || 1, asp = w / h;
    camera.aspect = asp; camera.fov = asp < 1 ? 40 : 30;
    var tanV = Math.tan(camera.fov * Math.PI / 360);
    var fitW = 6.9 / (tanV * Math.min(asp, 1.6)), fitH = 5.6 / tanV;
    cam.base = Math.max(fitW, fitH);
    var d = cam.base * cam.zoom, ce = Math.cos(cam.el);
    camera.position.set(TARGET.x + d * Math.sin(cam.az) * ce, TARGET.y + d * Math.sin(cam.el), TARGET.z + d * Math.cos(cam.az) * ce);
    camera.lookAt(TARGET); camera.updateProjectionMatrix();
  }
  function setNdc(ev) { var r = canvas.getBoundingClientRect(); ndc.set(((ev.clientX - r.left) / r.width) * 2 - 1, -((ev.clientY - r.top) / r.height) * 2 + 1); ray.setFromCamera(ndc, camera); }
  function pickItem() {
    var gs = []; for (var u in items) gs.push(items[u].g);
    var hits = ray.intersectObjects(gs, true);
    for (var i = 0; i < hits.length; i++) { var o = hits[i].object; while (o && !(o.userData && o.userData.uid)) o = o.parent; if (o) return o.userData.uid; }
    return null;
  }
  function floorPoint() { var v = new T.Vector3(); return ray.ray.intersectPlane(planeY, v) ? v : null; }
  function wallHit() {
    var best = null, o = ray.ray.origin, dr = ray.ray.direction;
    if (Math.abs(dr.z) > 1e-6) { var t1 = -o.z / dr.z; if (t1 > 0) { var x = o.x + dr.x * t1, y = o.y + dr.y * t1; if (x > -0.3 && x < R + 0.3 && y > 0 && y < WALL_H + 0.3) best = { t: t1, wall: 'b', a: x }; } }
    if (Math.abs(dr.x) > 1e-6) { var t2 = -o.x / dr.x; if (t2 > 0) { var z = o.z + dr.z * t2, y2 = o.y + dr.y * t2; if (z > -0.3 && z < R + 0.3 && y2 > 0 && y2 < WALL_H + 0.3 && (!best || t2 < best.t)) best = { t: t2, wall: 'l', a: z }; } }
    return best;
  }

  var pts = {}, orbit = null, pinch = null;
  function onDown(ev) {
    canvas.setPointerCapture && canvas.setPointerCapture(ev.pointerId);
    pts[ev.pointerId] = { x: ev.clientX, y: ev.clientY };
    var ids = Object.keys(pts);
    if (ids.length === 2) { cancelDrag(); orbit = null; var a = pts[ids[0]], b = pts[ids[1]]; pinch = { d: Math.hypot(a.x - b.x, a.y - b.y), z: cam.zoom }; return; }
    setNdc(ev);
    var uid = pickItem();
    if (uid) {
      setSel(uid);
      var it = items[uid], e = CAT[it.id], off = { x: 0, z: 0 };
      if (e.kind !== 'wall') { var p = floorPoint(); if (p) off = { x: it.x - p.x, z: it.z - p.z }; }
      drag = { uid: uid, off: off, sx: it.x, sz: it.z, sr: it.r, moved: false, x0: ev.clientX, y0: ev.clientY, t0: performance.now(), valid: true };
    } else {
      if (sel) setSel(null);
      orbit = { x: ev.clientX, y: ev.clientY };
    }
  }
  function cancelDrag() {
    if (!drag) return;
    var it = items[drag.uid]; if (it) { it.x = drag.sx; it.z = drag.sz; it.r = drag.sr; updateRing(); }
    drag = null;
  }
  function onMove(ev) {
    if (!pts[ev.pointerId]) return;
    pts[ev.pointerId] = { x: ev.clientX, y: ev.clientY };
    var ids = Object.keys(pts);
    if (pinch && ids.length >= 2) {
      var a = pts[ids[0]], b = pts[ids[1]], d = Math.hypot(a.x - b.x, a.y - b.y);
      cam.zoom = Math.max(0.62, Math.min(1.25, pinch.z * pinch.d / Math.max(30, d))); updateCam(); return;
    }
    if (drag) {
      if (!drag.moved && Math.hypot(ev.clientX - drag.x0, ev.clientY - drag.y0) < 6) return;
      drag.moved = true;
      var it = items[drag.uid], e = CAT[it.id]; setNdc(ev);
      var nx = it.x, nz = it.z, nr = it.r;
      if (e.kind === 'wall') {
        var h = wallHit(); if (!h) return;
        var s = snapWall(e, h); nx = s.x; nz = s.z; nr = s.r;
      } else {
        var p = floorPoint(); if (!p) return;
        var q = snap(e, it.r, p.x + drag.off.x, p.z + drag.off.z); nx = q.x; nz = q.z;
      }
      it.x = nx; it.z = nz; it.r = nr; drag.valid = canPlace(e, nx, nz, nr, it.uid);
      updateRing(drag.valid);
      return;
    }
    if (orbit) {
      cam.az = Math.max(Math.PI / 4 - 0.55, Math.min(Math.PI / 4 + 0.55, cam.az - (ev.clientX - orbit.x) * 0.006));
      cam.el = Math.max(0.35, Math.min(1.05, cam.el + (ev.clientY - orbit.y) * 0.004));
      orbit = { x: ev.clientX, y: ev.clientY }; updateCam();
    }
  }
  function onUp(ev) {
    delete pts[ev.pointerId];
    if (Object.keys(pts).length < 2) pinch = null;
    if (drag) {
      var it = items[drag.uid], tap = !drag.moved && performance.now() - drag.t0 < 400;
      if (tap) { if (it && it.g.userData.tap) it.g.userData.tap(); bounce(it); }
      else if (it) {
        if (drag.valid) { if (it.x !== drag.sx || it.z !== drag.sz || it.r !== drag.sr) sendPut(it); }
        else { it.x = drag.sx; it.z = drag.sz; it.r = drag.sr; }
        updateRing();
      }
      drag = null;
    }
    orbit = null;
  }
  function bounce(it) { if (it) it.bounce = 0.0001; }
  function sendPut(it) { post({ t: 'put', uid: it.uid, i: it.id, x: it.x, z: it.z, r: it.r }); }

  // ------------------------------------------------------------------ frame loop
  function tick() {
    requestAnimationFrame(tick);
    var dt = Math.min(0.05, clock.getDelta()), t = clock.elapsedTime, u, it, k;
    for (u in items) {
      it = items[u]; var g = it.g, e = CAT[it.id], ty = targetY(e), kf = Math.min(1, dt * 16);
      if (!(g.userData.jump)) g.position.y += (ty - g.position.y) * kf;
      g.position.x += (it.x - g.position.x) * kf; g.position.z += (it.z - g.position.z) * kf;
      var want = it.r * Math.PI / 180, diff = Math.atan2(Math.sin(want - g.rotation.y), Math.cos(want - g.rotation.y)); g.rotation.y += diff * kf;
      if (it.spawn < 1) { it.spawn = Math.min(1, it.spawn + dt * 3); var s = 1 + Math.sin(it.spawn * Math.PI) * 0.15; g.scale.setScalar(Math.max(0.01, it.spawn * s)); }
      else if (it.bounce) { it.bounce += dt * 3; var bb = it.bounce; if (bb >= 1) { it.bounce = 0; g.scale.set(1, 1, 1); } else g.scale.set(1 + Math.sin(bb * Math.PI) * 0.05, 1 - Math.sin(bb * Math.PI) * 0.07, 1 + Math.sin(bb * Math.PI) * 0.05); }
      else if (u === sel && !(drag && drag.moved)) g.scale.set(1, 1 + Math.sin(t * 5) * 0.012, 1);
      if (g.userData.anim) g.userData.anim(t, dt);
    }
    for (k = dying.length - 1; k >= 0; k--) { var d = dying[k]; d.dying -= dt * 4; var sc = Math.max(0.01, d.dying); d.g.scale.setScalar(sc); if (d.dying <= 0) { scene.remove(d.g); dying.splice(k, 1); } }
    if (sel && items[sel]) { var si = items[sel]; if (!drag || !drag.moved) updateRing(); else { var e2 = CAT[si.id]; ring.position.x += (si.x - ring.position.x) * 0.5; ring.position.z += (si.z - ring.position.z) * 0.5; if (e2.kind !== 'wall') ring.position.y = 0.045; } }
    avatars.forEach(function (av) { updateAvatar(av, dt, t); });
    for (k = hearts.length - 1; k >= 0; k--) {
      var h = hearts[k]; h.age += dt; if (h.age < 0) continue; h.m.visible = true;
      h.m.position.y += dt * 0.9; h.m.position.x += h.vx * dt; h.m.material.opacity = Math.max(0, 1 - h.age / 1.6);
      if (h.age > 1.6) { scene.remove(h.m); hearts.splice(k, 1); }
    }
    renderer.render(scene, camera);
    if (!firstFrame) { firstFrame = true; post({ t: 'frame' }); }
  }
  var firstFrame = false;

  // ------------------------------------------------------------------ thumbnails (rendered with the same builders)
  function thumbs(only) {
    var c = document.createElement('canvas'), r2 = new T.WebGLRenderer({ canvas: c, antialias: true, alpha: true, preserveDrawingBuffer: true });
    r2.setSize(128, 128, false); r2.setPixelRatio(1);
    var sc = new T.Scene(); sc.add(new T.HemisphereLight(0xffffff, 0xe0cfc0, 0.7));
    var dl = new T.DirectionalLight(0xffffff, 0.5); dl.position.set(3, 6, 5); sc.add(dl);
    var cm = new T.PerspectiveCamera(28, 1, 0.1, 100), ids = only || Object.keys(CAT), i = 0;
    function one() {
      if (i >= ids.length) { r2.dispose(); post({ t: 'thumbs_done' }); return; }
      var e = CAT[ids[i++]], obj;
      if (e.t) {
        obj = new T.Group();
        if (e.kind === 'paint') { var m = new T.Mesh(new T.BoxGeometry(1.4, 1.4, 0.2), new T.MeshStandardMaterial({ map: makeTex(e.t, 1, 1), color: e.t.t === 'plain' ? e.t.c[0] : '#ffffff' })); if (e.t.t === 'plain') m.material.map = null; obj.add(m); }
        else { var f = new T.Mesh(new T.BoxGeometry(1.6, 0.25, 1.6), [0, 1, 2, 3, 4, 5].map(function (n) { return n === 2 ? new T.MeshStandardMaterial({ map: makeTex(e.t, 1, 1) }) : new T.MeshStandardMaterial({ color: '#d9c4ac' }); })); obj.add(f); }
      } else { obj = buildItem(e); }
      sc.add(obj);
      var bb = new T.Box3().setFromObject(obj), ctr = bb.getCenter(new T.Vector3()), size = bb.getSize(new T.Vector3()), rad = size.length() / 2;
      var dist = rad / Math.tan(14 * Math.PI / 180) * 1.02, a = Math.PI / 4, el = 0.5;
      cm.position.set(ctr.x + dist * Math.sin(a) * Math.cos(el), ctr.y + dist * Math.sin(el), ctr.z + dist * Math.cos(a) * Math.cos(el)); cm.lookAt(ctr);
      r2.render(sc, cm);
      post({ t: 'thumb', id: e.id, d: c.toDataURL('image/png') });
      sc.remove(obj);
      setTimeout(one, 0);
    }
    one();
  }

  // ------------------------------------------------------------------ public API (called from Kotlin)
  function applyState(st) {
    st = st || {};
    var lay = st.layout || {}, u;
    for (u in items) if (!lay[u] && !(drag && drag.uid === u)) removeItem(u, true);
    for (u in lay) {
      var s = lay[u], it = items[u];
      if (!it) { addItem(u, s.i, s.x, s.z, s.r || 0, true); continue; }
      if (drag && drag.uid === u) continue;
      if (it.x !== s.x || it.z !== s.z || it.r !== (s.r || 0)) { it.x = s.x; it.z = s.z; it.r = s.r || 0; }
    }
    if (st.theme) { theme = { wall: st.theme.wall || theme.wall, floor: st.theme.floor || theme.floor }; applyTheme(); }
    refreshGrid(); updateRing();
  }

  window.House = {
    init: function (cfg) {
      if (ready) return;
      (cfg.items || cfg.catalog || []).forEach(function (e) { CAT[e.id] = e; });
      names = cfg.names || names;
      canvas = document.getElementById('c');
      try { renderer = new T.WebGLRenderer({ canvas: canvas, antialias: true, alpha: true }); }
      catch (e1) { renderer = new T.WebGLRenderer({ canvas: canvas, antialias: false, alpha: false }); } // plainer context for weak GPUs
      var gl = renderer.getContext(), dbg = gl.getExtension('WEBGL_debug_renderer_info');
      if (!(gl.getContextAttributes() || {}).alpha) renderer.setClearColor(0xffeaf2, 1);
      post({ t: 'gl', m: (dbg ? gl.getParameter(dbg.UNMASKED_RENDERER_WEBGL) : 'gpu') + ' | ' + gl.getParameter(gl.VERSION) });
      renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));
      renderer.shadowMap.enabled = true; renderer.shadowMap.type = T.PCFSoftShadowMap;
      scene = new T.Scene(); camera = new T.PerspectiveCamera(30, 1, 0.5, 120);
      scene.add(new T.HemisphereLight(0xfff6ef, 0xd9c7bd, 0.62));
      sun = new T.DirectionalLight(0xffffff, 0.55); sun.position.set(9, 15, 12); sun.target.position.set(4, 0, 4);
      sun.castShadow = true; sun.shadow.mapSize.set(1024, 1024); sun.shadow.bias = -0.0006;
      var sc = sun.shadow.camera; sc.left = -9; sc.right = 9; sc.top = 9; sc.bottom = -9; sc.near = 2; sc.far = 40;
      scene.add(sun); scene.add(sun.target);
      var fill = new T.DirectionalLight(0xffe3d0, 0.12); fill.position.set(-6, 6, 10); scene.add(fill);
      buildRoom(); applyTheme();
      var a1 = makeAvatar('#f48fb1', '#6d4c41', true), a2 = makeAvatar('#64b5f6', '#3e2723', false);
      a1.position.set(2.5, 0, 5.5); a2.position.set(5.5, 0, 5.5); scene.add(a1); scene.add(a2);
      avatars = [{ g: a1, ph: 0, wait: 1, path: [] }, { g: a2, ph: 2, wait: 2.5, path: [] }];
      canvas.addEventListener('pointerdown', onDown); canvas.addEventListener('pointermove', onMove);
      canvas.addEventListener('pointerup', onUp); canvas.addEventListener('pointercancel', onUp);
      canvas.addEventListener('wheel', function (ev) { cam.zoom = Math.max(0.62, Math.min(1.25, cam.zoom * (ev.deltaY > 0 ? 1.06 : 0.94))); updateCam(); ev.preventDefault(); }, { passive: false });
      function resize() { var w = canvas.clientWidth, h = canvas.clientHeight; if (!w || !h) return; renderer.setSize(w, h, false); updateCam(); }
      window.addEventListener('resize', resize); if (window.ResizeObserver) new ResizeObserver(resize).observe(canvas);
      resize(); ready = true; tick();
      post({ t: 'ready' });
    },
    setState: function (st) { if (ready) applyState(st); },
    /** Put a bought item into the room at the first free spot and select it. */
    place: function (id) {
      var e = CAT[id]; if (!e || !ready) return;
      if (e.kind === 'paint' || e.kind === 'tile') { post({ t: 'theme', kind: e.kind, id: id }); return; }
      var sp0 = findSpot(e);
      if (!sp0) { post({ t: 'toast', m: 'جای خالی پیدا نشد؛ یه چیزی رو جابه‌جا یا جمع کن' }); return; }
      var uid = 'u' + Date.now().toString(36).slice(-5) + (uidSeq++).toString(36);
      var it = addItem(uid, id, sp0.x, sp0.z, sp0.r, true); setSel(uid); sendPut(it);
    },
    rotate: function () {
      var it = sel ? items[sel] : null; if (!it) return;
      var e = CAT[it.id], nr, nx = it.x, nz = it.z;
      if (e.kind === 'wall') { nr = it.r === 0 ? 90 : 0; if (nr === 90) { nz = it.x; nx = 0; } else { nx = it.z; nz = 0; } }
      else {
        nr = (it.r + 90) % 360; var d0 = dims(e, it.r), d1 = dims(e, nr);
        var ox = Math.round(it.x - d0.w / 2), oz = Math.round(it.z - d0.d / 2);
        ox = Math.max(0, Math.min(R - d1.w, ox)); oz = Math.max(0, Math.min(R - d1.d, oz)); nx = ox + d1.w / 2; nz = oz + d1.d / 2;
      }
      if (!canPlace(e, nx, nz, nr, it.uid)) { post({ t: 'toast', m: 'اینجا جا برای چرخوندن نیست' }); return; }
      it.x = nx; it.z = nz; it.r = nr; refreshGrid(); updateRing(); sendPut(it);
    },
    store: function () { var uid = sel; if (!uid) return; var it = items[uid]; removeItem(uid, true); post({ t: 'remove', uid: uid, i: it ? it.id : null }); },
    deselect: function () { setSel(null); },
    hearts: spawnHearts,
    thumbs: thumbs,
    placedCount: function () { var n = {}; for (var u in items) n[items[u].id] = (n[items[u].id] || 0) + 1; return n; },
    _debug: function () { return { items: items, cam: cam, camera: camera, scene: scene }; }
  };
})();
