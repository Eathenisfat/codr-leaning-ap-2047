"""The game lessons (content/raylib/*.txt) are the same in five languages. Their programs are written once, in a small
part of Python with types, and this turns them into C++, C#, Java, JavaScript and Python the way people write those.

In a lesson file:
  ```ray             a whole program       ```ray part        only some lines of one (no Try it button)
  #: x: float, n: int                      a first line like this gives types for a part; it isn't shown
  [python] text      a line of text only for these languages; [-python] for all but these
Names in `backticks` are changed to how the language has them: `DrawCircle` is `draw_circle` in Python, `RED` is
`Color.Red` in C#, and `ball_x` is `ballX` in all but Python.
"""
import ast, io, json, os, re, tokenize

HERE = os.path.dirname(os.path.abspath(__file__))
API = json.load(open(os.path.join(HERE, "js_api.json")))
LANGS = ("cpp", "csharp", "java", "javascript", "python")



def snake(s):
    """The names in Python, as tools/raylib/bind.py makes them."""
    for a, b in ((r"([23])D$", r"_\1d"), (r"([A-Z]+)([A-Z][a-z])", r"\1_\2"), (r"([a-z\d])([A-Z])", r"\1_\2")):
        s = re.sub(a, b, s)
    return s.lower()


FUNCS = {snake(n): (n, back, ps) for n, back, ps in API["functions"]}
RAYMATH = lambda n: re.match(r"(Lerp|Clamp|Normalize|Remap|Wrap|Vector\d|Matrix|Quaternion|FloatEquals)", n) is not None
CAMEL = {n: s for s, (n, _, _) in FUNCS.items()}
STRUCTS = {s: [(f, {"i32": "int", "u32": "int", "u8": "bool" if f == "hit" else "int", "f32": "float", "f64": "float"}.get(t, t)) for _, t, f, _ in fs] for s, fs in API["structs"].items()}
for a, t in API["alias"].items():
    if t in STRUCTS:
        STRUCTS[a] = STRUCTS[t]
COLORS = {n: n[0] + n[1:].lower() for n in API["colors"]} | {"RAYWHITE": "RayWhite", "LIGHTGRAY": "LightGray", "DARKGRAY": "DarkGray", "DARKGREEN": "DarkGreen", "SKYBLUE": "SkyBlue",
                                                             "DARKBLUE": "DarkBlue", "DARKPURPLE": "DarkPurple", "DARKBROWN": "DarkBrown"}
ENUM = {k: e for e, vs in API["enums"] for k in vs}
PREFIX = {"KeyboardKey": "KEY_", "MouseButton": "MOUSE_BUTTON_", "CameraProjection": "CAMERA_", "CameraMode": "CAMERA_", "TextureFilter": "TEXTURE_FILTER_", "ConfigFlags": "FLAG_",
          "Gesture": "GESTURE_", "BlendMode": "BLEND_", "ShaderUniformDataType": "SHADER_UNIFORM_", "ShaderLocationIndex": "SHADER_LOC_", "TextureWrap": "TEXTURE_WRAP_"}
