// The C++ compiler, in a worker of its own: Clang and LLD built to WebAssembly by YoWASP.
import { commands } from "clang-bundle";
import { FLAGS } from "./flags.js";
import { missing } from "./includes.js";

const text = new TextDecoder();

/** Compiles main.cpp. Gives { wasm, errors, warnings }. */
export async function compile(code) {
  const lost = missing(code.split('\n#line 1 "check"')[0]);
  if (lost) return { errors: lost };
  if (!/\bmain\s*\(/.test(code)) return { errors: "error: there's no main function. Every program starts at int main().\n" };
  let said = "";
  const collect = (b) => { if (b) said += text.decode(b, { stream: true }); };
  const args = [...FLAGS, "-Wall", "-Wno-unused-variable", "-Wno-unused-but-set-variable", "-ferror-limit=6", "-ftemplate-backtrace-limit=3",
    "-include-pch", "/usr/include/codr.pch", "main.cpp", "/usr/lib/wasm32-wasip1/wrap.o",
    "-lunwind", "-Wl,--wrap=__main_void", "-Wl,-z,stack-size=524288", "-Wl,--export=__stack_pointer", "-o", "a.wasm"];
  const tidy = () => said.replace(/^clang.*: warning: .*\n/gm, "")
   .replace(/^\d+ (warning|error)s?( and \d+ errors?)? generated\.\n/gm, "").replace(/\/usr\/include\/(c\+\+\/v1\/|wasm32-wasip1\/)?/g, "")
    .replace(/^wasm-ld: error: .*undefined symbol: (.*)$/gm, (_, s) => s === "main" || s === "__main_void"
      ? "error: there's no main function" : "error: " + s + " is declared but never given a body");
  try {
    const out = await commands["clang++"](args, { "main.cpp": code }, { stdout: collect, stderr: collect, decodeASCII: false, fetchProgress: () => {} });
    return { wasm: out["a.wasm"], warnings: tidy() };
  } catch (e) {
    if (!("code" in e)) throw e;
    return { errors: tidy() || String(e) };
  }
}

if (typeof WorkerGlobalScope !== "undefined") self.onmessage = async ({ data }) => {
  if (data.files) { globalThis.codrFiles = data.files; }
  try {
    postMessage({ id: data.id, ...await compile(data.code) });
  } catch (e) {
    postMessage({ id: data.id, broken: String(e && e.stack || e) });
  }
};
