// Runs one compiled C++ program in a worker that can be stopped at any time. It has its own folder of files in memory.
import { WASI, File, OpenFile, ConsoleStdout, PreopenDirectory } from "@bjorn3/browser_wasi_shim";
import { makeGame, canPause, OLD_WEBVIEW } from "../raylib/game.js";

const MOST = 200000, STEPS = 2000;

/** [screen]: { canvas, play, files, post, ready(game) } for a program with raylib. */
export async function runProgram(module, input, say, tellStep, screen) {
  let total = 0, held = "", kind = 0, last = 0;
  // sent in bigger pieces: a message for every number a loop prints is slow
  const flush = () => { if (held) say(kind, held); held = ""; last = performance.now(); };
  const tell = (k, s) => { if (k !== kind) flush(); kind = k; held += s; if (held.length > 4000 || performance.now() - last > 50) flush(); };
  const pipe = (k) => {
    const text = new TextDecoder();
    return new ConsoleStdout((bytes) => {
      total += bytes.length;
      if (total > MOST) throw new Error("too much");
      if (bytes.length) tell(k, text.decode(bytes, { stream: true }));
    });
  };
  const wasi = new WASI(["program"], [], [
    new OpenFile(new File(new TextEncoder().encode(input))), pipe(0), pipe(2), new PreopenDirectory(".", new Map(Object.entries(screen?.files ?? {}).map(([n, b]) => [n, new File(b)]))),
  ], { debug: false });
  let memory;
  const calls = { ...wasi.wasiImport };
  // C++ clean-up code can run while the program is ending; nothing it says counts any more
  let ended = null;
  const over = () => ended !== null;
  const write = calls.fd_write;
  calls.fd_write = (...a) => over() ? 0 : write(...a);
  // returning lands on a real trap; an error thrown from here could be caught by the program's own catch (...)
  calls.proc_exit = (code) => { ended ??= code; };
  // sleeping: there's nothing else for this worker to do meanwhile
  calls.poll_oneoff = (subs, events, count, done) => {
    flush();
    const v = new DataView(memory.buffer);
    let until = 0;
    for (let i = 0; i < count; i++) {
      const at = subs + i * 48;
      if (v.getUint8(at + 8) === 0) {
        const ms = Number(v.getBigUint64(at + 24, true)) / 1e6;
        until = v.getUint16(at + 40, true) & 1 ? (v.getUint32(at + 16, true) === 0 ? ms - Date.now() : ms - performance.now()) : ms;
      }
      new Uint8Array(memory.buffer, events + i * 32, 32).fill(0);
      v.setBigUint64(events + i * 32, v.getBigUint64(at, true), true);
      v.setUint8(events + i * 32 + 10, v.getUint8(at + 8));
    }
    const end = performance.now() + until;
    while (performance.now() < end);
    v.setUint32(done, count, true);
    return 0;
  };
  calls.sched_yield = () => 0;
  // a program compiled with steps tells about every line; 1 as the answer ends it
  let steps = 0, lastStep = "";
  const step = (at, length) => {
    if (over()) return 1;
    flush();
    if (++steps > STEPS) { ended = 0; say(3, `Only the first ${STEPS} steps are kept.\n`); return 1; }
    lastStep = new TextDecoder().decode(new Uint8Array(memory.buffer, at, length));
    tellStep(lastStep);
    return 0;
  };
  let game;
  if (screen) {
    if (!canPause()) { say(2, OLD_WEBVIEW); return false; }
    game = makeGame({ memory: () => memory, say: (k, s) => { flush(); say(k, s); }, post: screen.post, end: () => { ended ??= 134; }, canvas: screen.canvas, play: screen.play });
    screen.ready(game);
  }
  const instance = await WebAssembly.instantiate(module, { wasi_snapshot_preview1: calls, codr: { step }, ...game?.imports });
  memory = instance.exports.memory;
  const end = (code) => {
    flush();
    if (steps && steps <= STEPS && code !== 134 && !lastStep.startsWith("0\t")) tellStep("0\t");
    if (code !== 0 && code !== 134) say(3, `The program ended with code ${code}\n`);
    return code !== 134;
  };
  try {
    if (!game) return end(wasi.start(instance));
    wasi.inst = instance;
    const pump = setInterval(flush, 100);
    try { await WebAssembly.promising(instance.exports._start)(); } finally { clearInterval(pump); }
    return end(0);
  } catch (e) {
    if (over()) return end(ended);
    flush();
    const m = String(e && e.message);
    if (m === "too much") say(2, "\nStopped: that's a lot of output. Is there a loop that never ends?\n");
    else if (/call stack|stack overflow/i.test(m) || (/out of bounds/i.test(m) && instance.exports.__stack_pointer.value >>> 0 > 0xf0000000)) say(2, "The stack is full. Does a function keep calling itself?\n");
    else if (/divide|remainder/i.test(m)) say(2, "Crashed: divided a whole number by zero\n");
    else if (/out of bounds/i.test(m)) say(2, "Crashed: used memory that isn't yours. Look for a bad pointer or index.\n");
    else if (/unreachable/i.test(m)) say(2, "Crashed\n"); // what happened has been printed
    else say(2, "Crashed: " + m + "\n");
    return false;
  }
}

if (typeof WorkerGlobalScope !== "undefined") self.onmessage = async ({ data }) => {
  const screen = data.canvas && { ...data, post: (m, give) => postMessage(m, give), ready: (game) => { self.onmessage = (m) => game.event(m.data.event); } };
  const ok = await runProgram(data.module, data.input, (k, s) => postMessage({ k, s }), (step) => postMessage({ step }), screen);
  postMessage({ done: true, ok });
};
