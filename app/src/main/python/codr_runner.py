"""Runs learner code for the Codr app and streams output back to Kotlin."""
import builtins
import linecache
import sys
import time
import traceback
import types

_cancelled = False

OUT, WARN, ERROR, INFO = 0, 1, 2, 3


class _Stream:
    def __init__(self, sink, kind):
        self.sink = sink
        self.kind = kind

    def write(self, text):
        if text:
            self.sink.onOutput(self.kind, text)
        return len(text)

    def flush(self):
        pass

    def isatty(self):
        return False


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


def run(code, sink, stdin_text, budget_seconds, steps=False):
    global _cancelled
    _cancelled = False
    out = _Stream(sink, OUT)
    err = _Stream(sink, ERROR)
    lines = iter(stdin_text.split("\n")) if stdin_text else iter(())

    def fake_input(prompt=""):
        out.write(str(prompt))
        try:
            value = next(lines)
        except StopIteration:
            raise EOFError("No more input. Type lines into the Input box before running.") from None
        out.write(value + "\n")
        return value

    deadline = time.monotonic() + budget_seconds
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
    old = sys.stdout, sys.stderr, builtins.input
    sys.stdout, sys.stderr, builtins.input = out, err, fake_input
    ok = True
    try:
        # lets tracebacks show the learner's source lines
        linecache.cache["main.py"] = (len(code), None, code.splitlines(True), "main.py")
        compiled = compile(code, "main.py", "exec")
        env = {"__name__": "__main__", "__builtins__": builtins}
        sys.settrace(tracer)
        try:
            exec(compiled, env)
        finally:
            sys.settrace(None)
    except StopScript as e:
        ok = False
        sink.onOutput(INFO if taken[0] > MAX_STEPS else ERROR, str(e) + "\n")
    except SyntaxError as e:
        ok = False
        sink.onOutput(ERROR, "".join(traceback.format_exception_only(type(e), e)))
    except BaseException as e:  # noqa: B036 - we want to report everything to the learner
        ok = False
        te = traceback.TracebackException(type(e), e, e.__traceback__)
        # only show frames from the learner's own code
        te.stack = traceback.StackSummary.from_list([f for f in te.stack if f.filename == "main.py"])
        sink.onOutput(ERROR, "".join(te.format()))
    finally:
        sys.stdout, sys.stderr, builtins.input = old
    return ok
