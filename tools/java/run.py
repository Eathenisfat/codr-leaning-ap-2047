#!/usr/bin/env python3
"""Compiles Java with the app's compiler and runs it on this computer's Java.  CODR_JAVA is the folder tools/java/build.sh was given.
    run.py File.java              (input comes from stdin)
    run.py --jobs jobs.json       [{ id, code, input }] in, a line of JSON for each out: { id, ok, out, all }"""
import json, os, re, subprocess, sys, tempfile

W = os.environ.get("CODR_JAVA") or sys.exit("set CODR_JAVA to the folder tools/java/build.sh was given")
LIBRARY = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../../app/src/main/assets/java/library.bin")
JAVA = ["java", "-XX:TieredStopAtLevel=1", "-XX:+UseSerialGC", "-Xmx400m", "-cp", f"{W}/classes:{W}/ecj.jar:{W}/r8.jar:{W}/asm.jar:{W}/asm-commons.jar:{W}/asm-tree.jar", "Run", LIBRARY]


def run(jobs, steps=False):
    """With steps, each result also has a list of them."""
    more = ["steps"] if steps else []
    with tempfile.TemporaryDirectory() as d:
        for i, j in enumerate(jobs):
            open(f"{d}/{i}.java", "w").write(j["code"])
        p = subprocess.run(JAVA + ["compile", d] + more, capture_output=True, text=True)
        if p.returncode:
            raise RuntimeError(p.stderr)
        for i, j in enumerate(jobs):
            read = lambda n: open(f"{d}/{i}/{n}").read() if os.path.exists(f"{d}/{i}/{n}") else ""
            errors, warnings, main = read("errors"), read("warnings"), read("main")
            if errors or not main:
                yield {"id": j["id"], "ok": False, "compiled": False, "out": "", "all": errors or "error: there's no main method"}
                continue
            try:
                p = subprocess.run(JAVA + ["run", f"{d}/{i}", main] + more, input=j.get("input", ""), capture_output=True, text=True, timeout=12)
                said, ok = p.stdout, p.returncode == 0
            except subprocess.TimeoutExpired as e:
                said, ok = (e.stdout or b"").decode() + "time limit", False
            rows = re.findall("\4([^\5]*)\5", said)
            said = re.sub("\4[^\5]*\5", "", said)
            yield {"id": j["id"], "ok": ok, "compiled": True, "steps": rows, "out": re.sub("\2[^\3]*\3", "", said), "all": warnings + re.sub("[\2\3]", "", said)}


if __name__ == "__main__":
    if sys.argv[1] == "--jobs":
        for r in run(json.load(open(sys.argv[2]))):
            print(json.dumps(r), flush=True)
    else:
        r = next(run([{"id": 0, "code": open(sys.argv[1]).read(), "input": "" if sys.stdin.isatty() else sys.stdin.read()}]))
        print(r["all"], end="")
        sys.exit(not r["ok"])
