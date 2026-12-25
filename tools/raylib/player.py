"""Plays a game on a computer: hands the script to raylib (cpp/raylib/codr_native.c) and reads what it found.
Needs CODR_RAYLIB, a build of libraylib.so for this computer, and EGL (EGL_PLATFORM=surfaceless without a screen)."""
import os, shutil, tempfile

FILES = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../../app/src/main/assets/game")


class Play:
    """with Play(script) as p: run something with env=p.env, cwd=p.folder; then p.mark() is "ok", what's wrong or None"""
    def __init__(self, script):
        self.script = script

    def __enter__(self):
        self.folder = tempfile.mkdtemp()
        for f in os.listdir(FILES):
            os.symlink(os.path.abspath(os.path.join(FILES, f)), os.path.join(self.folder, f))
        self.env = os.environ | {"CODR_PLAY": self.folder + "/.play", "CODR_SAY": self.folder + "/.say"}
        self.env.setdefault("EGL_PLATFORM", "surfaceless")
        open(self.folder + "/.play", "w").write(self.script)
        return self

    def mark(self):
        said = open(self.folder + "/.say").read() if os.path.exists(self.folder + "/.say") else ""
        return said.partition("\1")[2].partition("\n")[0].strip() or None

    def __exit__(self, *a):
        shutil.rmtree(self.folder)
