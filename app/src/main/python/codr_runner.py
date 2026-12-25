"""Runs learner code for the Codr app and streams output back to Kotlin."""
import builtins
import io
import linecache
import os
import shutil
import sys
import tempfile
import threading
import time
import traceback
import types
import warnings

_cancelled = False

OUT, WARN, ERROR, INFO = 0, 1, 2, 3


class _Stream(io.TextIOBase):
    encoding, errors = "utf-8", "replace"

    def __init__(self, sink, kind):
        self.sink = sink
        self.kind = kind

    def write(self, text):
        if text:
            self.sink.onOutput(self.kind, text)
        return len(text)

    def flush(self):
        pass

    def writable(self):
        return True


class StopScript(BaseException):
    """BaseException so a bare `except Exception` in learner code can't swallow it."""


def cancel():
    global _cancelled
    _cancelled = True


def _show(value, depth=0):
    """Like repr, but short, and without running the learner's own __repr__ on half-made objects."""
    try:
        if isinstance(value, (list, tuple, set, dict)) and len(value) > 30:
            text = f"{type(value).__name__} of {len(value)}"
        elif type(value).__repr__ is object.__repr__:
            inner = getattr(value, "__dict__", {}) if depth == 0 else {}
            text = type(value).__name__ + "(" + ", ".join(f"{k}={_show(v, 1)}" for k, v in list(inner.items())[:12]) + ")"
        else:
            text = repr(value)
    except Exception:
        text = "?"
    return text if len(text) <= 200 else text[:200] + "…"


def _seen(frame):
    """What the code of this frame can see: its own variables and the global ones it uses."""
    found = dict(frame.f_locals)
    if frame.f_locals is not frame.f_globals:
        for n in frame.f_code.co_names:
            if n in frame.f_globals:
                found.setdefault(n, frame.f_globals[n])
    hidden = (types.FunctionType, types.BuiltinFunctionType, types.ModuleType, type, types.MethodType)
    return [(n, v) for n, v in found.items() if not n.startswith(("__", ".")) and not isinstance(v, hidden)]


def _where(frame):
    path = []
    while frame and frame.f_code.co_filename == "main.py":
        name = frame.f_code.co_name
        if name != "<module>":
            path.append({"<lambda>": "a lambda", "<genexpr>": "a generator", "<listcomp>": "a list"}.get(name, name))
        frame = frame.f_back
    path.reverse()
    return " › ".join(path if len(path) < 4 else ["…"] + path[-3:])


MAX_STEPS = 2000


def keep_own(te):
    """Only shows the lines of the learner's own code, also in the errors that caused this one."""
    while te is not None:
        te.stack = traceback.StackSummary.from_list([f for f in te.stack if f.filename == "main.py" or "codr_python" in f.filename])
        for inner in getattr(te, "exceptions", None) or ():
            keep_own(inner)
        te = te.__cause__ or te.__context__


def _fresh_folder():
    """An empty folder for the files a program makes."""
    folder = os.path.realpath(os.path.join(tempfile.gettempdir(), "codr_python"))
    shutil.rmtree(folder, ignore_errors=True)
    os.makedirs(folder, exist_ok=True)
    return folder


def _usual_warnings():
    """What a computer's Python shows. The app's Python would also warn about things like a database left open."""
    warnings.resetwarnings()
    for kind in ResourceWarning, ImportWarning, PendingDeprecationWarning, DeprecationWarning:
        warnings.simplefilter("ignore", kind)
    warnings.filterwarnings("default", category=DeprecationWarning, module="__main__")


