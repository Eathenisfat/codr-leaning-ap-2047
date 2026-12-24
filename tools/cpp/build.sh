#!/bin/bash
# Makes app/src/main/assets/cpp from scratch. Only needed when tools/cpp or a version below changes.
#   tools/cpp/build.sh <work folder>            everything (downloads about 400 MB)
#   tools/cpp/build.sh <work folder> pack       only wrap.cpp, the ready-made header and the app's files
set -e
here=$(cd "$(dirname "$0")" && pwd); out=$here/../../app/src/main/assets/cpp
mkdir -p "$1"; cd "$1"; W=$PWD
SDK=32 LLVM=22.1.0 CLANG=22.0.0-git20695-13 SHIM=0.4.2
EH="-fwasm-exceptions -mllvm -wasm-use-legacy-eh=true -fdeclspec"   # the older form of exceptions: more phones know it
if [ "$2" != pack ]; then
  mkdir -p sdk src
  curl -sSfL "https://github.com/WebAssembly/wasi-sdk/releases/download/wasi-sdk-$SDK/wasi-sdk-$SDK.0-x86_64-linux.tar.gz" | tar xz -C sdk --strip-components=1
  curl -sSfL "https://github.com/llvm/llvm-project/releases/download/llvmorg-$LLVM/llvm-project-$LLVM.src.tar.xz" | tar xJ -C src --strip-components=1 \
    --wildcards '*/runtimes/*' '*/libcxx/*' '*/libcxxabi/*' '*/libunwind/*' '*/libc/*' '*/cmake/*' '*/llvm/cmake/*' '*/llvm/utils/llvm-lit/*' '*/compiler-rt/lib/builtins/wasm/*'
  # the standard library as published has no exceptions, so it's built again with them
  cmake -G Ninja -S src/runtimes -B build -DCMAKE_TOOLCHAIN_FILE=$W/sdk/share/cmake/wasi-sdk-p1.cmake -DWASI_SDK_PREFIX=$W/sdk \
    -DCMAKE_BUILD_TYPE=MinSizeRel -DCMAKE_INSTALL_PREFIX=$W/lib -DLLVM_ENABLE_RUNTIMES="libunwind;libcxx;libcxxabi" \
    -DCMAKE_C_COMPILER_WORKS=ON -DCMAKE_CXX_COMPILER_WORKS=ON -DUNIX=ON -DLIBCXX_ENABLE_SHARED=OFF \
    -DLIBCXX_ENABLE_THREADS=ON -DLIBCXX_HAS_PTHREAD_API=ON -DLIBCXX_ENABLE_EXCEPTIONS=ON -DLIBCXX_ENABLE_FILESYSTEM=ON \
    -DLIBCXX_ENABLE_ABI_LINKER_SCRIPT=OFF -DLIBCXX_CXX_ABI=libcxxabi -DLIBCXX_HAS_MUSL_LIBC=OFF -DLIBCXX_ABI_VERSION=2 \
    -DLIBCXX_INCLUDE_TESTS=OFF -DLIBCXX_INCLUDE_BENCHMARKS=OFF -DLIBCXXABI_ENABLE_EXCEPTIONS=ON -DLIBCXXABI_ENABLE_SHARED=OFF \
    -DLIBCXXABI_SILENT_TERMINATE=OFF -DLIBCXXABI_ENABLE_THREADS=ON -DLIBCXXABI_HAS_PTHREAD_API=ON -DLIBCXXABI_USE_LLVM_UNWINDER=ON \
    -DLIBCXXABI_INCLUDE_TESTS=OFF -DLIBUNWIND_ENABLE_SHARED=OFF -DLIBUNWIND_ENABLE_THREADS=OFF -DLIBUNWIND_USE_COMPILER_RT=ON \
    -DLIBUNWIND_INCLUDE_TESTS=OFF -DCMAKE_C_FLAGS="$EH" -DCMAKE_CXX_FLAGS="$EH"
  ninja -C build install
  sdk/bin/clang $EH -c src/compiler-rt/lib/builtins/wasm/__cpp_exception.S -o tag.o
  sdk/bin/llvm-ar rcs lib/lib/libunwind.a tag.o

  npm init -y >/dev/null; npm i @yowasp/clang@$CLANG @bjorn3/browser_wasi_shim@$SHIM esbuild
  # the package's own files, less what plain C++ doesn't use, with the library from above
  mkdir -p usr; tar xf node_modules/@yowasp/clang/gen/llvm-resources.tar -C usr
  rm -rf usr/share usr/include/c++ usr/include/{cuda,zos}_wrappers usr/include/velintrin* usr/lib/wasm32-wasip1/{*.so,libc++*} usr/lib/wasm32-unknown-wasip1/libclang_rt.profile.a
  cp -r lib/include/c++ usr/include/; rm -rf usr/include/c++/v1/__cxx03
  cp lib/lib/{libc++,libc++abi,libunwind}.a usr/lib/wasm32-wasip1/
fi
clang=sdk/bin/clang++; [ -x $clang ] || clang=$WASI_CLANG
$clang -std=c++23 -fwasm-exceptions -mllvm -wasm-use-legacy-eh=true -D_LIBCPP_HARDENING_MODE=_LIBCPP_HARDENING_MODE_DEBUG \
  -nostdinc++ -isystem usr/include/c++/v1 -ffunction-sections -Os -c "$here/wrap.cpp" -o usr/lib/wasm32-wasip1/wrap.o
node "$here/pack.mjs" . "$out"
