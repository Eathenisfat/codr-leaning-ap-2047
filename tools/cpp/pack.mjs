// Second half of build.sh: patches YoWASP's bundle, makes the precompiled header and writes the app's files.
//   node pack.mjs <folder with node_modules and usr/> <assets/cpp>
import fs from "node:fs"; import path from "node:path"; import zlib from "node:zlib"; import { execFileSync } from "node:child_process";
import { createRequire } from "node:module"; import { pathToFileURL } from "node:url";
import { FLAGS } from "./flags.js";
const [work, out] = process.argv.slice(2).map((p) => path.resolve(p));
const here = import.meta.dirname, gen = path.join(work, "node_modules/@yowasp/clang/gen");
const esbuild = createRequire(path.join(work, "x.js"))("esbuild");
const tar = () => { execFileSync("tar", ["cf", path.join(work, "usr.tar"), "--mtime=2020-01-01", "--sort=name", "--owner=0", "--group=0", "--format=ustar", "-C", path.join(work, "usr"), "include", "lib"]); return fs.readFileSync(path.join(work, "usr.tar")); };

let b = fs.readFileSync(path.join(gen, "bundle.js"), "utf8");
const swap = (from, to) => { if (!b.includes(from)) throw new Error("the bundle changed: " + from); b = b.replace(from, () => to); };
swap('tarEntry.name.split("/")', 'tarEntry.name.replace(/[/]$/, "").split("/")');
// writing copied the whole file every time, which took longer than compiling; now it grows in bigger steps
swap(`const newData = new Uint8Array(Math.max(this.file.data.length, offset + contents.length));`, `const old = this.file.data, size = Math.max(old.length, offset + contents.length);
    const newData = size <= old.buffer.byteLength - old.byteOffset && old.codrOwn ? new Uint8Array(old.buffer, old.byteOffset, size) : new Uint8Array(new ArrayBuffer(size * 2 + 4096), 0, size);
    newData.codrOwn = true;`);
swap("newData.set(this.file.data);", "if (newData.buffer !== old.buffer) newData.set(old);");
// modules and files come from globalThis.codrFiles instead of the network
b = b.replace(/var modules = async \(fetch3\) => \(\{[\s\S]*?\}\);/, 'var modules = async () => globalThis.codrFiles.modules;');
b = b.replace(/var filesystem = async \(fetch3\) => \(\{[\s\S]*?\}\);/, 'var filesystem = async () => ({ usr: unpackTarFilesystem(globalThis.codrFiles.usr) });');
if ((b.match(/codrFiles/g) || []).length !== 2) throw new Error("the bundle changed");
fs.writeFileSync(path.join(work, "bundle.mjs"), b);

const wasm = ["llvm.core.wasm", "llvm.core2.wasm", "llvm.core3.wasm", "llvm.core4.wasm"];
const ab = (x) => x.buffer.slice(x.byteOffset, x.byteOffset + x.length);
fs.rmSync(path.join(work, "usr/include/codr.pch"), { force: true });
fs.copyFileSync(path.join(here, "all.hpp"), path.join(work, "usr/include/codr.hpp"));
// lots of examples on the internet start with this one; everything in it is in codr.hpp already
fs.mkdirSync(path.join(work, "usr/include/bits"), { recursive: true });
fs.writeFileSync(path.join(work, "usr/include/bits/stdc++.h"), '#include "/usr/include/codr.hpp"\n');
fs.copyFileSync(path.join(here, "steps.hpp"), path.join(work, "usr/include/codr_steps.hpp"));
fs.copyFileSync(path.join(here, "codr_ready.inc"), path.join(work, "usr/include/codr_ready.inc"));
globalThis.codrFiles = { modules: Object.fromEntries(wasm.map((n) => [n, new WebAssembly.Module(fs.readFileSync(path.join(gen, n)))])), usr: ab(tar()) };
const { commands } = await import(pathToFileURL(path.join(work, "bundle.mjs")));
const made = await commands["clang++"]([...FLAGS, "-Xclang", "-fno-pch-timestamp", "-x", "c++-header", "/usr/include/codr.hpp", "-o", "codr.pch"], {}, { fetchProgress: () => {}, decodeASCII: false });
fs.writeFileSync(path.join(work, "usr/include/codr.pch"), made["codr.pch"]);

fs.mkdirSync(out, { recursive: true });
const gz = (n, data) => fs.writeFileSync(path.join(out, n), zlib.gzipSync(data, { level: 9 }));
gz("usr.tar.bin", tar());
for (const n of wasm) gz(n + ".bin", fs.readFileSync(path.join(gen, n)));
for (const [name, target] of [["compiler", "chrome95"], ["runner", "chrome95"]]) esbuild.buildSync({
  entryPoints: [path.join(here, name + ".js")], bundle: true, format: "iife", minify: true, target, outfile: path.join(out, name + ".js"),
  alias: { "clang-bundle": path.join(work, "bundle.mjs") }, nodePaths: [path.join(work, "node_modules")], external: ["node:fs/promises"], logLevel: "warning",
});
console.log(fs.readdirSync(out).map((f) => f + " " + fs.statSync(path.join(out, f)).size).join("\n"));
