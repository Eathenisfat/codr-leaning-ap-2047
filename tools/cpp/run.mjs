// Compiles and runs C++ on a computer with the files the app has.
//   node run.mjs file.cpp              (input comes from the keyboard's stdin)
//   node run.mjs --jobs jobs.json      [{ id, code, input }] in, a line of JSON for each out: { id, ok, out, all }
//                                      with steps: true in a job, also a list of its steps. CODR_LOUD=1 shows steps that didn't fit
import fs from "node:fs"; import path from "node:path"; import vm from "node:vm"; import zlib from "node:zlib";
import { Worker, isMainThread, parentPort, workerData } from "node:worker_threads";
const assets = path.join(import.meta.dirname, "../../app/src/main/assets/cpp");
const need = (n) => { const b = zlib.gunzipSync(fs.readFileSync(path.join(assets, n + ".bin"))); return b.buffer.slice(b.byteOffset, b.byteOffset + b.length); };

/** Loads one of the app's worker scripts; what it posts goes to [heard]. Gives a function that posts to it. */
function load(name, heard) {
  globalThis.WorkerGlobalScope = class {};
  globalThis.self = globalThis;
  globalThis.postMessage = heard;
  console.log = () => {};
  vm.runInThisContext(fs.readFileSync(path.join(assets, name), "utf8"), { importModuleDynamically: vm.constants.USE_MAIN_CONTEXT_DEFAULT_LOADER });
  return (data) => globalThis.onmessage({ data });
}

if (!isMainThread) {
  const send = load("runner.js", (m) => parentPort.postMessage(m));
  send(workerData);
} else {
  let heard;
  if (process.env.CODR_LOUD) globalThis.codrLoud = (s) => process.stderr.write(s + "\n");
  const send = load("compiler.js", (m) => heard(m));
  const ask = (m) => new Promise((ok) => { heard = ok; send(m); });
  const names = ["llvm.core.wasm", "llvm.core2.wasm", "llvm.core3.wasm", "llvm.core4.wasm"];
  const modules = Object.fromEntries(names.map((n) => [n, new WebAssembly.Module(need(n))]));
  await ask({ id: 0, files: { modules, usr: need("usr.tar") }, code: "int main() {}" });

  const one = async ({ code, input = "", limit = 10000, steps = false }) => {
    const made = await ask({ id: 1, code, steps });
    if (!made.wasm) return { ok: false, compiled: false, out: "", all: made.errors ?? made.broken };
    return new Promise((done) => {
      const rows = [];
      let out = "", all = made.warnings;
      const w = new Worker(new URL(import.meta.url), { workerData: { module: new WebAssembly.Module(made.wasm), input } });
      const end = (ok, why = "") => { clearTimeout(timer); w.terminate(); done({ ok, compiled: true, out, all: all + why, ...steps && { steps: rows } }); };
      const timer = setTimeout(() => end(false, "time limit"), limit);
      w.on("error", (e) => end(false, String(e)));
      w.on("message", (m) => { if (m.done) return end(m.ok); if (m.step !== undefined) return rows.push(m.step); if (m.k < 1) out += m.s; all += m.s; });
    });
  };
  const jobs = process.argv[2] === "--jobs" ? JSON.parse(fs.readFileSync(process.argv[3], "utf8")) : null;
  if (jobs) for (const j of jobs) process.stdout.write(JSON.stringify({ id: j.id, ...await one(j) }) + "\n");
  else {
    const r = await one({ code: fs.readFileSync(process.argv[2], "utf8"), input: process.stdin.isTTY ? "" : fs.readFileSync(0, "utf8") });
    process.stdout.write(r.all);
    process.exitCode = r.ok ? 0 : 1;
  }
}
