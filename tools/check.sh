#!/bin/sh
# Runs the Luau runtime's own tests (tools/tests/*.luau). Needs tools/luau_host built (see README).
cd "$(dirname "$0")/.." || exit 1
fail=0
for t in tools/tests/*.luau; do
  mode=$(sed -n '1s/^-- mode: //p' "$t")
  out=$("${CODR_LUAU_HOST:-/tmp/luauhost/codr_luau_host}" app/src/main/assets/luau/shim.luau "$t" $mode 2>&1)
  if [ $? -ne 0 ] || echo "$out" | grep -q '^\[error\]' || ! echo "$out" | grep -q '^all good$'; then
    echo "FAIL $t"; echo "$out" | grep -v '^\[part' | tail -12; fail=1
  else echo "ok   $t"; fi
done
exit $fail
