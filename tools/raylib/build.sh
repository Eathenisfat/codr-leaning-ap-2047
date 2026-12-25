#!/bin/bash
# raylib as WebAssembly: a library that C++ programs are linked with, and a module for JavaScript.
#   tools/raylib/build.sh <work folder of tools/cpp/build.sh>      WASI_SDK can name another wasi-sdk
# Afterwards run tools/cpp/build.sh <work folder> pack, which puts the library with the compiler's files.
set -e
here=$(cd "$(dirname "$0")" && pwd); main=$here/../../app/src/main; R=$main/cpp/raylib
W=$(cd "$1" && pwd); SDK=${WASI_SDK:-$W/sdk}; NDK=${ANDROID_HOME:?}/ndk/27.0.12077973/toolchains/llvm/prebuilt/linux-x86_64/sysroot/usr/include
python3 "$here/bind.py"
B=$W/raylib; mkdir -p "$B/gl/GLES3" "$B/gl/KHR" "$B/gl/GLES2"; cd "$B"
# OpenGL's functions come from the page
python3 -I - "$NDK/GLES3/gl3.h" gl/GLES3/gl3.h <<'P'
import re, sys
s = open(sys.argv[1]).read()
s = re.sub(r'^GL_APICALL (.*?)\s*GL_APIENTRY (gl\w+)', r'__attribute__((import_module("gl"), import_name("\2"))) \1 \2', s, flags=re.M)
open(sys.argv[2], "w").write(s)
P
cp "$NDK/GLES3/gl3platform.h" gl/GLES3/; cp "$NDK/KHR/khrplatform.h" gl/KHR/; cp "$NDK"/GLES2/gl2{,ext,platform}.h gl/GLES2/
flags=(--target=wasm32-wasip1 -O2 -w -DPLATFORM_CODR -DPLATFORM_CODR_WEB -DGRAPHICS_API_OPENGL_ES3 -D_GNU_SOURCE -D_WASI_EMULATED_SIGNAL -D_WASI_EMULATED_PROCESS_CLOCKS -DSTBI_NO_THREAD_LOCALS -DMA_NO_RUNTIME_LINKING '-Dsched_get_priority_min(p)=0' '-Dsched_get_priority_max(p)=0' '-Dpthread_attr_getschedparam(a,s)=1' '-Dpthread_attr_setschedparam(a,s)=1' -ffunction-sections -fdata-sections -Igl "-I$R")
for f in "$R"/{rcore,rshapes,rtextures,rtext,rmodels,raudio,utils}.c "$here/web.c"; do "$SDK/bin/clang" "${flags[@]}" -c "$f" -o $(basename "$f" .c).o & done; wait
rm -f libraylib.a; "$SDK/bin/llvm-ar" rcs libraylib.a *.o
for l in signal process-clocks; do cp "$SDK/share/wasi-sysroot/lib/wasm32-wasip1/libwasi-emulated-$l.a" "$W/usr/lib/wasm32-wasip1/" 2>/dev/null || true; done
cp libraylib.a "$W/usr/lib/wasm32-wasip1/"; cp "$R"/{raylib,raymath,rlgl}.h "$W/usr/include/"
# for JavaScript: everything in one module
"$SDK/bin/clang" --target=wasm32-wasip1 -mexec-model=reactor -O2 *.o -o raylib.wasm -lwasi-emulated-signal -lwasi-emulated-process-clocks -Wl,--gc-sections,-z,stack-size=1048576,--strip-all \
  $(sed 's/^/-Wl,--export=/' "$here/exports.txt") -Wl,--export=malloc,--export=free
gzip -9nc raylib.wasm > "$main/assets/js/raylib.wasm.bin"
node -e 'require(process.argv[1] + "/node_modules/esbuild").buildSync({ entryPoints: [process.argv[2] + "/glue.js"], bundle: true, format: "iife", globalName: "Raylib", minify: true, target: "chrome95",
  nodePaths: [process.argv[1] + "/node_modules"], outfile: process.argv[2] + "/../../app/src/main/assets/js/raylib.js" })' "$W" "$here"
ls -la "$main/assets/js/raylib.js" libraylib.a raylib.wasm "$main/assets/js/raylib.wasm.bin"
