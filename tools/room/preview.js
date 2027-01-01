// 앱의 셰이더(assets/room/room.frag)와 구운 빛을 그대로 써서 장면을 그린다. 상태값은 SHOTS에서 온다.
const err = m => { const p = document.createElement('pre'); p.textContent = m; document.body.appendChild(p); };
addEventListener('load', () => { try {
  const cv = document.createElement('canvas'), gl = cv.getContext('webgl2', { preserveDrawingBuffer: true, antialias: false });
  gl.getExtension('OES_texture_float_linear');
  const head = '#version 300 es\nprecision highp float;precision highp int;precision highp sampler2D;\n';
  const P = gl.createProgram();
  for (const [t, src] of [[gl.VERTEX_SHADER, 'out vec2 vAt;void main(){vec2 p=vec2(gl_VertexID&1,gl_VertexID>>1);vAt=vec2(p.x,1.-p.y);gl_Position=vec4(p*2.-1.,0,1);}'], [gl.FRAGMENT_SHADER, FRAG]]) {
    const o = gl.createShader(t); gl.shaderSource(o, head + src); gl.compileShader(o);
    if (!gl.getShaderParameter(o, gl.COMPILE_STATUS)) err(gl.getShaderInfoLog(o)); gl.attachShader(P, o);
  }
  gl.linkProgram(P); if (!gl.getProgramParameter(P, gl.LINK_STATUS)) err(gl.getProgramInfoLog(P)); gl.useProgram(P);
  const loc = n => gl.getUniformLocation(P, n), cache = {};
  const param = () => { for (const k of [gl.TEXTURE_MIN_FILTER, gl.TEXTURE_MAG_FILTER]) gl.texParameteri(gl.TEXTURE_2D, k, gl.LINEAR); for (const k of [gl.TEXTURE_WRAP_S, gl.TEXTURE_WRAP_T]) gl.texParameteri(gl.TEXTURE_2D, k, gl.CLAMP_TO_EDGE); };
  // 모든 자료를 쪽이 열리기 전에 읽어 두므로 여기서는 기다릴 것이 없다.
  gl.pixelStorei(gl.UNPACK_COLORSPACE_CONVERSION_WEBGL, gl.NONE);
  const fresh = () => { const t = gl.createTexture(); gl.activeTexture(gl.TEXTURE7); gl.bindTexture(gl.TEXTURE_2D, t); return t; };
  const pic = f => cache[f] ??= (() => { const t = fresh(); gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA8, gl.RGBA, gl.UNSIGNED_BYTE, document.getElementById(f)); param(); return t; })();
  const depth = (f, [w, h]) => cache[f] ??= (() => {
    const b = Uint8Array.from(atob(BIN[f]), c => c.charCodeAt(0)), n = w * h, o = new Uint16Array(n);
    for (let y = 0, i = 0; y < h; y++) for (let x = 0, v = 0; x < w; x++, i++) o[i] = v = (v + (b[i] | b[i + n] << 8)) & 65535;
    const t = fresh(); gl.pixelStorei(gl.UNPACK_ALIGNMENT, 2); gl.texImage2D(gl.TEXTURE_2D, 0, gl.R16F, w, h, 0, gl.RED, gl.HALF_FLOAT, o); gl.pixelStorei(gl.UNPACK_ALIGNMENT, 4); param(); return t;
  })();
  const LAYERS = { home: ['night', 'lamp', 'hand'], den: ['night', 'door', 'hand', 'self'] };
  for (const s of SHOTS) {
    // s: room, size [가로, 세로], light {이름:[r,g,b]}(선형), hide, wave [[r,세기,누구,꼬리]], tone, veil, expose, zoom [배율, x, y], html
    const [W, H] = s.size ?? SIZE, m = ROOM[s.room]; cv.width = W; cv.height = H; gl.viewport(0, 0, W, H);
    const names = [...LAYERS[s.room]]; if (s.room === 'home') names.push(s.hide ?? 'hide_cushion');
    for (let i = 0; i < 4; i++) { const t = pic(`${s.room}_${names[i]}.webp`); gl.activeTexture(gl.TEXTURE0 + i); gl.bindTexture(gl.TEXTURE_2D, t); gl.uniform1i(loc('uL' + i), i); const c = s.light[names[i]] ?? [0, 0, 0], g = m.gain[names[i]]; gl.uniform3f(loc('uT' + i), c[0] / g, c[1] / g, c[2] / g); }
    const fill = pic(`${s.room}_fill.webp`); gl.activeTexture(gl.TEXTURE4); gl.bindTexture(gl.TEXTURE_2D, fill); gl.uniform1i(loc('uFill'), 4); gl.uniform1f(loc('uFillGain'), 1 / m.gain.fill);
    const dep = depth(`${s.room}_depth.bin`, m.depth); gl.activeTexture(gl.TEXTURE5); gl.bindTexture(gl.TEXTURE_2D, dep); gl.uniform1i(loc('uDepth'), 5);
    // scene/RoomModel.crop과 같은 셈이다.
    const asp = W / H, [z, fx, fy] = s.zoom ?? [1, .5, .5], cw = Math.min(1, asp / m.aspect), ch = Math.min(1, m.aspect / asp), lim = (v, n) => Math.min(1 - n, Math.max(0, v));
    gl.uniform4f(loc('uCrop'), cw / z, ch / z, lim(fx - (fx - (1 - cw) / 2) / z, cw / z), lim(fy - (fy - (1 - ch) * .72) / z, ch / z));
    for (const n of ['eye', 'right', 'up', 'fwd']) gl.uniform3fv(loc('u' + n[0].toUpperCase() + n.slice(1)), m[n]);
    gl.uniform2f(loc('uTan'), m.tan * m.aspect, m.tan);
    const spot = s.room === 'den' ? m.eye : m.spots[s.hide ?? 'hide_cushion'];
    gl.uniform3fv(loc('uSrc'), [...m.bell, ...spot]); gl.uniform3fv(loc('uTone'), s.tone ?? [1, .62, .28, 1, .45, .24]);
    const w = new Float32Array(32); (s.wave ?? []).forEach((v, i) => w.set(v, i * 4)); gl.uniform4fv(loc('uWave'), w);
    gl.uniform4fv(loc('uVeil'), s.veil ?? [0, .3, 0, 1]); gl.uniform1f(loc('uExpose'), s.expose ?? 1); gl.uniform1f(loc('uSeed'), 3);
    gl.drawArrays(gl.TRIANGLE_STRIP, 0, 4); const e = gl.getError(); if (e) err('gl ' + e);
    const c = document.createElement('canvas'); c.width = W; c.height = H; c.getContext('2d').drawImage(cv, 0, 0);
    const d = document.createElement('div'); d.className = 'shot'; d.style.cssText = `width:${W}px;height:${H}px`; d.appendChild(c); document.body.appendChild(d);
    if (s.html) { const h = document.createElement('div'); h.className = 'ui'; h.style.fontSize = W / 360 + 'px'; h.innerHTML = s.html; d.appendChild(h); }
  }
} catch (e) { err(e.stack); } });
