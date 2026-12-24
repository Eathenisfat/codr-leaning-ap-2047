#!/usr/bin/env python3
"""Runs programs in the debug app on a phone or emulator that adb can see, with the app's own runners.

    on_phone.py java file.java ...         runs those files
    on_phone.py java --course [start ...]  runs every example, solution and check of the course
    on_phone.py cpp --jobs jobs.json       [{ id, code, input, stop: ms }]

PATIENCE=10 gives everything ten times as long, for an emulator without hardware help.
"""
import json, os, subprocess, sys, time

ADB = os.environ.get("ADB", "adb")


def adb(*a):
    return subprocess.run([ADB, *a], capture_output=True, text=True).stdout


def run(language, jobs, limit=600):
    """Gives {id: result}. Results so far are kept if the time is up."""
    adb("shell", "am", "force-stop", "com.codr.app")
    adb("shell", "run-as com.codr.app rm -f files/results.jsonl")
    subprocess.run([ADB, "shell", "run-as com.codr.app sh -c 'mkdir -p files; cat > files/jobs.json'"], input=json.dumps(jobs).encode())
    adb("shell", "am", "start", "-n", "com.codr.app/.JobsActivity", "--es", "language", language, "--ei", "patience", os.environ.get("PATIENCE", "1"))
    end = time.time() + limit
    lines = []
    while time.time() < end:
        time.sleep(1)
        lines = [json.loads(l) for l in adb("shell", "run-as com.codr.app cat files/results.jsonl").splitlines() if l.startswith("{") and l.endswith("}")]
        if any(l["id"] == "end" for l in lines):
            break
    return {l["id"]: l for l in lines}


if __name__ == "__main__":
    language, rest = sys.argv[1], sys.argv[2:]
    if rest[0] == "--course":
        sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
        import build_content
        sys.exit(build_content.verify_on(language, rest[1:], lambda jobs: run(language, jobs, 3000)))
    jobs = json.load(open(rest[1])) if rest[0] == "--jobs" else [{"id": p, "code": open(p).read()} for p in rest]
    for k, r in run(language, jobs, 280 * int(os.environ.get("PATIENCE", "1"))).items():
        print(f"## {k} {r.get('ok', '')} {r.get('ms', '')} ms\n{r.get('all', '')}")
