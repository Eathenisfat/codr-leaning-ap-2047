// raylib's functions, structs and colours as things a JavaScript program can use. Built into assets/js/raylib.js.
import { WASI, File, OpenFile, ConsoleStdout, PreopenDirectory } from "@bjorn3/browser_wasi_shim";
import { makeGame, canPause, OLD_WEBVIEW } from "./game.js";
import api from "./js_api.json";

const READ = { i32: "getInt32", u32: "getUint32", f32: "getFloat32", u8: "getUint8", f64: "getFloat64" }, WRITE = { i32: "setInt32", u32: "setUint32", f32: "setFloat32", u8: "setUint8", f64: "setFloat64" };
const SIZE = { i32: 4, u32: 4, f32: 4, u8: 1, f64: 8 };
const say = (v) => typeof v === "string" ? JSON.stringify(v) : v === null || typeof v !== "object" ? String(v) : Array.isArray(v) ? "a list" : v.constructor?.name === "Object" ? "an object" : "a " + v.constructor?.name;

/** Puts raylib into [to] (the worker's global object). say(kind, text), post(message), end(). */
export async function start(to, module, canvas, play, files, { say: print, post, end }) {
  if (!canPause()) { print(2, OLD_WEBVIEW.trim()); return null; }
  let x, view;
  const see = () => (view && view.buffer === x.memory.buffer ? view : (view = new DataView(x.memory.buffer)));
  const game = makeGame({ memory: () => x.memory, say: (k, s) => print(k, s.replace(/\n$/, "")), post, end: () => { end(); throw new Error("stopped"); }, canvas, play });
  const words = new TextDecoder();
  const wasi = new WASI([], [], [new OpenFile(new File([])), ...[0, 1].map((k) => ConsoleStdout.lineBuffered((s) => print(k, s))),
    new PreopenDirectory(".", new Map(Object.entries(files || {}).map(([n, b]) => [n, new File(b)])))], { debug: false });
  const made = await WebAssembly.instantiate(module, { wasi_snapshot_preview1: wasi.wasiImport, ...game.imports });
  x = made.exports;
  wasi.initialize(made);

  // arguments that aren't plain numbers are put here for the length of a call
  const ROOM = 1 << 18, room = x.malloc(ROOM);
  let used = 0, extra = [];
  const take = (n) => {
    if (used + n > ROOM) { const p = x.malloc(n); extra.push(p); return p; }
    const p = room + used;
    used += (n + 15) & ~15;
    return p;
  };

  const kinds = {};
  const store = (name, at, v, where) => {
    if (v === null || typeof v !== "object") throw new TypeError(`${where} should be a ${name}, not ${say(v)}`);
    for (const [from, t, field, many] of api.structs[name]) {
      const f = v[field];
      if (many > 1) for (let i = 0; i < many; i++) see()[WRITE[t]](at + from + i * SIZE[t], f?.[i] ?? 0, true);
      else if (SIZE[t]) {
        if (f === undefined && name === "Color" && field === "a") { see().setUint8(at + from, 255); continue; }
        if (typeof f !== "number" && typeof f !== "boolean") throw new TypeError(`${where} should be a ${name}, and its ${field} is ${say(f)}`);
        see()[WRITE[t]](at + from, Number(f), true);
      } else store(t, at + from, f, `${where}'s ${field}`);
    }
  };
  const load = (name, at, into = new kinds[name]()) => {
    for (const [from, t, field, many] of api.structs[name]) {
      if (many > 1) into[field] = Array.from({ length: many }, (_, i) => see()[READ[t]](at + from + i * SIZE[t], true));
      else if (SIZE[t]) into[field] = see()[READ[t]](at + from, true);
      else into[field] = load(t, at + from);
    }
    return into;
  };
  for (const [name, fields] of Object.entries(api.structs)) {
    const make = { [name]: class {
      constructor(...a) {
        fields.forEach(([, t, field, many], i) => { this[field] = a[i] ?? (many > 1 ? Array(many).fill(0) : SIZE[t] ? (name === "Color" && field === "a" && a.length === 3 ? 255 : 0) : new kinds[t]()); });
      }
    } }[name];
    to[name] = kinds[name] = make;
  }
  for (const [a, t] of Object.entries(api.alias)) if (kinds[t]) to[a] = kinds[a] = kinds[t];
  for (const [n, c] of Object.entries(api.colors)) to[n] = new kinds.Color(...c);
  for (const [n, vs] of api.enums) { to[n] = vs; Object.assign(to, vs); }
  Object.assign(to, api.more, { PI: Math.PI, DEG2RAD: Math.PI / 180, RAD2DEG: 180 / Math.PI });

  const elements = (e) => ({ size: api.sizes[e] ?? 4, put: api.structs[e] ? (at, v, w) => store(e, at, v, w) : (at, v) => see()[e === "int" ? "setInt32" : "setFloat32"](at, v, true), get: api.structs[e] ? (at, v) => load(e, at, v) : (at) => see()[e === "int" ? "getInt32" : "getFloat32"](at, true) });
  const pauses = { EndDrawing: 1, WaitTime: 1, SwapScreenBuffer: 1 };
  let waiting = false;

  for (const [name, back, params] of api.functions) {
    const call = pauses[name] ? WebAssembly.promising(x[name]) : x[name];
    const names = params.map((p) => p[0]).join(", ");
    const f = { [name]: (...given) => {
      if (given.length !== params.length) throw new TypeError(`${name} needs ${params.length} value${params.length === 1 ? "" : "s"}, and got ${given.length}: ${name}(${names})`);
      if (waiting) throw new Error("EndDrawing and WaitTime need await in front of them: await EndDrawing();");
      const args = [], after = [];
      used = 0;
      try {
        const result = back && api.structs[back] ? take(api.sizes[back]) : 0;
        if (result) args.push(result);
        params.forEach(([p, kind, e], i) => {
          const v = given[i], where = `${name}: ${p}`;
          if (kind === "prim") {
            if (typeof v !== "number" && typeof v !== "boolean") throw new TypeError(`${where} should be a number, not ${say(v)}`);
            args.push(Number(v));
          } else if (kind === "text" && v === null && name.startsWith("LoadShader")) {
            args.push(0);   // raylib's own shader
          } else if (kind === "text") {
            const b = new TextEncoder().encode(String(v)), at = take(b.length + 1);
            new Uint8Array(x.memory.buffer, at, b.length + 1).set(b);
            see().setUint8(at + b.length, 0);
            args.push(at);
          } else if (kind === "struct" || kind === "inout" && api.structs[e]) {
            const at = take(api.sizes[e]);
            store(e, at, v, where);
            args.push(at);
            if (kind === "inout") after.push(() => load(e, at, v));
          } else if (kind === "raw") {
            const list = typeof v === "number" ? [v] : ArrayBuffer.isView(v) || Array.isArray(v) ? v : [v.x, v.y, v.z, v.w].filter((n) => n !== undefined);
            const at = take(list.length * 4 + 16);
            // a whole number uniform (SHADER_UNIFORM_INT and up) is passed as one
            if (ArrayBuffer.isView(v)) new Uint8Array(x.memory.buffer, at, v.byteLength).set(new Uint8Array(v.buffer, v.byteOffset, v.byteLength));
            else { const whole = given[i + 1] >= 4 && given[i + 1] <= 8; list.forEach((n, j) => see()[whole ? "setInt32" : "setFloat32"](at + j * 4, n, true)); }
            args.push(at);
          } else {
            if (!Array.isArray(v)) throw new TypeError(`${where} should be a list, not ${say(v)}`);
            const el = elements(e), at = take(v.length * el.size + 16);
            v.forEach((o, j) => el.put(at + j * el.size, o, `${where}[${j}]`));
            args.push(at);
            if (kind === "inout") after.push(() => v.forEach((o, j) => { v[j] = el.get(at + j * el.size); }));
          }
        });
        const r = call(...args);
        if (pauses[name]) {
          waiting = true;
          return r.then(() => { waiting = false; });
        }
        after.forEach((g) => g());
        if (result) return load(back, result);
        if (back === "bool") return !!r;
        if (back === "text") { if (!r) return ""; const m = new Uint8Array(x.memory.buffer, r); return words.decode(m.slice(0, m.indexOf(0))); }
        return back === "unsigned int" ? r >>> 0 : back ? r : undefined;
      } finally {
        extra.forEach((p) => x.free(p));
        extra = [];
      }
    } }[name];
    to[name] = f;
  }
  to.TextFormat = (s, ...a) => String(s).replace(/%(0?)(\d*)(?:\.(\d+))?([difsxXc%])/g, (_, zero, wide, digits, k) => k === "%" ? "%"
    : (k === "f" ? Number(a.shift()).toFixed(digits ?? 6) : k === "d" || k === "i" ? String(Math.trunc(a.shift())) : k === "x" ? Number(a.shift()).toString(16) : k === "X" ? Number(a.shift()).toString(16).toUpperCase() : String(a.shift())).padStart(+wide || 0, zero ? "0" : " "));
  return game;
}
