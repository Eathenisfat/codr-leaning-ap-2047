// Used for the precompiled header and for every program: the two have to match.
export const FLAGS = ["-std=c++23", "-fwasm-exceptions", "-mllvm", "-wasm-use-legacy-eh=true",
  "-fsanitize=null,return,integer-divide-by-zero,signed-integer-overflow,shift,array-bounds,unreachable", "-fno-sanitize-recover=all", "-fsanitize-minimal-runtime",
  "-D_LIBCPP_HARDENING_MODE=_LIBCPP_HARDENING_MODE_DEBUG"];