def run(code, sink, stdin_text, budget_seconds, steps=False):
    global _cancelled
    _cancelled = False
    out = _Stream(sink, OUT)
    err = _Stream(sink, ERROR)
    typed = io.StringIO(stdin_text)

    def fake_input(prompt=""):
        out.write(str(prompt))
        value = typed.readline()
        if not value:
            raise EOFError("No more input. Type lines into the Input box before running.")
        value = value.removesuffix("\n")
        sink.onOutput(INFO, value + "\n")  # shown, but it isn't something the program printed
        return value

    deadline = time.monotonic() + (1e9 if budget_seconds is None else budget_seconds)
    counter = [0]

    def tracer(frame, event, arg):
        counter[0] += 1
        if counter[0] % 200 == 0:
            if _cancelled:
                raise StopScript("Script stopped")
            if time.monotonic() > deadline:
                raise StopScript(
                    f"Time limit reached ({budget_seconds:g}s). Is there a loop that never ends?")
        if steps and frame.f_code.co_filename == "main.py" and (event == "line" or event == "return" and frame.f_code.co_name == "<module>"):
            taken[0] += 1
            if taken[0] > MAX_STEPS:
                raise StopScript(f"Only the first {MAX_STEPS} steps are kept.")
            sys.settrace(None)  # a __repr__ shouldn't be stepped through
            try:
                row = [str(frame.f_lineno if event == "line" else 0), _where(frame)]
                for n, v in _seen(frame):
                    row += [n, _show(v)]
            finally:
                sys.settrace(tracer)
            sink.onStep("\t".join(x.replace("\t", " ").replace("\n", "\\n") for x in row))
        return tracer

    taken = [0]
    def nap(seconds):
        """time.sleep that Stop can wake up."""
        until = time.monotonic() + seconds
        real_sleep(min(seconds, 0))
        while (left := until - time.monotonic()) > 0:
            if _cancelled:
                raise StopScript("Script stopped")
            if time.monotonic() > deadline:
                raise StopScript(f"Time limit reached ({budget_seconds:g}s).")
            real_sleep(min(left, 0.05))

    def thread_crashed(args):
        if not isinstance(args.exc_value, StopScript):
            report(args.exc_value)

    def report(e):
        te = traceback.TracebackException(type(e), e, e.__traceback__)
        keep_own(te)
        sink.onOutput(ERROR, "".join(te.format()))

    old = sys.stdout, sys.stderr, builtins.input, threading.excepthook, sys.argv, time.sleep, sys.stdin
    real_sleep = time.sleep
    folder, before = os.getcwd() if budget_seconds is None else _fresh_folder(), list(sys.path)
    here = os.getcwd()
    sys.stdout, sys.stderr, builtins.input = out, err, fake_input
    threading.excepthook, sys.argv, time.sleep = thread_crashed, ["main.py"], nap
    sys.stdin = typed
    ok = True
    others = threading.enumerate()
    real_main = sys.modules.get("__main__")
    _usual_warnings()  # also undoes what the program before this one chose
    try:
        # lets tracebacks show the learner's source lines
        os.chdir(folder)
        sys.path.insert(0, folder)
        linecache.cache["main.py"] = (len(code), None, code.splitlines(True), "main.py")
        compiled = compile(code, "main.py", "exec")
        # a real module, so that dataclasses, pickle and typing can find what's in it
        main = types.ModuleType("__main__")
        main.__builtins__ = builtins
        real_main, sys.modules["__main__"] = sys.modules.get("__main__"), main
        env = main.__dict__
        # a game has no time limit and a process of its own, which can just be ended
        if budget_seconds is not None:
            threading.settrace(tracer)
            sys.settrace(tracer)
        try:
            exec(compiled, env)
        finally:
            sys.settrace(None)
            # like Python itself, wait for threads that are still busy
            for t in threading.enumerate():
                if isinstance(t, threading.Thread) and t not in others and not t.daemon:
                    while t.is_alive():
                        if _cancelled or time.monotonic() > deadline:
                            raise StopScript("Script stopped" if _cancelled else f"Time limit reached ({budget_seconds:g}s). Is a thread still busy?")
                        t.join(0.05)
            threading.settrace(None)
    except StopScript as e:
        ok = False
        sink.onOutput(INFO if taken[0] > MAX_STEPS else ERROR, str(e) + "\n")
    except SystemExit as e:  # sys.exit() is a normal way to end
        if e.code not in (None, 0):
            ok = False
            sink.onOutput(ERROR if isinstance(e.code, str) else INFO, f"{e.code}\n" if isinstance(e.code, str) else f"Ended with exit code {e.code}\n")
    except SyntaxError as e:
        ok = False
        if e.filename == "main.py":
            sink.onOutput(ERROR, "".join(traceback.format_exception_only(type(e), e)))
        else:
            report(e)
    except BaseException as e:  # noqa: B036 - we want to report everything to the learner
        ok = False
        report(e)
    finally:
        threading.settrace(None)
        for name, m in list(sys.modules.items()):  # modules the program made itself
            if str(getattr(m, "__file__", None) or "").startswith(folder):
                del sys.modules[name]
        if real_main is not None:
            sys.modules["__main__"] = real_main
        sys.path[:] = before
        try:
            os.chdir(here)
        except OSError:
            pass
        sys.stdout, sys.stderr, builtins.input, threading.excepthook, sys.argv, time.sleep, sys.stdin = old
    return ok