CS_FIELD = {"fovy": "FovY"}
CS_NAMES = {"FLAG_MSAA_4X_HINT": "Msaa4xHint", "SHADER_UNIFORM_VEC2": "Vec2", "SHADER_UNIFORM_VEC3": "Vec3", "SHADER_UNIFORM_VEC4": "Vec4"}
NUMBERS = ["Zero", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine"]


def camel(s):
    if s.isupper() or "_" not in s.strip("_"):
        return s
    a, *b = s.split("_")
    return a + "".join(x.capitalize() for x in b)


pascal = lambda s: "".join(x[:1].upper() + x[1:].lower() if x.isupper() else x[:1].upper() + x[1:] for x in s.split("_"))


def constant(name, lang):
    """A colour, a key or another of raylib's constants."""
    if name in COLORS:
        return f"Color.{COLORS[name]}" if lang == "csharp" else name
    e = ENUM[name]
    if lang == "csharp":
        s = name.removeprefix(PREFIX.get(e, ""))
        return f"{e}.{CS_NAMES.get(name) or (NUMBERS[int(s)] if s.isdigit() else pascal(s))}"
    return f"{e}.{name}" if lang == "python" and e in ("KeyboardKey", "MouseButton") else name


def words(text, lang):
    """Changes the names inside `backticks` of a line of text."""
    def name(m):
        w = m[0]
        if w in CAMEL:
            return CAMEL[w] if lang == "python" else w
        if w in COLORS or w in ENUM:
            return constant(w, lang)
        if lang != "python":
            if w in ("True", "False"):
                return w.lower()
            if w == "None":
                return {"cpp": "nullptr"}.get(lang, "null")
            if re.fullmatch(r"[a-z]+(_[a-z0-9]+)+", w):
                return camel(w)
            if lang == "csharp" and w.isupper() and len(w) > 2:
                return pascal(w)
        return w
    return re.sub(r"`[^`]+`", lambda m: re.sub(r"[A-Za-z_]\w*", name, m[0]), text)


class Problem(Exception):
    pass


ORDER = {ast.Or: 1, ast.And: 2, ast.Not: 3, "cmp": 4, ast.Add: 6, ast.Sub: 6, ast.Mult: 7, ast.Div: 7, ast.FloorDiv: 7, ast.Mod: 7, ast.USub: 8, "call": 9}
SIGN = {ast.Add: "+", ast.Sub: "-", ast.Mult: "*", ast.Div: "/", ast.FloorDiv: "//", ast.Mod: "%", ast.Eq: "==", ast.NotEq: "!=", ast.Lt: "<", ast.LtE: "<=", ast.Gt: ">", ast.GtE: ">="}
MATH = {  # the few functions from outside raylib; what they give, and their names
    "abs": (None, {"cpp": "fabsf", "csharp": "Math.Abs", "java": "Math.abs", "javascript": "Math.abs"}),
    "min": (None, {"cpp": "std::min", "csharp": "Math.Min", "java": "Math.min", "javascript": "Math.min"}),
    "max": (None, {"cpp": "std::max", "csharp": "Math.Max", "java": "Math.max", "javascript": "Math.max"}),
    "sin": ("float", {"cpp": "sinf", "csharp": "MathF.Sin", "java": "(float) Math.sin", "javascript": "Math.sin"}),
    "cos": ("float", {"cpp": "cosf", "csharp": "MathF.Cos", "java": "(float) Math.cos", "javascript": "Math.cos"}),
    "sqrt": ("float", {"cpp": "sqrtf", "csharp": "MathF.Sqrt", "java": "(float) Math.sqrt", "javascript": "Math.sqrt"}),
}


def opposite(e):
    """True when e is false, written the way a person would."""
    if isinstance(e, ast.UnaryOp) and isinstance(e.op, ast.Not):
        return e.operand
    if isinstance(e, ast.BoolOp):
        return ast.BoolOp(ast.Or() if isinstance(e.op, ast.And) else ast.And(), [opposite(v) for v in e.values])
    if isinstance(e, ast.Compare) and len(e.ops) == 1:
        return ast.Compare(e.left, [{ast.Lt: ast.GtE, ast.LtE: ast.Gt, ast.Gt: ast.LtE, ast.GtE: ast.Lt, ast.Eq: ast.NotEq, ast.NotEq: ast.Eq}[type(e.ops[0])]()], e.comparators)
    return ast.UnaryOp(ast.Not(), e)


class Writer:
    def __init__(self, source, lang, part=False):
        self.lang, self.part, self.out, self.types, self.own, self.funcs = lang, part, [], {}, {}, {}
        first = re.match(r"#: (.*)\n", source)
        if first:
            source = source[first.end():]
            for name, t in re.findall(r"(\w+): ([\w\[\]]+)", first[1]):
                self.types[name] = t
        self.source, self.lines = source, source.split("\n")
        try:
            self.tree = ast.parse(source)
        except SyntaxError as e:
            raise Problem(f"{e}: {e.text}")
        self.comments = {t.start[0]: (t.start[1], t.string[1:].strip(" ") if not re.match(r"#[<>]", t.string) else t.string[1:])
                         for t in tokenize.generate_tokens(io.StringIO(source).readline) if t.type == tokenize.COMMENT}
        self.done = set()
        self.depth = 0
        self.uses = set()
        body = self.tree.body
        for n in body:
            if isinstance(n, ast.ClassDef):
                self.own[n.name] = [(f.target.id, self.type(f.annotation), f.value) for f in n.body if isinstance(f, ast.AnnAssign)]
            if isinstance(n, ast.FunctionDef):
                self.funcs[n.name] = self.type(n.returns) if n.returns and not (isinstance(n.returns, ast.Constant)) else "void"
        # which names are given a value more than once, and which ones functions use
        self.sets = {}
        for n in ast.walk(self.tree):
            targets = n.targets if isinstance(n, ast.Assign) else [n.target] if isinstance(n, (ast.AugAssign, ast.AnnAssign)) else []
            for t in targets:
                if isinstance(t, ast.Name):
                    self.sets[t.id] = self.sets.get(t.id, 0) + 1
        self.grows = {n.func.value.id for n in ast.walk(self.tree) if isinstance(n, ast.Call) and isinstance(n.func, ast.Attribute) and n.func.attr in ("append", "clear", "pop") and isinstance(n.func.value, ast.Name)}
        self.grows |= {n.targets[0].id for n in ast.walk(self.tree) if isinstance(n, ast.Assign) and isinstance(n.value, ast.ListComp) and isinstance(n.targets[0], ast.Name)}
        inside = {x.id for f in body if isinstance(f, ast.FunctionDef) for x in ast.walk(f) if isinstance(x, ast.Name)}
        top = {t.id for n in body for t in (n.targets if isinstance(n, ast.Assign) else [n.target] if isinstance(n, ast.AnnAssign) else []) if isinstance(t, ast.Name)}
        self.shared = inside & top if lang in ("cpp", "java") and not part else set()
        self.globals = set()

    # ---- types
    def type(self, a):
        return ast.unparse(a).replace("'", "").replace('"', "")

    def kind(self, e):
        """The type of an expression, as far as it matters."""
        if isinstance(e, ast.Constant):
            return {type(None): "null", bool: "bool", int: "int", float: "float", str: "str"}[type(e.value)]
        if isinstance(e, ast.JoinedStr):
            return "str"
        if isinstance(e, ast.Name):
            return "Color" if e.id in COLORS else "int" if e.id in ENUM else self.types.get(e.id, "?")
        if isinstance(e, ast.Attribute):
            t = self.kind(e.value)
            fields = dict([(n, t2) for n, t2, _ in self.own[t]] if t in self.own else [(snake(f), t2) for f, t2 in STRUCTS.get(t, [])])
            if e.attr not in fields:
                raise Problem(f"{ast.unparse(e)}: {t} has no {e.attr}")
            return fields[e.attr]
        if isinstance(e, ast.Subscript):
            t = self.kind(e.value)
            return "char" if t == "str" else t[5:-1] if t.startswith("list[") else "?"
        if isinstance(e, (ast.Compare, ast.BoolOp)) or isinstance(e, ast.UnaryOp) and isinstance(e.op, ast.Not):
            return "bool"
        if isinstance(e, ast.UnaryOp):
            return self.kind(e.operand)
        if isinstance(e, ast.BinOp):
            a, b = self.kind(e.left), self.kind(e.right)
            return "str" if "str" in (a, b) else "float" if "float" in (a, b) or isinstance(e.op, ast.Div) else a
        if isinstance(e, ast.IfExp):
            return "float" if "float" in (self.kind(e.body), self.kind(e.orelse)) else self.kind(e.body)
        if isinstance(e, ast.List):
            return f"list[{self.kind(e.elts[0])}]" if e.elts else "list[?]"
        if isinstance(e, ast.ListComp):
            return self.kind(e.generators[0].iter)
        if isinstance(e, ast.Call) and isinstance(e.func, ast.Name):
            n = e.func.id
            if n in ("int", "len"):
                return "int"
            if n in ("float", "str"):
                return n
            if n == "radians":
                return "float"
            if n in MATH:
                return MATH[n][0] or ("float" if any(self.kind(a) == "float" for a in e.args) else "int")
            if n in self.own or n in STRUCTS:
                return n
            if n in self.funcs:
                return self.funcs[n]
            if n in FUNCS:
                return {"text": "str", "unsigned int": "int", "double": "float", "": "void"}.get(FUNCS[n][1], FUNCS[n][1])
        raise Problem(f"what type is {ast.unparse(e)}?")

    def named(self, t, boxed=False):
        """A type's name in this language."""
        if self.lang in ("cpp", "csharp") and t in ("Texture", "RenderTexture"):
            t += "2D"
        if t == "str" and self.lang == "cpp":
            self.uses.add("string")
        if t.startswith("list["):
            inner = t[5:-1]
            return {"cpp": f"std::vector<{self.named(inner)}>", "java": f"List<{self.named(inner, True)}>", "csharp": f"List<{self.named(inner)}>"}[self.lang]
        if boxed and t in ("int", "float", "bool"):
            return {"int": "Integer", "float": "Float", "bool": "Boolean"}[t]
        return {"str": {"cpp": "std::string", "java": "String", "csharp": "string"}, "bool": {"cpp": "bool", "java": "boolean", "csharp": "bool"}}.get(t, {}).get(self.lang, t)

    # ---- expressions
    def expr(self, e, over=0):
        text, order = self.raw(e)
        return f"({text})" if order < over else text

    def name(self, n):
        if n in COLORS or n in ENUM:
            return constant(n, self.lang)
        if self.lang == "python":
            return n
        if self.lang == "csharp" and n.isupper() and len(n) > 1:
            return pascal(n)
        return camel(n)

    def to(self, want, e, over=0):
        """An expression where a value of type [want] goes."""
        L, have = self.lang, self.kind(e) if not (isinstance(e, ast.List) and not e.elts) else want
        if L == "python":
            return self.expr(e, over)
        if want == "int" and have == "float" and L != "javascript":
            return f"(int){' ' if L == 'java' else ''}{self.expr(e, 9)}"
        if want == "float" and have == "int" and L == "cpp" and not isinstance(e, ast.Constant) and not (isinstance(e, ast.UnaryOp) and isinstance(e.operand, ast.Constant)):
            return f"(float){self.expr(e, 9)}"
        if want == "char*" and have == "str" and L == "cpp":
            return self.expr(e) + (".c_str()" if isinstance(e, (ast.Name, ast.Attribute, ast.Subscript)) else "")
        return self.expr(e, over)

    def number(self, v):
        L = self.lang
        if isinstance(v, float) and L not in ("python", "javascript"):
            s = f"{v:g}"
            return (s if "." in s or L != "cpp" else s + ".0") + "f"
        if isinstance(v, float):
            return f"{v:g}" if L == "javascript" else repr(v)
        return str(v)

    def raw(self, e):
        L = self.lang
        if isinstance(e, ast.Constant):
            v = e.value
            if v is None:
                return {"python": "None", "cpp": "nullptr"}.get(L, "null"), 10
            if isinstance(v, str) and "\n" in v:
                pad = "    " * self.depth if L in ("java", "csharp") else ""
                inner = "\n".join(pad + x if x else x for x in v.strip("\n").split("\n"))
                return {"python": f'"""\n{inner}\n"""', "javascript": f"`\n{inner}\n`", "cpp": f'R"(\n{inner}\n)"'}.get(L, f'"""\n{inner}\n{pad}"""'), 10
            if isinstance(v, bool):
                return (str(v) if L == "python" else str(v).lower()), 10
            if isinstance(v, str):
                return json.dumps(v, ensure_ascii=False), 10
            return self.number(v), 10
        if isinstance(e, ast.Name):
            return self.name(e.id), 10
        if isinstance(e, ast.Attribute):
            t = self.kind(e.value)
            self.kind(e)
            base, field = self.expr(e.value, 9), e.attr
            if L == "csharp":
                field = CS_FIELD.get(field) or pascal(field)
            elif L != "python":
                field = camel(field) if t in self.own else next(f for f, _ in STRUCTS[t] if snake(f) == e.attr)
            return f"{base}.{field}", 9
        if isinstance(e, ast.Subscript):
            t, at = self.kind(e.value), self.expr(e.slice)
            base = self.expr(e.value, 9)
            if L == "java" and t == "str":
                return f"{base}.charAt({at})", 9
            if L == "java" and t.startswith("list[") and self.many(e.value):
                return f"{base}.get({at})", 9
            return f"{base}[{at}]", 9
        if isinstance(e, ast.UnaryOp):
            if isinstance(e.op, ast.Not):
                return ("not " + self.expr(e.operand, 4), 3) if L == "python" else ("!" + self.expr(e.operand, 8), 8)
            return "-" + self.expr(e.operand, 8), 8
        if isinstance(e, ast.BoolOp):
            o = ORDER[type(e.op)]
            sign = {ast.And: ("and", "&&"), ast.Or: ("or", "||")}[type(e.op)][L != "python"]
            # compilers warn about && inside || without brackets
            return f" {sign} ".join(self.expr(v, 3 if isinstance(e.op, ast.Or) and isinstance(v, ast.BoolOp) and L != "python" else o) for v in e.values), o
        if isinstance(e, ast.Compare):
            all_, a = [], e.left
            for op, b in zip(e.ops, e.comparators):
                all_.append(self.compare(a, op, b))
                a = b
            if L == "python" and len(all_) > 1:
                return self.expr(e.left, 5) + "".join(f" {SIGN[type(o)]} {self.expr(b, 5)}" for o, b in zip(e.ops, e.comparators)), 4
            return (all_[0], 4) if len(all_) == 1 else (" && ".join(all_), 2)
        if isinstance(e, ast.BinOp):
            o, sign = ORDER[type(e.op)], SIGN[type(e.op)]
            a, b = self.kind(e.left), self.kind(e.right)
            if isinstance(e.op, ast.Div) and a == b == "int" and L != "python":
                raise Problem(f"{ast.unparse(e)}: two whole numbers; use // or a float")
            if sign == "//" and L != "python":
                if L == "javascript":
                    return f"Math.floor({self.expr(e.left, 7)} / {self.expr(e.right, 8)})", 9
                sign = "/"
            if sign == "%" and "float" in (a, b) and L == "cpp":
                return f"fmodf({self.expr(e.left)}, {self.expr(e.right)})", 9
            return f"{self.expr(e.left, o)} {sign} {self.expr(e.right, o + 1)}", o
        if isinstance(e, ast.IfExp):
            if L == "python":
                return f"{self.expr(e.body, 1)} if {self.expr(e.test, 1)} else {self.expr(e.orelse)}", 0
            return f"{self.expr(e.test, 1)} ? {self.expr(e.body, 1)} : {self.expr(e.orelse, 0)}", 0
        if isinstance(e, ast.JoinedStr):
            return self.text(e), 10
        if isinstance(e, ast.List):
            inner = ", ".join(self.expr(v) for v in e.elts)
            return (f"[{inner}]", 10) if L in ("python", "javascript", "csharp") else (f"{{{inner}}}", 10)
        if isinstance(e, ast.Call) and getattr(e.func, "id", "") == "radians" and L != "python":
            return f"{self.expr(e.args[0], 7)} * DEG2RAD", 7
        if isinstance(e, ast.Call):
            return self.call(e), 9
        raise Problem(f"can't translate {ast.unparse(e)}")

    def compare(self, a, op, b):
        L, sign = self.lang, SIGN[type(op)]
        ka, kb = self.kind(a), self.kind(b)
        if "char" in (ka, kb) and L in ("cpp", "java", "csharp"):
            quote = lambda x: f"'{x.value}'" if isinstance(x, ast.Constant) else self.expr(x, 5)
            return f"{quote(a)} {sign} {quote(b)}"
        if L == "java" and "str" in (ka, kb):
            return ("!" if sign == "!=" else "") + f"{self.expr(a, 9)}.equals({self.expr(b)})"
        if L == "javascript" and sign in ("==", "!="):
            sign += "="
        return f"{self.expr(a, 5)} {sign} {self.expr(b, 5)}"

    def text(self, e):
        """An f-string."""
        L = self.lang
        bits = [(v.value, None, None) if isinstance(v, ast.Constant) else (None, v.value, v.format_spec.values[0].value if v.format_spec else "") for v in e.values]
        esc = lambda s: json.dumps(s, ensure_ascii=False)[1:-1]
        if L == "python":
            return 'f"' + "".join(esc(s) if s is not None else "{" + self.expr(x) + (":" + f if f else "") + "}" for s, x, f in bits) + '"'
        if L == "csharp":
            form = lambda f: "" if not f else ":F" + f[1:-1] if f.endswith("f") else ":D" + f.lstrip("0d").rstrip("d")
            return '$"' + "".join(esc(s) if s is not None else "{" + self.expr(x, 1) + form(f) + "}" for s, x, f in bits) + '"'
        if L == "javascript":
            def one(x, f):
                if f.endswith("f"):
                    return f"${{{self.expr(x, 9)}.toFixed({f[1:-1]})}}"
                return f'${{String({self.expr(x)}).padStart({f.lstrip("0")}, "0")}}' if f else f"${{{self.expr(x)}}}"
            return "`" + "".join(esc(s) if s is not None else one(x, f) for s, x, f in bits) + "`"
        def sign(x, f):
            return "%" + (f if f else {"int": "d" if L == "java" else "i", "float": ".0f", "str": "s"}[self.kind(x)]) + ("d" if f and f.isdigit() else "")
        if L == "java" and not any(f for _, _, f in bits):
            all_ = [f'"{esc(s)}"' if s is not None else self.expr(x, 7) for s, x, _ in bits]
            return " + ".join(all_ if bits[0][0] is not None else ['""'] + all_)
        args = "".join(", " + self.expr(x) + (".c_str()" if L == "cpp" and self.kind(x) == "str" else "") for s, x, _ in bits if s is None)
        body = "".join(esc(s).replace("%", "%%") if s is not None else sign(x, f) for s, x, f in bits)
        return f'{"String.format" if L == "java" else "TextFormat"}("{body}"{args})'

    def many(self, e):
        """Whether this list can change its length (then Java and C# have a List of it)."""
        return not isinstance(e, ast.Name) or e.id in self.grows or not self.known_list(e.id)

    def known_list(self, name):
        return name in getattr(self, "fixed", set())

    def make(self, struct, args):
        L = self.lang
        if struct in self.own:
            fields = [f for f in self.own[struct] if f[2] is None or len(args) > sum(g[2] is None for g in self.own[struct])]
            vals = [self.to(t, a) for (_, t, _), a in zip(fields, args)]
            if len(args) != len(fields):
                raise Problem(f"{struct} takes {len(fields)} values")
            if L == "javascript":
                rest = [f"{camel(n)}: {self.to(t, v)}" for n, t, v in self.own[struct] if v is not None and len(args) < len(self.own[struct])]
                pairs = [camel(n) if camel(n) == v else f"{camel(n)}: {v}" for (n, _, _), v in zip(fields, vals)]
                return "{ " + ", ".join(pairs + rest) + " }"
        else:
            vals = [self.to(t, a) for (_, t), a in zip(STRUCTS[struct], args)]
            if L == "csharp" and struct == "Camera3D" and len(vals) == 5:
                vals[4] = "CameraProjection.Perspective"
        inner = ", ".join(vals)
        return {"cpp": f"{struct}{{{inner}}}", "python": f"{struct}({inner})"}.get(L, f"new {struct}({inner})")

    def call(self, e):
        L = self.lang
        if isinstance(e.func, ast.Attribute):
            base, what, args = self.expr(e.func.value, 9), e.func.attr, e.args
            inner = self.kind(e.func.value)[5:-1]
            a = ", ".join(self.to(inner, x) for x in args)
            names = {"append": {"cpp": "push_back", "csharp": "Add", "java": "add", "javascript": "push"}, "clear": {"csharp": "Clear"}}
            if what == "clear" and L == "javascript":
                return f"{base}.length = 0"
            if what not in names:
                raise Problem(f"can't translate {ast.unparse(e)}")
            return f"{base}.{names[what].get(L, what)}({a})"
        n, args = e.func.id, e.args
        if n in STRUCTS or n in self.own:
            return self.make(n, args)
        if n == "int":
            return self.expr(args[0]) if L != "python" and self.kind(args[0]) == "int" else {"python": f"int({self.expr(args[0])})", "javascript": f"Math.trunc({self.expr(args[0])})"}.get(L) or self.to("int", args[0])
        if n == "float":
            return f"float({self.expr(args[0])})" if L == "python" else self.expr(args[0], 9) if L == "javascript" else f"(float){' ' if L == 'java' else ''}{self.expr(args[0], 9)}"
        if n == "str":
            return {"python": f"str({self.expr(args[0])})", "cpp": f'TextFormat("%i", {self.expr(args[0])})', "java": f"String.valueOf({self.expr(args[0])})", "csharp": f"{self.expr(args[0], 9)}.ToString()", "javascript": f"String({self.expr(args[0])})"}[L]
        if n == "len":
            x, t = self.expr(args[0], 9), self.kind(args[0])
            if L == "python":
                return f"len({x})"
            if t == "str":
                return x + {"cpp": ".size()", "java": ".length()", "csharp": ".Length", "javascript": ".length"}[L]
            return x + {"cpp": ".size()", "java": ".size()" if self.many(args[0]) else ".length", "csharp": ".Count" if self.many(args[0]) else ".Length", "javascript": ".length"}[L]
        if n in MATH or n == "radians":
            if L == "python":
                self.uses.add(n)
                return f"{n}({', '.join(self.expr(a) for a in args)})"
            want = self.kind(e)
            if L == "cpp":
                self.uses.add("algorithm" if n in ("min", "max") else "cmath")
                as_float = lambda a: self.number(float(a.value)) if isinstance(a, ast.Constant) and want == "float" else self.to(want, a)
                fn = "std::abs" if n == "abs" and want == "int" else MATH[n][1][L]
                return f"{fn}({', '.join(as_float(a) for a in args)})"
            return f"{MATH[n][1][L]}({', '.join(self.expr(a) for a in args)})"
        if n in self.funcs:
            f = next(x for x in self.tree.body if isinstance(x, ast.FunctionDef) and x.name == n)
            a = ", ".join(self.to(self.type(p.annotation), x) for p, x in zip(f.args.args, args))
            return f"{pascal(n) if L == 'csharp' else self.name(n)}({a})"
        if n not in FUNCS:
            raise Problem(f"unknown function {n}")
        real, _, params = FUNCS[n]
        if len(params) != len(args):
            raise Problem(f"{n} takes {len(params)}: {[p[0] for p in params]}")
        given = []
        for (p, how, t), a in zip(params, args):
            want = {"text": "char*", "unsigned int": "int"}.get("text" if how == "text" else t, t)
            if how == "text":
                want = "char*"
            if how == "prim" and want == "int" and self.kind(a) == "float" and L in ("python",):
                raise Problem(f"{n}: {p} has to be an int")
            s = self.to(want if how in ("prim", "text") else "", a)
            if how == "raw":
                s = {"cpp": "&" + s, "java": f"new float[] {{{s}}}"}.get(L, s)
            if how == "prim" and want == "int" and L == "javascript" and s.startswith("Math.trunc(") and s.endswith(")") and s.count("(") == 1:
                s = s[11:-1]
            if how == "inout":
                s = {"cpp": "&" + s, "csharp": "ref " + s}.get(L, s)
            given.append(s)
        if RAYMATH(real):
            self.uses.add("raymath")
            real = "Raymath." + real if L == "csharp" else real
        s = f"{n if L == 'python' else real}({', '.join(given)})"
        return "await " + s if L == "javascript" and n in ("end_drawing", "wait_time") else s

    # ---- statements
    def put(self, s, at=None):
        self.out.append(("    " * self.depth + s) if s else "")

    def before(self, line):
        """The comments and empty lines between the last statement and this line."""
        start = max(self.done, default=0) + 1
        for k in range(start, line):
            if k in self.done:
                continue
            self.done.add(k)
            if k in self.comments:
                self.comment(self.comments[k][1])
            elif not self.lines[k - 1].strip() and self.out and self.out[-1] != "" and not self.out[-1].endswith("{") and not self.out[-1].endswith(":"):
                self.put("")

    def comment(self, s):
        mark = "#" if self.lang == "python" else "//"
        s = words(s, self.lang)
        self.put(mark + ("" if s[:1] in "<>" and s[:1] else " ") + s)

    def tail(self, line):
        c = self.comments.get(line)
        return "" if c is None or c[1][:1] in "<>" and c[1][:1] else f"  {'#' if self.lang == 'python' else '//'} {words(c[1], self.lang)}"

    def block(self, body, first_line=None):
        self.depth += 1
        kept = dict(self.types)
        for s in body:
            self.stmt(s)
        self.depth -= 1
        for k in list(self.types):
            if k not in kept:
                del self.types[k]

    def close(self, node):
        """Comments that belong to the end of a block, by how far they're indented."""
        line = node.end_lineno + 1
        while line <= len(self.lines) and line in self.comments and self.comments[line][0] > node.col_offset:
            self.depth += 1
            self.before(line + 1)
            self.depth -= 1
            line += 1

    def open(self, head, line, body, node=None):
        t = self.tail(line)
        self.put(f"{head}{':' if self.lang == 'python' else ' {'}{t}")
        self.done |= set(range(min(self.done, default=1), line + 1)) | {line}
        self.block(body)

    def end(self, node, more=""):
        self.close(node)
        if self.lang != "python":
            self.put("}" + more)

    def stmt(self, s):
        L, py = self.lang, self.lang == "python"
        self.before(s.lineno)
        semi = "" if py else ";"
        if isinstance(s, ast.ImportFrom) or isinstance(s, ast.Global) and not py:
            self.done.add(s.lineno)
            return
        if isinstance(s, ast.Global):
            self.put("global " + ", ".join(s.names))
        elif isinstance(s, ast.Pass):
            if py:
                self.put("pass")
        elif isinstance(s, ast.Break):
            self.put("break" + semi)
        elif isinstance(s, ast.Continue):
            self.put("continue" + semi)
        elif isinstance(s, ast.Return):
            self.put("return" + (" " + self.to(self.now, s.value) if s.value else "") + semi)
        elif isinstance(s, ast.Expr):
            self.put(self.expr(s.value) + semi + self.tail(s.end_lineno))
        elif isinstance(s, ast.AugAssign):
            t = self.kind(s.target)
            v = self.to(t, s.value) if not (L == "csharp" or L == "java" or L == "cpp") or t != "float" else self.expr(s.value)
            if isinstance(s.value, ast.Constant) and s.value.value == 1 and not py and isinstance(s.op, (ast.Add, ast.Sub)):
                self.put(self.expr(s.target) + SIGN[type(s.op)] * 2 + semi + self.tail(s.end_lineno))
            else:
                self.put(f"{self.expr(s.target)} {SIGN[type(s.op)] if SIGN[type(s.op)] != '//' or py else '/'}= {v}{semi}{self.tail(s.end_lineno)}")
        elif isinstance(s, (ast.Assign, ast.AnnAssign)):
            self.assign(s)
        elif isinstance(s, ast.If):
            head = "if"
            while True:
                test = self.expr(s.test)
                self.open(f"{head} {test}" if py else f"{head} ({test})", s.lineno, s.body)
                self.close_to(s.body[-1], s)
                other = s.orelse
                if not other:
                    if not py:
                        self.put("}")
                    break
                line = other[0].lineno if isinstance(other[0], ast.If) and self.lines[other[0].lineno - 1].strip().startswith("elif") else None
                if line:
                    s, head = other[0], "elif" if py else "} else if"
                    self.done.add(line)
                    continue
                at = next(k for k in range(s.body[-1].end_lineno + 1, other[0].lineno + 1) if self.lines[k - 1].strip().startswith("else"))
                self.done |= set(range(1, at + 1))
                self.put(("else:" if py else "} else {") + self.tail(at))
                self.block(other)
                self.close_to(other[-1], s)
                if not py:
                    self.put("}")
                break
        elif isinstance(s, ast.While):
            t = self.expr(s.test)
            self.open(f"while {t}" if py else f"while ({t})", s.lineno, s.body)
            self.end(s)
        elif isinstance(s, ast.For):
            self.loop(s)
        elif isinstance(s, ast.FunctionDef):
            self.function(s)
        elif isinstance(s, ast.ClassDef):
            self.struct(s)
        else:
            raise Problem(f"can't translate {ast.unparse(s)}")
        self.done |= set(range(1, s.end_lineno + 1))

    def close_to(self, last, s):
        line = last.end_lineno + 1
        while line <= len(self.lines) and line in self.comments and self.comments[line][0] > s.col_offset:
            self.depth += 1
            self.before(line + 1)
            self.depth -= 1
            line += 1

    def loop(self, s):
        L, v = self.lang, s.target.id
        if isinstance(s.iter, ast.Call) and getattr(s.iter.func, "id", "") == "range":
            a = s.iter.args
            start, stop, step = (ast.Constant(0), a[0], None) if len(a) == 1 else (a[0], a[1], a[2] if len(a) > 2 else None)
            self.types[v] = "int"
            n = self.name(v)
            down = isinstance(step, ast.UnaryOp)
            by = f"{n}++" if step is None else f"{n}--" if down and step.operand.value == 1 else f"{n} -= {self.expr(step.operand)}" if down else f"{n} += {self.expr(step)}"
            head = f"for {v} in {self.expr(s.iter) if False else 'range(' + ', '.join(self.expr(x) for x in a) + ')'}" if L == "python" else f"for ({'let' if L == 'javascript' else 'int'} {n} = {self.expr(start)}; {n} {'>' if down else '<'} {self.expr(stop, 5)}; {by})"
        else:
            inner = self.kind(s.iter)[5:-1]
            if inner in ("?", ""):
                raise Problem(f"what's in {ast.unparse(s.iter)}?")
            self.types[v] = inner
            n, many = self.name(v), self.expr(s.iter)
            ref = "&" if inner in self.own or inner in STRUCTS else ""
            head = {"python": f"for {v} in {many}", "cpp": f"for ({self.named(inner)}{ref} {n} : {many})", "java": f"for ({self.named(inner)} {n} : {many})", "csharp": f"foreach ({self.named(inner)} {n} in {many})", "javascript": f"for (const {n} of {many})"}[L]
        self.open(head, s.lineno, s.body)
        self.end(s)

    def assign(self, s):
        L, py = self.lang, self.lang == "python"
        target, value = (s.targets[0], s.value) if isinstance(s, ast.Assign) else (s.target, s.value)
        semi, tail = "" if py else ";", self.tail(s.end_lineno)
        if isinstance(value, ast.ListComp):  # keeps some of a list
            g = value.generators[0]
            v, t = g.target.id, self.kind(target)
            self.types[v] = t[5:-1]
            keep, base, n = g.ifs[0], self.expr(target), self.name(v)
            gone = opposite(keep)
            self.uses.add("vector")
            self.put({"python": f"{base} = [{n} for {n} in {base} if {self.expr(keep)}]", "javascript": f"{base} = {base}.filter(({n}) => {self.expr(keep)});",
                      "cpp": f"std::erase_if({base}, [&]({self.named(self.types[v])}& {n}) {{ return {self.expr(gone)}; }});", "java": f"{base}.removeIf({n} -> {self.expr(gone)});",
                      "csharp": f"{base}.RemoveAll({n} => {self.expr(gone)});"}[L] + tail)
            del self.types[v]
            return
        if not isinstance(target, ast.Name) or target.id in self.types:
            self.put(f"{self.expr(target)} = {self.to(self.kind(target), value)}{semi}{tail}" if not isinstance(value, ast.List) or value.elts else self.expr(ast.Call(ast.Attribute(target, "clear"), [], [])) + semi if not py else f"{self.expr(target)} = []")
            return
        name = target.id
        t = self.type(s.annotation) if isinstance(s, ast.AnnAssign) else self.kind(value)
        self.types[name] = t
        if t.startswith("list[") and name not in self.grows:
            self.__dict__.setdefault("fixed", set()).add(name)
        self.put(self.declare(name, t, value) + tail)

    def declare(self, name, t, value, prefix=""):
        """The first time a name gets a value."""
        L, n, fixed = self.lang, self.name(name), self.sets.get(name, 0) == 1
        if L == "python":
            return f"{name}{': ' + t if t.startswith('list[') and not value.elts else ''} = {self.expr(value)}"
        big = name.isupper()
        v = self.to(t, value)
        if L == "javascript":
            return f"{'const' if fixed else 'let'} {n} = {v};"
        const = big and fixed
        if t.startswith("list["):
            inner = t[5:-1]
            many = name in self.grows
            if L == "cpp":
                self.uses.add("vector")
                elts = ", ".join(self.to(inner, x) for x in value.elts)
                return f"std::vector<{self.named(inner)}> {n}{' = {' + elts + '}' if value.elts else ''};"
            if L == "java":
                elts = ", ".join(self.to(inner, x) for x in value.elts)
                if many:
                    self.uses.add("java.util.*")
                    return f"{prefix}List<{self.named(inner, True)}> {n} = new ArrayList<>({'List.of(' + elts + ')' if value.elts else ''});"
                return f"{prefix}{self.named(inner)}[] {n} = {{{elts}}};"
            return f"{'List<' + self.named(inner) + '>' if many else self.named(inner) + '[]'} {n} = {v};"
        if L == "cpp":
            if t == "str":
                self.uses.add("string")
            if t in STRUCTS or t in self.own:
                if v.startswith(t + "{"):
                    v = v[len(t):]
            return f"{'const ' if const else ''}{self.named(t)} {n} = {v};"
        if L == "java":
            return f"{prefix}{'final ' if const else ''}{self.named(t)} {n} = {v};"
        plain = const and t in ("int", "float", "str", "bool")
        return f"{'const ' if plain else ''}{self.named(t)} {n} = {v};"

    def function(self, s):
        L, ps = self.lang, [(a.arg, self.type(a.annotation)) for a in s.args.args]
        back, outer = self.funcs[s.name], dict(self.types)
        self.types.update(ps)
        self.now = back
        n = pascal(s.name) if L == "csharp" else self.name(s.name)
        if L == "python":
            head = f"def {n}({', '.join(p for p, _ in ps)})"
        elif L == "javascript":
            head = f"function {n}({', '.join(self.name(p) for p, _ in ps)})"
        else:
            amp = lambda t: "&" if L == "cpp" and (t in self.own or t.startswith("list[")) else ""
            head = f"{'static ' if L == 'java' else ''}{self.named(back)} {n}({', '.join(f'{self.named(t)}{amp(t)} {self.name(p)}' for p, t in ps)})"
        self.open(head, s.lineno, s.body)
        self.end(s)
        self.types = outer

    def struct(self, s):
        L, fields = self.lang, self.own[s.name]
        self.done |= set(range(1, s.lineno + 1))
        if L == "javascript":  # plain objects do it there
            self.done |= set(range(1, s.end_lineno + 1))
            if self.out and self.out[-1].startswith("//"):
                self.out.pop()
            return
        if L == "python":
            self.uses.add("dataclass")
            self.put("@dataclass")
            self.put(f"class {s.name}:")
            for n, t, v in fields:
                self.put(f"    {n}: {t}" + (f" = {self.expr(v)}" if v is not None else ""))
            return
        if L == "cpp":
            self.put(f"struct {s.name} {{")
            for n, t, v in fields:
                self.put(f"    {self.named(t)} {self.name(n)}{' = ' + self.to(t, v) if v is not None else ''};")
            self.put("};")
        elif L == "java":
            need = [(n, t) for n, t, v in fields if v is None]
            self.put(f"static class {s.name} {{")
            for n, t, v in fields:
                self.put(f"    {self.named(t)} {self.name(n)}{' = ' + self.to(t, v) if v is not None else ''};")
            self.put("")
            self.put(f"    {s.name}({', '.join(self.named(t) + ' ' + self.name(n) for n, t in need)}) {{")
            for n, _ in need:
                self.put(f"        this.{self.name(n)} = {self.name(n)};")
            self.put("    }")
            self.put("}")
        else:
            need = [(n, t) for n, t, v in fields if v is None]
            self.put(f"class {s.name}({', '.join(self.named(t) + ' ' + camel(n) for n, t in need)})")
            self.put("{")
            for n, t, v in fields:
                self.put(f"    public {self.named(t)} {pascal(n)} = {self.to(t, v) if v is not None else camel(n)};")
            self.put("}")

    # ---- the whole program
    def write(self):
        L, body = self.lang, self.tree.body
        if self.part:
            for s in body:
                self.stmt(s)
            self.before(len(self.lines) + 1)
            return self.finish("\n".join(self.out))
        body = [s for s in body if not isinstance(s, ast.ImportFrom)]
        self.done |= {s.lineno for s in self.tree.body if isinstance(s, ast.ImportFrom)}
        if L in ("python", "javascript"):
            for s in body:
                self.stmt(s)
            self.before(len(self.lines) + 1)
            text = "\n".join(self.out).strip("\n")
            if L == "python":
                head = [f"from math import {', '.join(sorted(self.uses & {'sin', 'cos', 'sqrt', 'radians'}))}"] if self.uses & {"sin", "cos", "sqrt", "radians"} else []
                head = (["from dataclasses import dataclass"] if "dataclass" in self.uses else []) + head
                return self.finish("\n".join(head + ["from pyray import *"]) + "\n\n" + text)
            return self.finish(text)
        if L == "csharp":
            late = [s for s in body if isinstance(s, ast.ClassDef)]
            for s in body:
                if s in late:  # what they're about goes with them
                    self.before(s.lineno - len(self.above(s)) - len(s.decorator_list))
                    self.done |= set(range(1, s.end_lineno + 1))
                else:
                    self.stmt(s)
            self.before(len(self.lines) + 1)
            text = "\n".join(self.out).strip("\n")
            self.out = []
            for s in late:
                self.put("")
                for c in self.above(s):
                    self.comment(c)
                self.struct(s)
            text += "\n" + "\n".join(self.out) if self.out else ""
            vectors = "using System.Numerics;\n" if re.search(r"\bVector[234]\b", text) else ""
            return self.finish(f"{vectors}using Raylib_cs;\nusing static Raylib_cs.Raylib;\n\n" + text)
        # C++ and Java: what functions share, and the functions, go outside main
        early, later = [], []
        for s in body:
            name = s.targets[0].id if isinstance(s, ast.Assign) and isinstance(s.targets[0], ast.Name) else s.target.id if isinstance(s, ast.AnnAssign) and isinstance(s.target, ast.Name) else None
            first = name in self.shared and name not in self.globals
            if isinstance(s, (ast.ClassDef, ast.FunctionDef)) or first:
                early.append((s, name if first else None))
                if first:
                    self.globals.add(name)
            else:
                later.append(s)
        head, start = [], []
        self.depth = 1 if L == "java" else 0
        last = None
        for s, name in early:
            for c in self.above(s):
                if self.out and self.out[-1] != "" and not self.out[-1].strip().startswith("//"):
                    self.put("")
                self.comment(c)
            self.done |= set(range(s.lineno - len(self.above(s)), s.lineno))
            if name is None:
                if self.out and self.out[-1] != "" and not self.out[-1].strip().startswith("//"):
                    self.put("")
                self.only(s)
                self.put("")
                last = "block"
                continue
            t = self.type(s.annotation) if isinstance(s, ast.AnnAssign) else self.kind(s.value)
            self.types[name] = t
            if t.startswith("list[") and name not in self.grows:
                self.__dict__.setdefault("fixed", set()).add(name)
            where = "static " if L == "java" else ""
            if any(isinstance(x, ast.Call) and isinstance(x.func, ast.Name) and x.func.id in FUNCS for x in ast.walk(s.value)):
                self.put(f"{where}{self.named(t)} {self.name(name)};")
                start.append((s, name))
            else:
                self.put(self.declare(name, t, s.value, where) + self.tail(s.end_lineno))
            last = "value"
        if self.out and self.out[-1] != "":
            self.put("")
        self.put("int main() {" if L == "cpp" else "public static void main(String[] args) {")
        self.depth += 1
        self.done = set()
        hidden = self.hidden = set()
        for s, name in early:
            if (s, name) not in start:
                hidden |= set(range(s.lineno - len(self.above(s)), s.end_lineno + 1))
        for s in body:
            if (s, getattr(getattr(s, "targets", [None])[0], "id", None)) in start or s in later:
                self.done |= {k for k in hidden if k < s.lineno}
                self.gap(s)
                self.stmt(s)
        self.done |= hidden
        self.before(len(self.lines) + 1)
        self.depth -= 1
        while self.out[-1] == "":
            self.out.pop()
        self.put("}")
        text = "\n".join(self.out)
        if L == "cpp":
            inc = ['#include "raylib.h"'] + ['#include "raymath.h"'] * ("raymath" in self.uses) + [f"#include <{h}>" for h in ("algorithm", "cmath", "string", "vector") if h in self.uses]
            return self.finish("\n".join(inc) + "\n\n" + text)
        imports = "import static com.raylib.Colors.*;\nimport static com.raylib.Raylib.*;\n" + ("\nimport java.util.*;\n" if "java.util.*" in self.uses else "")
        return self.finish(imports + "\npublic class Main {\n" + text.rstrip("\n") + "\n}")

    def gap(self, s):
        """The empty line before a statement, when what was between is somewhere else now."""
        k = s.lineno - len(self.above(s)) - 1
        if k >= 1 and not self.lines[k - 1].strip() and self.out[-1] != "" and not self.out[-1].endswith("{"):
            self.put("")

    def only(self, s):
        self.done |= set(range(1, s.lineno))
        self.stmt(s)

    def above(self, s):
        """The comment lines right above a statement."""
        out, k = [], (s.decorator_list[0].lineno if getattr(s, "decorator_list", None) else s.lineno) - 1
        while k in self.comments and self.lines[k - 1].strip().startswith("#") and self.comments[k][1][:1] not in ("<", ">"):
            out.insert(0, self.comments[k][1])
            k -= 1
        return out

    def finish(self, text):
        text = re.sub(r"\n{3,}", "\n\n", text).strip("\n")
        if self.lang == "javascript":  # two spaces is the custom there
            text = re.sub(r"^( {4})+", lambda m: m[0][::2], text, flags=re.M)
        if self.lang == "csharp":  # braces have a line of their own there
            out = []
            for l in text.split("\n"):
                pad = l[:len(l) - len(l.lstrip())]
                body, c = (l[:l.index("  //")], l[l.index("  //"):]) if "  //" in l and l.strip()[:2] != "//" else (l, "")
                if body.strip().startswith("} else"):
                    out.append(pad + "}")
                    body = pad + body.strip()[2:]
                if body.endswith(" {") and not body.strip().startswith("//"):
                    out += [body[:-2] + c, pad + "{"]
                else:
                    out.append(body + c)
            text = "\n".join(out)
        return text


def program(source, lang, part=False):
    w = Writer(source, lang, part)
    return w.write()


def lesson_text(text, lang):
    """A file of content/raylib as this language's course has it."""
    lines, out, i = text.split("\n"), [], 0
    while i < len(lines):
        l = lines[i]
        m = re.match(r"\[(-?)([a-z ]+)\] ?(.*)$", l)
        if m and set(m[2].split()) <= set(LANGS):
            i += 1
            if (lang in m[2].split()) != bool(m[1]):
                out.append(words(m[3], lang))
            continue
        if l.startswith("```ray"):
            end = next(k for k in range(i + 1, len(lines)) if lines[k] == "```")
            part = l.strip().endswith("part")
            source = "\n".join(lines[i + 1:end])
            try:
                out += [f"```{lang}{' part' if part else ''}", program(source, lang, part), "```"]
            except Problem as e:
                raise Problem(f"line {i + 1} ({lang}): {e}")
            i = end + 1
            continue
        if l.startswith("```"):
            end = next(k for k in range(i + 1, len(lines)) if lines[k] == "```")
            out += lines[i:end + 1]
            i = end + 1
            continue
        if l.startswith("=== lesson "):
            l = f"=== lesson {lang}-ray-{l[11:]}"
        out.append(words(l, lang))
        i += 1
    return "\n".join(out)


if __name__ == "__main__":
    import sys
    src = open(sys.argv[1]).read()
    for l in sys.argv[2:] or LANGS:
        print(f"---------------- {l}\n{program(src, l)}")
