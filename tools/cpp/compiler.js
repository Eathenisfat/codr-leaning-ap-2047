// The C++ compiler, in a worker of its own: Clang and LLD built to WebAssembly by YoWASP.
import { commands } from "clang-bundle";
import { FLAGS } from "./flags.js";
import { missing } from "./includes.js";
import { StepWriter } from "./steps.js";

const WARN = ["-Wall", "-Wno-unused-variable", "-Wno-unused-but-set-variable", "-ftemplate-backtrace-limit=3", "-include-pch", "/usr/include/codr.pch"];
const LINK = ["/usr/lib/wasm32-wasip1/wrap.o", "-lunwind", "-Wl,--wrap=__main_void", "-Wl,-z,stack-size=524288", "-Wl,--export=__stack_pointer", "-o", "a.wasm"];

const GAME = ["-lraylib", "-lwasi-emulated-signal", "-lwasi-emulated-process-clocks"];
/** Whether this program uses raylib. */
export const isGame = (code) => /^\s*#\s*include\s*[<"](raylib|rlgl)\.h[">]/m.test(code);

const tidy = (said) => said.replace(/^clang.*: warning: .*\n/gm, "")
  .replace(/^\d+ (warning|error)s?( and \d+ errors?)? generated\.\n/gm, "").replace(/\/usr\/include\/(c\+\+\/v1\/|wasm32-wasip1\/)?/g, "")
  .replace(/^wasm-ld: error: .*undefined symbol: (.*)$/gm, (_, s) => s === "main" || s === "__main_void"
    ? "error: there's no main function" : "error: " + s + " is declared but never given a body");

/** Runs clang++ on main.cpp. Gives { files, out, said }, without files when it found a mistake. */
async function clang(args, code) {
  const all = { out: "", said: "" };
  const into = (k, text = new TextDecoder()) => (b) => { if (b) all[k] += text.decode(b, { stream: true }); };
  try {
    all.files = await commands["clang++"]([...FLAGS, ...args], { "main.cpp": code }, { stdout: into("out"), stderr: into("said"), decodeASCII: false, fetchProgress: () => {} });
  } catch (e) {
    if (!("code" in e)) throw e;
    all.said ||= String(e);
  }
  return all;
}

/** Compiles main.cpp. Gives { wasm, errors, warnings }. With [steps] the program tells about every line it does. */
export async function compile(code, steps = false) {
  const lost = missing(code.split('\n#line 1 "check"')[0]);
  if (lost) return { errors: lost };
  if (!/\bmain\s*\(/.test(code)) return { errors: "error: there's no main function. Every program starts at int main().\n" };
  let note = "";
  if (steps && !isGame(code)) {
    const made = await withSteps(code);
    if (made) return made;
    note = "This program can't be gone through step by step, so it just ran.\n";
  }
  const { files, out, said } = await clang([...WARN, "-ferror-limit=6", "main.cpp", ...(isGame(code) ? [...LINK, ...GAME] : LINK)], code);
  return files ? { wasm: files["a.wasm"], warnings: tidy(out + said) + note } : { errors: tidy(out + said) };
}

async function withSteps(code) {
  const tree = await clang([...WARN, "-ferror-limit=6", "-fsyntax-only", "-Xclang", "-ast-dump=json", "main.cpp"], code);
  if (!tree.files) return { errors: tidy(tree.said) };
  let writer;
  try {
    writer = new StepWriter(code, JSON.parse(tree.out));
  } catch (e) {
    globalThis.codrLoud?.(String(e.stack));
    return null;
  }
  for (let round = 0; round < 6; round++) {
    const { files, said } = await clang([...WARN, "-w", "-ferror-limit=0", "-include", "/usr/include/codr_steps.hpp", "main.cpp", ...LINK], writer.write());
    if (files) return { wasm: files["a.wasm"], warnings: tidy(tree.said) };
    globalThis.codrLoud?.(said);
    if (!writer.drop(said)) return null;
  }
  return null;
}

if (typeof WorkerGlobalScope !== "undefined") self.onmessage = async ({ data }) => {
  if (data.files) { globalThis.codrFiles = data.files; }
  try {
    postMessage({ id: data.id, ...await compile(data.code, data.steps) });
  } catch (e) {
    postMessage({ id: data.id, broken: String(e && e.stack || e) });
  }
};
