// The game screen of a raylib program in a browser: OpenGL as WebGL 2, time, input and sound. Runs in the program's worker;
// page.js is the other half. web.c and raudio.c say what each function is for.

export const canPause = () => typeof WebAssembly.Suspending === "function" && typeof WebAssembly.promising === "function";
export const OLD_WEBVIEW = "Games need a newer Android System WebView (version 137 or later). Update it in the Play Store.\n";

/** host: { memory(), say(kind, text), post(message), end(), canvas, play }. Gives { imports, event }. */
export function makeGame(host) {
  let gl, events = [], held = 0, first = 0, sent = 0, shown = 0;
  const u8 = (at, n) => new Uint8Array(host.memory().buffer, at, n);
  const i32 = (at, n = 1) => new Int32Array(host.memory().buffer, at, n);
  const f32 = (at, n = 1) => new Float32Array(host.memory().buffer, at, n);
  const words = new TextDecoder();
  const text = (at, n) => words.decode(n === undefined ? cut(at) : u8(at, n).slice());
  const cut = (at) => { const all = u8(at); return all.slice(0, all.indexOf(0)); };
  const put = (s, at, most) => { const b = new TextEncoder().encode(s).subarray(0, most - 1); u8(at, most).set(b); u8(at, most)[b.length] = 0; return b.length; };
  const clock = () => (performance.now() - held) / 1000;

  // ---- OpenGL: C knows things by number, WebGL by object
  const all = [null], id = (o) => { if (!o) return 0; o.codr ??= all.push(o) - 1; return o.codr; };
  const places = [];
  const make = (name) => (n, at) => { for (let i = 0; i < n; i++) i32(at, n)[i] = id(gl[name]()); };
  const drop = (name) => (n, at) => { for (const x of i32(at, n).slice()) { gl[name](all[x] ?? null); all[x] = null; } };
  const pixels = (type, at) => at === 0 ? null : type === 0x1401 ? u8(at) : type === 0x1406 ? f32(at) : new Uint16Array(host.memory().buffer, at);
  const vec = (name, k) => (place, n, at) => gl[name](places[place] ?? null, name.endsWith("fv") ? f32(at, n * k) : i32(at, n * k));
  const one = (v) => typeof v === "number" ? v : v === true ? 1 : v?.codr ?? 0;
  const own = {
    glGenTextures: make("createTexture"), glGenBuffers: make("createBuffer"), glGenVertexArrays: make("createVertexArray"),
    glGenFramebuffers: make("createFramebuffer"), glGenRenderbuffers: make("createRenderbuffer"),
    glDeleteTextures: drop("deleteTexture"), glDeleteBuffers: drop("deleteBuffer"), glDeleteVertexArrays: drop("deleteVertexArray"),
    glDeleteFramebuffers: drop("deleteFramebuffer"), glDeleteRenderbuffers: drop("deleteRenderbuffer"),
    glDeleteShader: (s) => gl.deleteShader(all[s] ?? null), glDeleteProgram: (p) => gl.deleteProgram(all[p] ?? null),
    glBindTexture: (t, x) => gl.bindTexture(t, all[x] ?? null), glBindBuffer: (t, x) => gl.bindBuffer(t, all[x] ?? null),
    glBindVertexArray: (x) => gl.bindVertexArray(all[x] ?? null), glBindFramebuffer: (t, x) => gl.bindFramebuffer(t, all[x] ?? null),
    glBindRenderbuffer: (t, x) => gl.bindRenderbuffer(t, all[x] ?? null), glUseProgram: (x) => gl.useProgram(all[x] ?? null),
    glFramebufferTexture2D: (t, a, k, x, l) => gl.framebufferTexture2D(t, a, k, all[x] ?? null, l),
    glFramebufferRenderbuffer: (t, a, k, x) => gl.framebufferRenderbuffer(t, a, k, all[x] ?? null),
    glCreateShader: (t) => id(gl.createShader(t)), glCreateProgram: () => id(gl.createProgram()),
    glAttachShader: (p, s) => gl.attachShader(all[p], all[s]), glDetachShader: (p, s) => gl.detachShader(all[p], all[s]),
    glCompileShader: (s) => gl.compileShader(all[s]), glLinkProgram: (p) => gl.linkProgram(all[p]),
    glShaderSource: (s, n, at, sizes) => gl.shaderSource(all[s], Array.from(i32(at, n), (p, i) => text(p, sizes && i32(sizes, n)[i] >= 0 ? i32(sizes, n)[i] : undefined)).join("")),
    glGetShaderiv: (s, what, at) => { i32(at)[0] = what === 0x8B84 ? (gl.getShaderInfoLog(all[s]) ?? "").length + 1 : one(gl.getShaderParameter(all[s], what)); },
    glGetProgramiv: (p, what, at) => { i32(at)[0] = what === 0x8B84 ? (gl.getProgramInfoLog(all[p]) ?? "").length + 1 : one(gl.getProgramParameter(all[p], what)); },
    glGetShaderInfoLog: (s, most, n, at) => { const k = put(gl.getShaderInfoLog(all[s]) ?? "", at, most); if (n) i32(n)[0] = k; },
    glGetProgramInfoLog: (p, most, n, at) => { const k = put(gl.getProgramInfoLog(all[p]) ?? "", at, most); if (n) i32(n)[0] = k; },
    glBindAttribLocation: (p, i, name) => gl.bindAttribLocation(all[p], i, text(name)),
    glGetAttribLocation: (p, name) => gl.getAttribLocation(all[p], text(name)),
    glGetUniformLocation: (p, name) => {
      const n = text(name), known = all[p].codrPlaces ??= {};
      if (!(n in known)) { const o = gl.getUniformLocation(all[p], n); known[n] = o ? places.push(o) - 1 : -1; }
      return known[n];
    },
    glUniform4f: (l, ...v) => gl.uniform4f(places[l] ?? null, ...v), glUniform1i: (l, v) => gl.uniform1i(places[l] ?? null, v),
    glUniformMatrix4fv: (l, n, turned, at) => gl.uniformMatrix4fv(places[l] ?? null, !!turned, f32(at, n * 16)),
    glGetString: () => 0,
    glGetIntegerv: (what, at) => { const v = gl.getParameter(what); if (v?.length) i32(at, v.length).set(v); else i32(at)[0] = one(v); },
    glGetFloatv: (what, at) => { const v = gl.getParameter(what); if (v?.length) f32(at, v.length).set(v); else f32(at)[0] = one(v); },
    glGetFramebufferAttachmentParameteriv: (t, a, what, at) => { i32(at)[0] = one(gl.getFramebufferAttachmentParameter(t, a, what)); },
    glBufferData: (t, n, at, use) => at ? gl.bufferData(t, u8(at, n), use) : gl.bufferData(t, n, use),
    glBufferSubData: (t, from, n, at) => gl.bufferSubData(t, from, u8(at, n)),
    glTexImage2D: (t, l, inside, w, h, b, format, type, at) => gl.texImage2D(t, l, inside, w, h, b, format, type, pixels(type, at)),
    glTexSubImage2D: (t, l, x, y, w, h, format, type, at) => gl.texSubImage2D(t, l, x, y, w, h, format, type, pixels(type, at)),
    glCompressedTexImage2D: (t, l, inside, w, h, b, n, at) => gl.compressedTexImage2D(t, l, inside, w, h, b, u8(at, n)),
    glReadPixels: (x, y, w, h, format, type, at) => gl.readPixels(x, y, w, h, format, type, pixels(type, at)),
    glClearDepthf: (d) => gl.clearDepth(d),
  };
  for (let k = 1; k <= 4; k++) {
    own[`glUniform${k}fv`] = vec(`uniform${k}fv`, k);
    own[`glUniform${k}iv`] = vec(`uniform${k}iv`, k);
    own[`glVertexAttrib${k}fv`] = (i, at) => gl[`vertexAttrib${k}fv`](i, f32(at, k));
  }
  const calls = new Proxy({}, { get: (_, name) => own[name] ??= ((n) => (...a) => gl[n](...a))(name[2].toLowerCase() + name.slice(3)) });

  // ---- the program waits here, and the page can do its work
  const frame = () => new Promise((go) => requestAnimationFrame(go));
  const channel = new MessageChannel(), turns = [];
  channel.port1.onmessage = () => turns.shift()();
  const turn = () => new Promise((go) => { turns.push(go); channel.port2.postMessage(0); });
  const pausing = (f) => canPause() ? new WebAssembly.Suspending(f) : f;

  const codr_game = {
    clock,
    open(at, smooth) {
      let [w, h] = i32(at, 2);
      if (w <= 0) w = 800;
      if (h <= 0) h = 450;
      i32(at, 2).set([w, h]);
      host.canvas.width = w; host.canvas.height = h;
      gl = host.canvas.getContext("webgl2", { antialias: !!smooth, alpha: false, depth: true, preserveDrawingBuffer: true });
      gl?.getExtension("EXT_texture_filter_anisotropic");
      gl?.getExtension("EXT_color_buffer_float");
      return gl ? 1 : 0;
    },
    show: pausing((fast) => {
      if (fast) return ++shown % 8 ? undefined : turn();
      const from = performance.now();
      return frame().then(() => {
        // in the background no time goes by
        const took = performance.now() - from;
        if (took > 400) held += took - 16;
      });
    }),
    wait: pausing((seconds) => new Promise((go) => setTimeout(go, seconds * 1000))),
    shut() {},
    next(at) {
      const e = events.shift();
      if (!e) return 0;
      i32(at, 2).set([e[0], e[1]]);
      f32(at + 8, 2).set([e[2] ?? 0, e[3] ?? 0]);
      return 1;
    },
    tell(at, n) {
      const line = text(at, n);
      if (line.startsWith("say ")) host.say(0, line.slice(4)); else host.post({ game: line });
    },
    stop(at, n) { host.say(2, text(at, n) + "\n"); host.end(); },
    script(at, most) { put(host.play || "", at, most); },
    // the page gets about 80 ms of sound ahead
    audioNeed() {
      const now = performance.now() / 1000;
      first ||= now;
      const due = Math.floor((now - first) * 44100) + 3500;
      if (due - sent > 15000) sent = due - 3500;
      return due - sent;
    },
    audio(at, frames) { sent += frames; const s = f32(at, frames * 2).slice(); host.post({ sound: s }, [s.buffer]); },
  };
  return { imports: { gl: calls, codr_game }, event: (e) => { events.push(e); } };
}
