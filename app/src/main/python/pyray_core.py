"""What pyray.py is built on: finds libraylib.so, and turns C's rules into messages somebody can use."""
import ctypes
import os
from ctypes import (ArgumentError, POINTER, Structure, c_bool, c_char, c_char_p, c_double, c_float, c_int, c_long, c_ubyte,
                    c_uint, c_void_p)
from enum import IntEnum

__all__ = ["IntEnum", "c_bool", "c_char", "c_char_p", "c_double", "c_float", "c_int", "c_long", "c_ubyte", "c_uint", "c_void_p"]

_lib = ctypes.CDLL(os.environ.get("CODR_RAYLIB") or "libraylib.so")


class _Base(Structure):
    def __repr__(self):
        return type(self).__name__ + "(" + ", ".join(_round(getattr(self, f[0])) for f in self._fields_) + ")"

    def __eq__(self, other):
        return type(other) is type(self) and bytes(self) == bytes(other)

    __hash__ = None


def _round(v):
    return f"{v:.6g}" if isinstance(v, float) else repr(v)


def _struct(name, fields):
    kinds = dict(fields)

    def init(self, *args, **named):
        if len(args) > len(fields):
            raise TypeError(f"{name} has {len(fields)} values ({', '.join(kinds)}), not {len(args)}")
        if name == "Color" and len(args) == 3:
            args += (255,)
        for (field, _), value in zip(fields, args):
            setattr(self, field, value)
        for field, value in named.items():
            if field not in kinds:
                raise TypeError(f"{name} has no {field}. It has {', '.join(kinds)}.")
            setattr(self, field, value)

    def put(self, field, value):
        kind = kinds.get(field)
        if kind is None:
            raise AttributeError(f"{name} has no {field}. It has {', '.join(kinds)}.")
        try:
            object.__setattr__(self, field, kind(*value) if isinstance(value, (tuple, list)) and issubclass(kind, Structure) else value)
        except TypeError:
            raise TypeError(f"{name}'s {field} should be {_called(kind)}, not {value!r}") from None

    return type(name, (_Base,), {"_fields_": fields, "__init__": init, "__setattr__": put, "__module__": "pyray"})


def _called(kind):
    return {c_int: "a whole number", c_uint: "a whole number", c_long: "a whole number", c_ubyte: "a whole number from 0 to 255", c_float: "a number", c_double: "a number",
            c_bool: "True or False", c_char: "one character"}.get(kind) or getattr(kind, "__name__", "something else")


def _function(c_name, name, back, params, about):
    f = getattr(_lib, c_name)
    kinds, change = [], []
    for i, (_, how, kind) in enumerate(params):
        if how == "text":
            kinds.append(c_char_p)
            change.append((i, _text))
        elif how == "raw":
            kinds.append(c_void_p)
            change.append((i, _raw))
        elif how == "array":
            kinds.append(POINTER(kind))
            change.append((i, _array(kind)))
        elif how == "inout":
            kinds.append(POINTER(kind))
        else:
            kinds.append(kind)
            if issubclass(kind, Structure):
                change.append((i, _loose(kind)))
    f.argtypes, f.restype = kinds, back
    count, text_back = len(params), back is c_char_p

    def call(*args):
        if len(args) != count:
            raise TypeError(f"{name} needs {count} value{'s' * (count != 1)}, and got {len(args)}: {name}({', '.join(p[0] for p in params)})")
        if change:
            args = list(args)
            for i, turn in change:
                args[i] = turn(args[i])
        try:
            r = f(*args)
        except ArgumentError as e:
            i = int(str(e).split()[1].rstrip(":")) - 1
            raise TypeError(f"{name}: {params[i][0]} should be {_called(params[i][2])}, not {args[i]!r}") from None
        return r.decode("utf-8", "replace") if text_back and r is not None else r

    call.__name__ = call.__qualname__ = name
    call.__doc__ = f"{name}({', '.join(p[0] for p in params)})\n{about}"
    call.__module__ = "pyray"
    return call


def _text(s):
    return s.encode() if isinstance(s, str) else s


def _loose(kind):
    def turn(v):
        return kind(*v) if isinstance(v, (tuple, list)) else v
    return turn


def _array(kind):
    make = _loose(kind) if issubclass(kind, Structure) else lambda v: v

    def turn(vs):
        return (kind * len(vs))(*(make(v) for v in vs)) if isinstance(vs, (tuple, list)) else vs
    return turn


def _raw(v):
    if isinstance(v, Structure):
        return ctypes.cast(ctypes.pointer(v), c_void_p)
    if isinstance(v, (int, float)):
        v = [v]
    if isinstance(v, (tuple, list)):
        kind = c_int if all(isinstance(x, int) for x in v) else c_float
        return ctypes.cast((kind * len(v))(*v), c_void_p)
    return v
