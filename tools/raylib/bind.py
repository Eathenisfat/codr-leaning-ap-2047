#!/usr/bin/env python3
"""Writes the parts that let Python, Java and JavaScript use raylib, from raylib's own description of itself (api.json,
made by raylib's parser) and the function heads in raymath.h. C++ uses raylib.h, and C# the Raylib-cs package.

    bind.py        writes python/pyray.py, java com/raylib/*.java, cpp/raylib/codr_java.c, tools/raylib/js_api.json
                   and exports.txt (what the WebAssembly version has to offer)
"""
import json, os, re

HERE = os.path.dirname(os.path.abspath(__file__))
MAIN = os.path.join(HERE, "../../app/src/main")
api = json.load(open(os.path.join(HERE, "api.json")))
ALIAS = {a["name"]: a["type"] for a in api["aliases"]}
STRUCTS = {s["name"]: [(f["type"], f["name"]) for f in s["fields"]] for s in api["structs"]}
SKIP_STRUCTS = {"VrDeviceInfo", "VrStereoConfig", "AutomationEvent", "AutomationEventList", "FilePathList", "ModelAnimation", "BoneInfo", "Transform", "MaterialMap", "GlyphInfo"}
SMALL = {"int": 4, "unsigned int": 4, "float": 4, "bool": 1, "unsigned char": 1, "char": 1, "double": 8, "long": 8}
COLORS = [(d["name"], [int(x) for x in re.findall(r"\d+", d["value"])]) for d in api["defines"] if d["type"] == "COLOR"]
ENUMS = [(e["name"], [(v["name"], v["value"]) for v in e["values"]]) for e in api["enums"]]
MORE = [("MOUSE_LEFT_BUTTON", 0), ("MOUSE_RIGHT_BUTTON", 1), ("MOUSE_MIDDLE_BUTTON", 2), ("MATERIAL_MAP_DIFFUSE", 0), ("MATERIAL_MAP_SPECULAR", 1)]
# these hand over raw memory or C functions, or do nothing on a phone
SKIP = set("""SetWindowIcons GetWindowHandle SetTraceLogCallback SetLoadFileDataCallback SetSaveFileDataCallback SetLoadFileTextCallback
SetSaveFileTextCallback MemAlloc MemRealloc MemFree TraceLog TextFormat TextJoin TextSplit TextAppend TextCopy LoadRandomSequence UnloadRandomSequence
LoadFileData UnloadFileData SaveFileData ExportDataAsCode CompressData DecompressData EncodeDataBase64 DecodeDataBase64 ComputeCRC32 ComputeMD5
ComputeSHA1 SetAutomationEventList LoadImageColors LoadImagePalette UnloadImageColors UnloadImagePalette ExportImageToMemory GetPixelColor SetPixelColor
LoadFontData GenImageFontAtlas UnloadFontData UnloadCodepoints LoadCodepoints LoadUTF8 UnloadUTF8 LoadMaterials LoadModelAnimations UnloadModelAnimations
LoadWaveSamples UnloadWaveSamples SetAudioStreamCallback AttachAudioStreamProcessor DetachAudioStreamProcessor AttachAudioMixedProcessor
DetachAudioMixedProcessor LoadFileText UnloadFileText SaveFileText""".split())


def real(t):
    return ALIAS.get(t, t)


def kind(p):
    """How a parameter crosses over: (kind, element type), or None."""
    t = p["type"].strip()
    if t in SMALL:
        return "prim", t
    if t == "const char *":
        return "text", None
    if real(t) in STRUCTS:
        return ("struct", real(t)) if real(t) not in SKIP_STRUCTS else None
    if t.endswith("*") and not t.endswith("**"):
        e = real(t[:-1].replace("const", "").strip())
        many = t.startswith("const") or p["name"] in ("points", "codepoints")
        if e == "void" or t == "const unsigned char *":
            return "raw", None
        if e in STRUCTS and e not in SKIP_STRUCTS:
            return ("array" if many else "inout"), e
        if e in ("int", "float"):
            return ("array" if many else "inout"), e
    return None


