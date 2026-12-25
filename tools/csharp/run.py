#!/usr/bin/env python3
"""Compiles and runs C# on a computer the way the app does.  CODR_NET is the folder tools/csharp/build.sh was given.
    run.py file.cs                (input comes from stdin)
    run.py --jobs jobs.json       [{ id, code, input }] in, a line of JSON for each out: { id, ok, out, all }"""
import json, os, subprocess, sys, threading

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "../raylib"))
from player import Play

W = os.environ.get("CODR_NET") or sys.exit("set CODR_NET to the folder tools/csharp/build.sh was given")


class Net:
    p = None

    def start(self, **more):
        self.p = subprocess.Popen([W + "/host", W + "/net", W + "/hostout", "run"], stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.PIPE, **more)

    def play(self, code, script):
        """A game gets a process of its own: raylib and the window stay in it."""
        with Play(script) as play:
            net = Net()
            net.start(env=play.env, cwd=play.folder)
            r = net.run(code, limit=25)
            if net.p.poll() is None:
                net.p.kill()
                net.p.wait()
            return r | {"mark": play.mark()}

    def run(self, code, given="", limit=15, steps=None):
        """With a list for steps, it's gone through step by step and each row is added to it."""
        code = ("\1" if steps is not None else "") + code
        if self.p is None or self.p.poll() is not None:
            self.start()
        p, code, given = self.p, code.encode(), given.encode()
        p.stdin.write(b"%d %d\n" % (len(code), len(given)) + code + given)
        p.stdin.flush()
        stop = threading.Timer(limit, p.kill)
        stop.start()
        out, everything, ok, compiled, leaving = "", "", None, False, False
        while ok is None:
            head = p.stdout.readline()
            if not head:
                everything += "\n(the process ended: time limit, too much memory or the stack is full)"
                break
            kind, n = map(int, head.split())
            text = p.stdout.read(n).decode()
            if kind == 5:
                ok = text[0] == "1"
                leaving = text.endswith("x")
            elif kind == 6:
                steps.append(text)
            elif kind == 4:
                compiled = True
            else:
                everything += text
                out += text if kind == 0 else ""
        stop.cancel()
        if not ok or leaving:  # what the program left behind goes too
            p.kill()
            p.wait()
        return {"ok": bool(ok), "compiled": compiled, "out": out, "all": everything}


if __name__ == "__main__":
    net = Net()
    if sys.argv[1] == "--jobs":
        for j in json.load(open(sys.argv[2])):
            print(json.dumps({"id": j["id"], **(net.play(j["code"], j["play"]) if "play" in j else net.run(j["code"], j.get("input", "")))}), flush=True)
    else:
        r = net.run(open(sys.argv[1]).read(), "" if sys.stdin.isatty() else sys.stdin.read())
        print(r["all"], end="")
        sys.exit(not r["ok"])
    if net.p:
        net.p.kill()
