#!/bin/bash
# Runs the runtime's own tests on a computer:  CODR_LUAU_HOST=path/to/codr_luau_host tools/check.sh
# A test prints "all good" when it's happy. "-- mode: --3d" or "-- mode: --play" on its first line picks the mode.
cd "$(dirname "$0")/.." || exit 1
exec python3 - "${CODR_LUAU_HOST:?set this to the built codr_luau_host}" "$@" <<'PY'
import concurrent.futures, glob, os, re, subprocess, sys, threading
host, wanted = sys.argv[1], sys.argv[2:]
files = [f for f in sorted(glob.glob("tools/tests/*.luau")) if not wanted or any(w in f for w in wanted)]
def run(f):
    text = open(f).read()
    m = re.match(r"-- mode: (\S+)", text)
    events = re.search(r"^-- EVENTS: (.*)", text, re.M)
    env = dict(os.environ, CODR_EVENTS=events[1]) if events else None
    p = subprocess.Popen([host, "app/src/main/assets/luau/shim.luau", f] + ([m[1]] if m else []), stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, env=env)
    stop = threading.Timer(60, p.kill)
    stop.start()
    out = []
    for line in p.stdout:
        out.append(line)
        if re.search(r"^all good|^\d+ failed", line):
            break
    p.kill()
    stop.cancel()
    return f, out, bool(out) and out[-1].startswith("all good") and not any(l.startswith("[error]") for l in out)
with concurrent.futures.ThreadPoolExecutor(3) as pool:
    results = list(pool.map(run, files))
for f, out, ok in results:
    print("ok  " if ok else "FAIL", f)
    if not ok:
        print("".join(out[-30:]))
sys.exit(not all(r[2] for r in results))
PY
