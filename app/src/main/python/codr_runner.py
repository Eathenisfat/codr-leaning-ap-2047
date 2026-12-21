"""Runs learner code for the Codr app and streams output back to Kotlin."""
import builtins
import linecache
import sys
import time
import traceback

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


def run(code, sink, stdin_text, budget_seconds):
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
        return tracer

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
        sink.onOutput(ERROR, str(e) + "\n")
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
