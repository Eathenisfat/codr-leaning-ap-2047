"""Runs Python programs with the app's own runner, for build_content.py --verify.
stdin: [{"code": ..., "input": ...}, ...]; stdout: [{"out": [[kind, text], ...], "ok": ..., "mark": ...}, ...]"""
import json
import os
import sys
import tempfile
sys.path.insert(0, os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "app", "src", "main", "python"))
import codr_runner


class Sink:
    def __init__(self):
        self.out, self.mark = [], None

    def onOutput(self, kind, text):
        if self.mark is None:
            if "\1" in text:
                self.mark = text.split("\1", 1)[1].strip()
                codr_runner.cancel()
            else:
                self.out.append([kind, text])


def play(job):
    """A game, in a process of its own."""
    import subprocess
    sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "raylib"))
    from player import Play
    with Play(job["play"]) as p:
        try:
            r = subprocess.run([sys.executable, "-B", os.path.abspath(__file__), "game"], input=json.dumps(job), capture_output=True, text=True, env=p.env, cwd=p.folder, timeout=25)
        except subprocess.TimeoutExpired:
            return {"out": [[2, "time limit"]], "ok": False, "mark": None}
        if r.returncode:
            return {"out": [[2, "ended suddenly: " + r.stderr[-500:]]], "ok": False, "mark": p.mark()}
        return json.loads(r.stdout) | {"mark": p.mark()}


if sys.argv[1:] == ["game"]:
    job, sink = json.load(sys.stdin), Sink()
    ok = codr_runner.run(job["code"], sink, "", None)
    json.dump({"out": sink.out, "ok": ok}, sys.stdout)
    sys.exit()

with tempfile.TemporaryDirectory() as folder:
    tempfile.tempdir = folder  # so that several of these can run at once
    results = []
    for job in json.load(sys.stdin):
        if "play" in job:
            results.append(play(job))
            continue
        sink = Sink()
        ok = codr_runner.run(job["code"], sink, job.get("input", ""), 10.0)
        results.append({"out": sink.out, "ok": ok, "mark": sink.mark})
    json.dump(results, sys.stdout)