def functions():
    seen, all_ = set(), list(api["functions"])
    math = open(os.path.join(MAIN, "cpp/raylib/raymath.h")).read()
    for ret, name, ps in re.findall(r"^RMAPI (\w+) (\w+)\(([^)]*)\)", math, re.M):
        params = [{"type": p.rsplit(" ", 1)[0].replace("*", " *").strip() + (" *" if "*" in p.rsplit(" ", 1)[1] else ""), "name": p.rsplit(" ", 1)[1].strip("*")}
                  for p in ps.split(", ") if p != "void"]
        params = [{"type": re.sub(r"^const (Vector\d)$", r"\1", re.sub(r"\s+", " ", p["type"])), "name": p["name"]} for p in params]
        all_.append({"name": name, "returnType": ret, "params": params, "description": "", "math": True})
    for f in all_:
        r = f["returnType"]
        if f["name"] in SKIP or f["name"] in seen or "Vr" in f["name"] or "Automation" in f["name"]:
            continue
        if not (r == "void" or r in SMALL or r == "const char *" or real(r) in STRUCTS and real(r) not in SKIP_STRUCTS):
            continue
        ks = [kind(p) for p in f.get("params", [])]
        if None in ks:
            continue
        seen.add(f["name"])
        yield f["name"], r, list(zip([p["name"] for p in f.get("params", [])], ks)), f.get("description", "")


FUNCS = list(functions())


def layout(name, pointer):
    """Where C puts the fields: ([(offset, type, name, count)], size, alignment)."""
    at, most, out = 0, 1, []
    for t, n in STRUCTS[name]:
        m = re.match(r"(.*)\[(\d+)\]$", t)
        t, many = (m[1], int(m[2])) if m else (t, 1)
        if "*" in t:
            size = align = pointer
            t = "pointer"
        elif real(t) in STRUCTS:
            _, size, align = layout(real(t), pointer)
            t = real(t)
        else:
            size = align = SMALL[t]
        at = -(-at // align) * align
        out.append((at, t, n, many))
        at += size * many
        most = max(most, align)
    return out, -(-at // most) * most, most


USED = [s for s in STRUCTS if s not in SKIP_STRUCTS]
def snake(s):
    """The names that the raylib package has on a computer (pyray)."""
    for a, b in ((r"([23])D$", r"_\1d"), (r"([A-Z]+)([A-Z][a-z])", r"\1_\2"), (r"([a-z\d])([A-Z])", r"\1_\2")):
        s = re.sub(a, b, s)
    return s.lower()


# ------------------------------------------------------------------------------------------------ Python
CT = {"int": "c_int", "unsigned int": "c_uint", "float": "c_float", "bool": "c_bool", "unsigned char": "c_ubyte", "char": "c_char", "double": "c_double", "long": "c_long", "pointer": "c_void_p"}


def python():
    o = ['"""raylib for Python: draw, play sounds and make games. Written by tools/raylib/bind.py; works like the raylib package on a computer."""',
         "from pyray_core import *", "from pyray_core import _struct, _function", ""]
    for s in USED:
        fields = []
        for _, t, n, many in layout(s, 8)[0]:
            c = CT.get(t, t)
            fields.append(f'("{snake(n) if s not in ("Matrix",) else n}", {c}{f" * {many}" if many > 1 else ""})')
        o.append(f'{s} = _struct("{s}", [{", ".join(fields)}])')
    for a, t in ALIAS.items():
        o.append(f"{a} = {t}")
    o.append("")
    for n, c in COLORS:
        o.append(f"{n} = Color({', '.join(map(str, c))})")
    o.append("")
    for n, vs in ENUMS:
        o.append(f'{n} = IntEnum("{n}", {dict(vs)!r})')
    o.append("for _e in (" + ", ".join(n for n, _ in ENUMS) + "):\n    globals().update(_e.__members__)")
    for n, v in MORE:
        o.append(f"{n} = {v}")
    o.append("")
    for n, r, ps, about in FUNCS:
        back = "None" if r == "void" else "c_char_p" if r == "const char *" else CT.get(r) or real(r)
        args = ", ".join(f'("{snake(p)}", "{k}", {CT.get(e) or e})' for p, (k, e) in ps)
        o.append(f'{snake(n)} = _function("{n}", "{snake(n)}", {back}, [{args}], {about!r})')
    o.append('\n__all__ = [n for n in globals() if not n.startswith("_")]')
    open(os.path.join(MAIN, "python/pyray.py"), "w").write("\n".join(o) + "\n")


# ------------------------------------------------------------------------------------------------ Java
JT = {"int": "int", "unsigned int": "int", "float": "float", "bool": "boolean", "unsigned char": "int", "char": "int", "double": "double", "long": "long", "pointer": "long"}
PUT = {"int": "putInt({at}, {v})", "unsigned int": "putInt({at}, {v})", "float": "putFloat({at}, {v})", "bool": "put({at}, (byte) ({v} ? 1 : 0))", "unsigned char": "put({at}, (byte) {v})",
       "char": "put({at}, (byte) {v})", "double": "putDouble({at}, {v})", "long": "putLong({at}, {v})", "pointer": "putLong({at}, {v})"}
GET = {"int": "getInt({at})", "unsigned int": "getInt({at})", "float": "getFloat({at})", "bool": "get({at}) != 0", "unsigned char": "get({at}) & 255",
       "char": "get({at})", "double": "getDouble({at})", "long": "getLong({at})", "pointer": "getLong({at})"}


def java():
    o = ["package com.raylib;", "", "import java.nio.ByteBuffer;", "import java.nio.ByteOrder;", "import java.nio.charset.StandardCharsets;", "",
         "/** raylib for Java: draw, play sounds and make games. Written by tools/raylib/bind.py; names are those of Jaylib. */", "public class Raylib {",
         "    // everything goes through one piece of memory: arguments in, result out. raylib works on one thread only anyway.",
         "    private static final ByteBuffer mem = ByteBuffer.allocateDirect(1 << 20).order(ByteOrder.nativeOrder());",
         "    static { Native.load(mem); }",
         "    private static int text(int at, String s) { byte[] t = (s == null ? \"\" : s).getBytes(StandardCharsets.UTF_8); mem.position(at); mem.put(t, 0, Math.min(t.length, 60000)); mem.put((byte) 0); return (mem.position() + 15) & ~15; }",
         "    private static String text() { int n = 0; while (mem.get(n) != 0) n++; byte[] t = new byte[n]; mem.position(0); mem.get(t); return new String(t, StandardCharsets.UTF_8); }", ""]
    for s in USED:
        f, size, _ = layout(s, 8)
        flat = [(at, t, n, many) for at, t, n, many in f]
        jt = lambda t, many: (JT.get(t) or t) + ("[]" if many > 1 else "")
        o.append(f"    public static class {s} {{")
        for at, t, n, many in flat:
            start = f" = new {JT.get(t) or t}[{many}]" if many > 1 else f" = new {t}()" if t in STRUCTS else ""
            o.append(f"        public {jt(t, many)} {n}{start};")
        o.append(f"        public {s}() {{}}")
        if len(flat) > 1:
            o.append(f"        public {s}({', '.join(jt(t, m) + ' ' + n for _, t, n, m in flat)}) {{ " + " ".join(f"this.{n} = {n};" for _, t, n, m in flat) + " }")
        if s == "Color":
            o.append("        public Color(int r, int g, int b) { this(r, g, b, 255); }")
        for at, t, n, many in flat:  # Jaylib's way of reading and setting them
            o.append(f"        public {jt(t, many)} {n}() {{ return {n}; }}")
            o.append(f"        public {s} {n}({jt(t, many)} {n}) {{ this.{n} = {n}; return this; }}")
        put, get = [], []
        for at, t, n, many in flat:
            for i in range(many):
                x = n + (f"[{i}]" if many > 1 else "")
                where = f"at + {at + i * SMALL.get(t, 0)}"
                put.append(f"{x}.put(at + {at});" if t in STRUCTS else "mem." + PUT[t].format(at=where, v=x) + ";")
                get.append(f"{x}.get(at + {at});" if t in STRUCTS else f"{x} = mem." + GET[t].format(at=where) + ";")
        o.append("        void put(int at) { " + " ".join(put) + " }")
        o.append(f"        {s} get(int at) {{ " + " ".join(get) + " return this; }")
        show = ' + ", " + '.join(f'"{n}=" + {n}' if m == 1 else f'"{n}=" + java.util.Arrays.toString({n})' for _, t, n, m in flat)
        o.append(f'        @Override public String toString() {{ return "{s}(" + {show} + ")"; }}')
        o.append("    }")
    for a, t in ALIAS.items():
        o.append(f"    public static class {a} extends {t} {{")
        o.append(f"        public {a}() {{}}")
        f = layout(t, 8)[0]
        args = ", ".join((JT.get(t2) or t2) + " " + n for _, t2, n, _ in f)
        o.append(f"        public {a}({args}) {{ super({', '.join(n for _, _, n, _ in f)}); }}")
        o.append("    }")
    o.append("")
    for n, vs in ENUMS:
        for k, v in vs:
            o.append(f"    public static final int {k} = {v};")
    for k, v in MORE:
        o.append(f"    public static final int {k} = {v};")
    o.append("    public static final float PI = 3.14159265f, DEG2RAD = PI / 180, RAD2DEG = 180 / PI;\n")
    c = ["// Written by tools/raylib/bind.py: what com.raylib.Raylib calls. Arguments come in through one piece of memory, results go back the same way.",
         '#include "raylib.h"', '#include "raymath.h"', "#include <jni.h>", "#include <string.h>", "", "static char *b;",
         "JNIEXPORT void JNICALL Java_com_raylib_Native_memory(JNIEnv *env, jclass c, jobject buffer) { b = (*env)->GetDirectBufferAddress(env, buffer); }",
         "static void back(const char *t) { size_t n = t? strlen(t) : 0; if (n > 100000) n = 100000; memmove(b, t, n); b[n] = 0; }",
         "#define AT(type, at) (*(type *)(b + (at)))", "#define OR_NULL(at) (AT(int, at)? (const char *)(b + AT(int, at)) : NULL)", "",
         "JNIEXPORT void JNICALL Java_com_raylib_Native_call(JNIEnv *env, jclass c, jint what, jint more)", "{", "    switch (what)", "    {"]
    words = {"object", "end", "final", "default", "new", "class"}
    for i, (n, r, ps, about) in enumerate(FUNCS):
        args, put, after, call, at, tail = [], [], [], [], 0, None
        for p, (k, e) in ps:
            v = p + "_" if p in words or p == "b" else p
            if k == "prim":
                args.append(f"{JT[e]} {v}")
                put.append("mem." + PUT[e].format(at=at, v=v) + ";")
                call.append(f"AT({e}, {at})")
                at += 8
            elif k in ("struct", "inout") and e in STRUCTS:
                size = -(-layout(e, 8)[1] // 8) * 8
                args.append(f"{e} {v}")
                put.append(f"{v}.put({at});")
                call.append(("&" if k == "inout" else "") + f"AT({e}, {at})")
                if k == "inout":
                    after.append(f"{v}.get({at});")
                at += size
            else:
                tail = tail or []
                tail.append((v, k, e))
                args.append({"text": "String", "raw": "float[]"}.get(k) or (JT.get(e) or e) + "[]")
                args[-1] += " " + v
                call.append(("T", k, e, len(tail) - 1))
        # things of any length go behind the others; their places are passed as numbers before them
        if tail:
            base = at
            first = -(-(base + 8 * len(tail)) // 16) * 16
            put.append(f"int at = {first};")
            for j, (v, k, e) in enumerate(tail):
                # null stands for "raylib's own" where a shader is loaded, and for "" everywhere else
                put.append(f"mem.putInt({base + 8 * j}, {v} == null ? 0 : at);" if k == "text" and n.startswith("LoadShader") else f"mem.putInt({base + 8 * j}, at);")
                if k == "text":
                    put.append(f"at = text(at, {v});")
                elif k == "raw":
                    put.append(f"for (int i = 0; i < {v}.length; i++) mem.putFloat(at + i * 4, {v}[i]); at = (at + {v}.length * 4 + 15) & ~15;")
                else:
                    size = SMALL.get(e) or layout(e, 8)[1]
                    one = f"mem." + PUT[e].format(at=f"at + i * {size}", v=f"{v}[i]") if e in SMALL else f"{v}[i].put(at + i * {size})"
                    if k == "inout":
                        put.append(f"int {v}At = at;")
                        after.append(f"for (int i = 0; i < {v}.length; i++) {v}[i] = mem." + GET[e].format(at=f"{v}At + i * {size}") + ";")
                    put.append(f"for (int i = 0; i < {v}.length; i++) {one}; at = (at + {v}.length * {size} + 15) & ~15;")
            call = [x if isinstance(x, str) else f"OR_NULL({base + 8 * x[3]})" if n.startswith("LoadShader") else f"({ {'text': 'const char', 'raw': 'const void'}.get(x[1]) or x[2]} *)(b + AT(int, {base + 8 * x[3]}))" for x in call]
        R = "void" if r == "void" else "String" if r == "const char *" else JT.get(r) or real(r)
        inner = f"Native.call({i}, 0);"
        if r == "void":
            line = " ".join(put + [inner] + after)
            cc = f"{n}({', '.join(call)});"
        else:
            got = "text()" if r == "const char *" else "mem." + GET[r].format(at=0) if r in SMALL else f"new {real(r)}().get(0)"
            if after:
                # the result would land on top of what comes back
                line = " ".join(put + [inner] + [a for a in after]) + f" return more == 0;" if False else " ".join(put + [f"Native.call({i}, 0);"] + after + [f"return {got.replace('(0)', '(1048000)')};"])
                cc = f"{{ {r} r = {n}({', '.join(call)}); AT({r}, 1048000) = r; }}"
            else:
                line = " ".join(put + [inner, f"return {got};"])
                cc = f"back({n}({', '.join(call)}));" if r == "const char *" else f"{{ {r} r = {n}({', '.join(call)}); memcpy(b, &r, sizeof r); }}"
        o.append(f"    /** {about} */" if about else "")
        o.append(f"    public static {R} {n}({', '.join(args)}) {{ {line} }}")
        c.append(f"        case {i}: {cc} break;")
    # shorter forms that Java can offer because names may be used twice
    o.append('    public static String TextFormat(String text, Object... args) { return String.format(text, args); }')
    o.append("}")
    c += ["    }", "}"]
    d = os.path.join(MAIN, "java/com/raylib")
    os.makedirs(d, exist_ok=True)
    open(os.path.join(d, "Raylib.java"), "w").write("\n".join(x for x in o if x is not None) + "\n")
    open(os.path.join(MAIN, "cpp/raylib/codr_java.c"), "w").write("\n".join(c) + "\n")
    colors = "\n".join(f"    public static final Color {n} = new Color({', '.join(map(str, v))});" for n, v in COLORS)
    open(os.path.join(d, "Colors.java"), "w").write(f"package com.raylib;\n\nimport com.raylib.Raylib.Color;\n\n/** raylib's own colours. Written by tools/raylib/bind.py. */\npublic class Colors {{\n{colors}\n}}\n")


# ------------------------------------------------------------------------------------------------ JavaScript
JS = {"int": "i32", "unsigned int": "u32", "float": "f32", "bool": "u8", "unsigned char": "u8", "char": "u8", "double": "f64", "long": "i32", "pointer": "u32"}


def javascript():
    structs = {s: [[at, JS.get(t, t), n, many] for at, t, n, many in layout(s, 4)[0]] for s in USED}
    sizes = {s: layout(s, 4)[1] for s in USED}
    data = {"structs": structs, "sizes": sizes, "alias": ALIAS, "colors": dict(COLORS), "enums": [[n, dict(v)] for n, v in ENUMS], "more": dict(MORE),
            "functions": [[n, "text" if r == "const char *" else "" if r == "void" else r if r in SMALL else real(r), [[p, k, e] for p, (k, e) in ps]] for n, r, ps, _ in FUNCS]}
    open(os.path.join(HERE, "js_api.json"), "w").write(json.dumps(data, separators=(",", ":")))
    open(os.path.join(HERE, "exports.txt"), "w").write("\n".join(n for n, *_ in FUNCS) + "\n")


if __name__ == "__main__":
    python()
    java()
    javascript()
    print(len(FUNCS), "functions")
