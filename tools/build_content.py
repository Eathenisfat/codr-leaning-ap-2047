#!/usr/bin/env python3
"""Turns content/*.txt course files into app/src/main/assets/courses/*.json.

Course file format (one file per language, or a folder of files read in name order):

    @language luau
    @name Luau
    @runnable yes
    @blurb One line description

    === placement
    ? [beginner] Question text
    ```luau
    optional code shown with the question
    ```
    - wrong option
    * right option
    ! explanation shown after answering

    === unit Unit title | One line about it          (optional; without units, levels are used)

    === lesson some-id | beginner | Lesson title
    Paragraphs. `inline code` and **bold** work.

    ```luau
    code block
    ```

    ```luau 3d
    an example whose button opens it in the 3D workspace ("play" also joins as a player)
    ```
    ```luau error
    an example that's meant to stop with an error
    ```

    ```luau world
    part("Door", Vector3.new(6, 8, 1), Vector3.new(0, 4, 0), Color3.new(1, 0, 0), { Transparency = 0.5 })
    ```
    Not shown: parts that are already in the Workspace for the 3D examples and the exercise after it. They're real
    parts in the Explorer when the lesson is opened there. With "builds on: last" they come on top of the last ones.

    > A tip box.

    C++, Java and C# examples can leave out main and the includes: whole_program() adds them for the "Try it" button.
    "```cpp part" has no button (it can't run alone), "```cpp error" is meant to fail and "```cpp warn" to be warned about.
    A "```cpp before" block isn't shown: it's put in front of the examples after it, until the next one.

    --- exercise
    The task description.
    starter:
    ```luau
    -- starting code
    ```
    solution:
    ```luau
    print("hi")
    ```
    fix: old => new    (instead of a solution: the starter with this changed; \\n is a line end. Can be used more than once)
    code:              (instead of starter and solution: the solution, where the lines from `--< note` to
                        `-->` are missing from the starter; the note stays behind as a comment)
    output:            (exact output, or use "contains:" for partial)
    ```
    hi
    ```
    builds on: last    (starter and solution only hold the scripts that are new or changed since the lesson before)
    run: play          (or 3d; Luau exercises that need a world or a player)
    check:             (Luau run after the learner's code, sees its locals; use check(condition, "message"))
    ```
    check(coins == 5, "coins should be 5")
    ```
    input:             (what the program reads, typed in for the learner)
    ```
    Kim
    ```
    check after 2:     (the same, but started two seconds in: for code that never ends. Can't see locals.)
    require: regex :: message shown when the code does not match
    hint: A hint.

    --- quiz
    (same question format as placement, without the [level])

content/hunts/<language>.txt holds the bug hunts: "=== hunt id | level | title", what somebody noticed, and an exercise.

content/quizzes/<language>.txt holds more questions: a lesson id, then questions as above with the right answer first.
They go behind the lesson's own, with the answers mixed.

content/whys/<language>.txt holds the whys that aren't in the lesson itself ("why:" in an exercise, "!" under a question):
"lesson-id: why the solution works" and "lesson-id ?0: why the answer to its first question is right".

Usage: build_content.py [--verify] [@language ...] [lesson-id-start ...]
  --verify  also runs every exercise solution and checks it passes.
"""
import concurrent.futures
import hashlib
import json
import os
import re
import subprocess
import sys
import tempfile
import threading

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SRC = os.path.join(ROOT, "content")
OUT = os.path.join(ROOT, "app", "src", "main", "assets", "courses")
COMPILED = ("cpp", "java", "csharp")
LEVELS = ("beginner", "intermediate", "advanced")


sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "raylib"))
import lessons as games  # noqa: E402

class ParseError(Exception):
    pass


def take_code(lines, i):
    """lines[i] is a ``` fence. Returns (lang, code, next index)."""
    lang = lines[i].strip()[3:].strip()
    i += 1
    buf = []
    while i < len(lines) and lines[i].strip() != "```":
        buf.append(lines[i])
        i += 1
    if i >= len(lines):
        raise ParseError("unclosed code fence")
    # tabs become 4 spaces: the app editor shows spaces consistently
    return lang, "\n".join(buf).replace("\t", "    "), i + 1


def parse_questions(lines, with_level):
    qs = []
    q = None
    i = 0
    while i < len(lines):
        line = lines[i]
        s = line.strip()
        if s.startswith("? "):
            text = s[2:].strip()
            level = None
            if with_level:
                m = re.match(r"\[(\w+)\]\s*(.*)", text)
                if not m or m.group(1) not in LEVELS:
                    raise ParseError(f"placement question needs [level]: {text}")
                level, text = m.group(1), m.group(2)
            q = {"q": text, "options": [], "answer": -1}
            if level:
                q["level"] = level
            qs.append(q)
        elif s.startswith("```"):
            _, code, i = take_code(lines, i)
            q["code"] = code
            continue
        elif s.startswith("- ") or s.startswith("* "):
            if s.startswith("* "):
                if q["answer"] != -1:
                    raise ParseError(f"two right answers: {q['q']}")
                q["answer"] = len(q["options"])
            q["options"].append(s[2:].strip())
        elif s.startswith("! "):
            q["explain"] = s[2:].strip()
        elif s:
            raise ParseError(f"unexpected line in quiz: {s}")
        i += 1
    for q in qs:
        if q["answer"] < 0 or len(q["options"]) < 2:
            raise ParseError(f"question needs options and one * answer: {q['q']}")
    return qs


def parse_body(lines):
    blocks = []
    para = []

    def flush():
        if para:
            blocks.append({"t": "p", "text": " ".join(x.strip() for x in para)})
            para.clear()

    i = 0
    while i < len(lines):
        s = lines[i].strip()
        if s.startswith("```"):
            flush()
            lang, code, i = take_code(lines, i)
            blocks.append({"t": "code", "lang": lang, "text": code})
            continue
        if s.startswith("> "):
            flush()
            tip = [s[2:]]
            i += 1
            while i < len(lines) and lines[i].strip().startswith("> "):
                tip.append(lines[i].strip()[2:])
                i += 1
            blocks.append({"t": "tip", "text": " ".join(tip)})
            continue
        m = re.match(r"(- |\d+\. )(.*)", s)
        if m:
            flush()
            ordered = m.group(1) != "- "
            items = []
            while i < len(lines):
                m = re.match(r"(- |\d+\. )(.*)", lines[i].strip())
                if not m:
                    break
                items.append(m.group(2))
                i += 1
            blocks.append({"t": "list", "ordered": ordered, "items": items})
            continue
        if s.startswith("## "):
            flush()
            blocks.append({"t": "h", "text": s[3:]})
        elif s == "":
            flush()
        else:
            para.append(s)
        i += 1
    flush()
    return blocks


def parse_exercise(lines):
    ex = {"require": []}
    prompt = []
    i = 0
    while i < len(lines):
        s = lines[i].strip()
        after = re.fullmatch(r"check after ([\d.]+):", s)
        if after:
            ex["after"] = float(after.group(1))
            s = "check:"
        key = s.rstrip(":") if s.endswith(":") and s[:-1] in ("starter", "solution", "output", "contains", "check", "code", "input", "play") else None
        if key:
            i += 1
            while i < len(lines) and not lines[i].strip():
                i += 1
            if i >= len(lines) or not lines[i].strip().startswith("```"):
                raise ParseError(f"{key}: must be followed by a code block")
            lang, code, i = take_code(lines, i)
            if key == "check" and lang == "gdscript":
                ex["godot"] = True
            if key == "check" and lang != "":
                ex["check"] = code
                continue
            if key == "check":
                if "--" in code:
                    raise ParseError("no comments in check: it's joined into one line")
                code = " ".join(l.strip() for l in code.split("\n"))
            if key == "code":
                gap = re.compile(r"^([ \t]*)(--|//|#)<[ ]?([^\n]*)\n(.*?)^[ \t]*\2>\n?", re.M | re.S)
                if not gap.search(code + "\n"):
                    raise ParseError("code: needs a gap, from --< to -->")
                ex["starter"] = gap.sub(lambda m: (f"{m[1]}{m[2]} {m[3]}\n" if m[3] else "") + "\n", code + "\n").rstrip("\n")
                ex["solution"] = gap.sub(lambda m: m[4], code + "\n").rstrip("\n")
            else:
                ex[key] = code
            continue
        if s.startswith("fix:"):
            ex.setdefault("fixes", []).append(lines[i][lines[i].index("fix:") + 5:])
        elif s.startswith("require:"):
            body = s[len("require:"):].strip()
            if "::" not in body:
                raise ParseError("require needs 'regex :: message'")
            rx, msg = body.split("::", 1)
            re.compile(rx.strip())
            ex["require"].append({"re": rx.strip(), "msg": msg.strip()})
        elif s == "builds on: last":
            ex["builds"] = True
        elif s.startswith("run:"):
            ex["run"] = s[4:].strip()
            if ex["run"] not in ("3d", "play", "page"):
                raise ParseError("run: is 3d, play or page")
        elif s.startswith("hint:"):
            ex["hint"] = s[5:].strip()
        elif s.startswith("why:"):
            ex["why"] = s[4:].strip()
        else:
            prompt.append(lines[i])
        i += 1
    ex["prompt"] = parse_body(prompt)
    for fix in ex.pop("fixes", []):
        # (an arrow can be part of the code itself, so it's the one that makes the old text fit)
        code = ex.get("solution", ex["starter"])
        fix = fix.replace("\t", "    ").replace("\\t", "    ")
        cuts = [(fix[:m.start()], fix[m.end():]) for m in re.finditer(" => ", fix)]
        fits = [(old, new) for old, new in ((a.replace("\\n", "\n"), b.replace("\\n", "\n")) for a, b in cuts) if code.count(old) == 1]
        if not fits:
            raise ParseError(f"fix: isn't in the starter exactly once: {fix}")
        ex["solution"] = code.replace(*fits[-1])
    if ex.pop("godot", False):
        ex["play"] = ex.pop("check")
    if "solution" not in ex:
        raise ParseError("exercise needs a solution")
    ex.setdefault("starter", "")
    if not ex["require"]:
        del ex["require"]
    if not {"output", "contains", "require", "check", "play"} & set(ex):
        raise ParseError("exercise needs output:, contains:, check: or require:")
    return ex


def furnish(blocks, world):
    """Gives each 3D example the parts of the last ```luau world block before it, and drops those blocks."""
    out = []
    for b in blocks:
        if b["t"] == "code" and b["lang"] == "luau world":
            world = b["text"]
            continue
        if world and b["t"] == "code" and b["lang"] in ("luau 3d", "luau play"):
            b["world"] = world
        out.append(b)
    return out, world


def in_world(world, code):
    """The same as LessonScripts.inWorld."""
    if not world:
        return code
    return f"--== World\n{world}\n" + (code if re.search(r"^--== ", code, re.M) else f"--== Main\n{code}")


def merge_scripts(base, new):
    """Both hold several scripts under --== lines; the ones in `new` replace or join those in `base`."""
    def split(code):
        out = {}
        for part in re.split(r"^(?=(?:--|#)== )", code, flags=re.M):
            if part.strip():
                out[part.split("\n", 1)[0].strip()] = part.rstrip("\n")
        return out
    if not new.startswith(("--== ", "#== ")):
        raise ParseError("builds on: needs scripts under --== lines")
    return "\n".join({**split(base), **split(new)}.values())


def parse_course(path):
    hunts = os.path.join(SRC, "hunts", os.path.basename(path).removesuffix(".txt") + ".txt")
    files = [os.path.join(path, f) for f in sorted(os.listdir(path)) if f.endswith(".txt")] if os.path.isdir(path) else [path]
    texts = [open(f, encoding="utf-8").read() for f in files]
    lang = os.path.basename(path)
    if lang in games.LANGS:  # the lessons that are the same for all of these
        shared = os.path.join(SRC, "raylib")
        for f in sorted(f for f in os.listdir(shared) if f.endswith(".txt")):
            try:
                texts.append(games.lesson_text(open(os.path.join(shared, f), encoding="utf-8").read(), lang))
            except games.Problem as e:
                raise ParseError(f"raylib/{f}, {e}") from None
    lines = "\n".join(texts + ([open(hunts, encoding="utf-8").read()] if os.path.exists(hunts) else [])).split("\n")
    course = {"lessons": [], "placement": [], "hunts": []}
    sections = []  # (header, lines)
    cur = None
    for line in lines:
        if line.startswith("@") and cur is None:
            k, _, v = line[1:].partition(" ")
            course[k] = v.strip()
            continue
        if line.startswith("=== "):
            cur = (line[4:].strip(), [])
            sections.append(cur)
            continue
        if cur is not None:
            cur[1].append(line)
    course["runnable"] = course.get("runnable") == "yes"
    for header, body in sections:
        try:
            if header == "placement":
                course["placement"] = parse_questions(body, True)
                continue
            if header.startswith("unit "):
                title, _, about = header[5:].partition("|")
                course.setdefault("units", []).append({"title": title.strip(), "about": about.strip()})
                continue
            m = re.match(r"(?:lesson|hunt)\s+([\w-]+)\s*\|\s*(\w+)\s*\|\s*(.+)", header)
            if not m:
                raise ParseError(f"bad header: {header}")
            lid, level, title = m.groups()
            if level not in LEVELS:
                raise ParseError(f"bad level {level}")
            parts = {"body": []}
            key = "body"
            for line in body:
                if line.startswith("--- "):
                    key = line[4:].strip()
                    parts[key] = []
                else:
                    parts[key].append(line)
            lesson = {"id": lid, "level": level, "title": title.strip(), "body": parse_body(parts["body"])}
            lesson["body"], world = furnish(lesson["body"], "")
            if "exercise" in parts:
                ex = lesson["exercise"] = parse_exercise(parts["exercise"])
                ex["prompt"], world = furnish(ex["prompt"], world)
                builds = ex.pop("builds", False)
                if builds:
                    world = "\n".join(filter(None, [course["lessons"][-1]["exercise"].get("world"), world]))
                if world and "run" in ex:
                    ex["world"] = world
                if builds:
                    base = course["lessons"][-1]["exercise"]["solution"]
                    ex["starter"], ex["solution"] = merge_scripts(base, ex["starter"]), merge_scripts(base, ex["solution"])
            if "quiz" in parts:
                lesson["quiz"] = parse_questions(parts["quiz"], False)
            if "exercise" not in lesson and "quiz" not in lesson:
                raise ParseError("lesson needs an exercise or a quiz")
            if header.startswith("hunt "):
                course["hunts"].append(lesson)
                continue
            if "units" in course:
                lesson["unit"] = len(course["units"]) - 1
            course["lessons"].append(lesson)
        except ParseError as e:
            raise ParseError(f"{os.path.basename(path)} [{header}]: {e}") from None
    ids = [l["id"] for l in course["lessons"] + course["hunts"]]
    if len(ids) != len(set(ids)):
        raise ParseError(f"{path}: duplicate lesson ids")
    add_quizzes(course, os.path.join(SRC, "quizzes", os.path.basename(path).removesuffix(".txt") + ".txt"))
    add_whys(course, os.path.join(SRC, "whys", os.path.basename(path).removesuffix(".txt") + ".txt"))
    return course


def add_quizzes(course, path):
    """Questions from content/quizzes, behind the lesson's own. The right answer stands first there, so they get mixed here,
    always in the same way."""
    if not os.path.exists(path):
        return
    lessons = {l["id"]: l for l in course["lessons"]}
    for part in re.split(r"\n(?=[a-z][\w-]*\n\? )", "\n" + open(path, encoding="utf-8").read().strip()):
        if not part.strip():
            continue
        name, _, text = part.strip().partition("\n")
        if name not in lessons:
            raise ParseError(f"{path}: questions for no lesson: {name}")
        for q in parse_questions(text.split("\n"), False):
            right = q["options"][q["answer"]]
            q["options"].sort(key=lambda o: hashlib.md5((q["q"] + o).encode()).digest())
            q["answer"] = q["options"].index(right)
            lessons[name].setdefault("quiz", []).append(q)


def add_whys(course, path):
    """Fills in the whys from content/whys. The app always offers "Explain why", so every exercise and question needs one."""
    whys = {}
    for line in open(path, encoding="utf-8").read().splitlines() if os.path.exists(path) else []:
        if line.strip():
            key, _, text = line.partition(": ")
            if not text.strip() or key in whys:
                raise ParseError(f"{path}: empty or double: {key}")
            whys[key] = text.strip()
    missing = []
    for l in course["lessons"] + course["hunts"]:
        spots = [(l["id"], l["exercise"], "why")] if "exercise" in l else []
        spots += [(f"{l['id']} ?{i}", q, "explain") for i, q in enumerate(l.get("quiz", []))]
        for key, thing, field in spots:
            if key in whys and thing.get(field):
                raise ParseError(f"{path}: {key} has two whys")
            if key in whys:
                thing[field] = whys.pop(key)
            if not thing.get(field):
                missing.append(key)
    missing += [q["q"] for q in course["placement"] if not q.get("explain")]
    if missing:
        raise ParseError(f"{path}: no why for {', '.join(missing)}")
    if whys:
        raise ParseError(f"{path}: whys for nothing: {', '.join(whys)}")


# ---- verification --------------------------------------------------------------------

def norm(text):
    return "\n".join(l.rstrip() for l in text.replace("\r", "").strip("\n").split("\n")).strip()


HOST = os.environ.get("CODR_LUAU_HOST", "/tmp/codr_luau_host")
SHIM = os.path.join(ROOT, "app/src/main/assets/luau/shim.luau")
# the same as checkedCode in LessonScreen.kt
CHECK = 'local function check(c, m) if not c then print("\\1" .. (m or "")) coroutine.yield() end end '


def with_check(code, ex):
    if "check" not in ex and "run" in ex:  # nothing says when it's done, so: after two seconds
        ex = ex | {"check": "", "after": 2}
    if "check" in ex and re.search(r"^--== ", code, re.M):  # several scripts: the check is one more
        return f"{code}\n--== Check\ntask.wait({ex.get('after', 1)}) {CHECK}{ex['check']} print('\\1ok')"
    if "check" not in ex:
        return code
    if "after" in ex:
        return f"task.delay({ex['after']}, function() {CHECK}{ex['check']} print('\\1ok') end) " + code
    return f"{code}\ndo {CHECK}{ex['check']} print('\\1ok') end"


def run_luau(code, mode, limit):
    """Runs until it ends, prints the check's mark, or the time is up. Returns (printed, everything, mark)."""
    with tempfile.NamedTemporaryFile("w", suffix=".luau", delete=False) as f:
        f.write(code)
    p = subprocess.Popen([HOST, SHIM, f.name] + ([f"--{mode}"] if mode else []), stdin=subprocess.DEVNULL,
                         stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True)
    stop = threading.Timer(limit, p.kill)
    stop.start()
    printed, everything, mark = [], [], None
    for line in p.stdout:
        if "\1" in line:
            mark = line.split("\1", 1)[1].rstrip("\n")
            p.kill()
            break
        everything.append(line)
        if not re.match(r"\[(error|warn|info|system|gui)", line):
            printed.append(line)
    p.wait()
    stop.cancel()
    os.unlink(f.name)
    return "".join(printed), "".join(everything), mark


def run_solution(lang, code):
    if lang == "luau":
        return run_luau(code, None, 20)[1]
    raise ValueError(lang)


def check(ex, code, output):
    problems = []
    if "output" in ex and norm(output) != norm(ex["output"]):
        problems.append(f"output mismatch:\n--- got\n{output}\n--- want\n{ex['output']}")
    if "contains" in ex:
        for line in norm(ex["contains"]).split("\n"):
            if line not in output:
                problems.append(f"missing output line: {line}")
    for r in ex.get("require", []):
        if not re.search(r["re"], code, re.S):
            problems.append(f"solution fails require {r['re']}")
    return problems


CHECKS = {"cpp": """
#line 1 "check"
static void check(bool ok, const char* why) { if (!ok) { std::printf("\\1%s\\n", why); std::fflush(stdout); std::_Exit(0); } }
extern "C" void codr_check() {
%s
std::printf("\\1ok\\n"); }
""", "java": """
class CodrCheck {
static class Stop extends RuntimeException {}
static void check(boolean ok, String why) { if (!ok) { System.out.println("\\1" + why); throw new Stop(); } }
static void run() throws Throwable {
%s
System.out.println("\\1ok"); } }
""", "csharp": """
static class CodrCheck {
class Stop : System.Exception;
static void check(bool ok, string why) { if (!ok) { System.Console.WriteLine("\\u0001" + why); throw new Stop(); } }
public static void Run() {
%s
System.Console.WriteLine("\\u0001ok"); } }
"""}


def compiled_check(lang, code, ex):
    """The learner's code with the check attached. The same as checkedCode in LessonScreen.kt."""
    return code if "check" not in ex else code + CHECKS[lang].replace("\n%s\n", "\n" + ex["check"] + "\n")


CPP_USES = re.findall(r'\["([\w.]+)", "([^"]+)"(?:, \[([^\]]*)\])?\]', open(os.path.join(ROOT, "tools/cpp/includes.js")).read())


def whole_program(lang, code, before=""):
    """Puts the statements of a short example into main, and adds what it needs at the top."""
    if is_game(code):
        return code
    if re.search(r"\b[mM]ain\s*\(", code):
        return code
    code = before + "\n" + code if before else code
    if lang != "cpp":
        return whole_java(code) if lang == "java" else whole_csharp(code)
    top, body, depth, into = [], [], 0, None
    declares = re.compile(r"#|(template|struct|class|enum|using|namespace|concept|union|static_assert|inline|constexpr|consteval|constinit)\b"
                          r"|[\w:<>,&*\[\] ]+[ &*](operator.{1,3}|[\w:~]+)\([^;]*\)[^;=]*(\{.*|=.*)?$|[\w:]+::~?\w+\(.*\{")
    for line in code.split("\n"):
        if depth == 0 and not (into is top and line[:1] in " \t"):
            if line.strip().startswith("//") or not line.strip():
                pass  # stays with what came before
            elif into is top and top and line.startswith((":", "{", "requires")):
                pass
            elif top and top[-1].startswith("template") and into is top:
                pass
            else:
                into = top if declares.match(line) and not re.match(r"(return|else|if|for|while|switch|do|std::cout)\b", line) else body
        (body if into is None else into).append(line)
        bare = re.sub(r'"(\\.|[^"\\])*"|\'(\\.|[^\'\\])\'|//.*', "", line)
        depth += bare.count("{") + bare.count("(") - bare.count("}") - bare.count(")")
    text = "\n".join(top + body)
    text = re.sub(r"//.*", "", text)
    has = set(re.findall(r"#include <([^>]+)>", text))
    names = set(re.findall(r"std::(?:ranges::)?(\w+)", text))
    need = [h for h, words, other in CPP_USES if h not in has and names & set(words.split()) and not has & set(re.findall(r"[\w.]+", other))]
    includes = [l for l in top if l.startswith("#include")] + [f"#include <{h}>" for h in need]
    top = "\n".join(l for l in top if not l.startswith("#include")).strip("\n")
    body = "\n".join("    " + l if l.strip() else "" for l in body).strip("\n")
    return "\n".join(sorted(set(includes)) + [""] * 2 * bool(includes)) + (top + "\n\n" if top else "") + "int main() {\n" + body + "\n}"


TYPE = r"((public|private|internal|static|abstract|final|sealed|non-sealed|readonly|partial|ref|file|strictfp)\s+)*(class|interface|enum|record|@interface|struct|delegate)\b"


def pieces(code):
    """The parts of a program that stand on their own: a line, or lines up to the closing bracket, with what's above them."""
    out, now, depth = [], [], 0
    for line in code.split("\n"):
        now.append(line)
        bare = re.sub(r'"(\\.|[^"\\])*"|\'(\\.|[^\'\\])\'|//.*', "", line)
        depth += len(re.findall(r"[{(\[]", bare)) - len(re.findall(r"[})\]]", bare))
        text = bare.strip()
        if depth == 0 and text and not text.startswith(("@", "///")) and (text.endswith((";", "}")) or text.startswith("//")):
            out.append("\n".join(now))
            now = []
    if "".join(now).strip():
        out.append("\n".join(now))
    # else, catch and finally belong to what's before them
    joined = []
    for p in out:
        first = re.sub(r"^(\s|//.*\n)*", "", p)
        if joined and re.match(r"(else|catch|finally|while\s*\(.*\);)\b", first) or joined and first.startswith("."):
            joined[-1] += "\n" + p
        else:
            joined.append(p)
    return joined


def first_line(piece):
    return next((l for l in piece.split("\n") if l.strip() and not l.strip().startswith(("//", "@", "[", "*", "/*"))), "")


JAVA_USES = {
    "java.util": "List ArrayList LinkedList Map HashMap TreeMap LinkedHashMap EnumMap Set HashSet TreeSet LinkedHashSet EnumSet Queue Deque ArrayDeque PriorityQueue Arrays Collections "
                 "Collection Iterator ListIterator Scanner Random Optional OptionalInt OptionalDouble Objects Comparator StringJoiner UUID BitSet Locale NoSuchElementException ConcurrentModificationException "
                 "IntSummaryStatistics DoubleSummaryStatistics Base64 Formatter Currency Stack Vector Properties Timer TimerTask SequencedCollection SequencedMap NavigableMap SortedMap NavigableSet InputMismatchException HexFormat Calendar Date SplittableRandom Spliterator",
    "java.util.stream": "Stream IntStream LongStream DoubleStream Collectors StreamSupport Collector",
    "java.util.function": "Function BiFunction Supplier Consumer BiConsumer Predicate BiPredicate UnaryOperator BinaryOperator IntFunction IntPredicate IntUnaryOperator IntBinaryOperator ToIntFunction ToDoubleFunction IntConsumer IntSupplier BooleanSupplier DoubleUnaryOperator",
    "java.io": "IOException File BufferedReader BufferedWriter InputStreamReader FileReader FileWriter PrintWriter UncheckedIOException InputStream OutputStream ByteArrayInputStream ByteArrayOutputStream Serializable Closeable StringReader StringWriter ObjectOutputStream ObjectInputStream FileNotFoundException DataInputStream DataOutputStream FileInputStream FileOutputStream",
    "java.nio.file": "Files Path Paths StandardOpenOption NoSuchFileException StandardCopyOption FileVisitResult",
    "java.util.concurrent": "ExecutorService Executors Future CompletableFuture TimeUnit ConcurrentHashMap CountDownLatch Callable ConcurrentLinkedQueue BlockingQueue ArrayBlockingQueue LinkedBlockingQueue ThreadLocalRandom ExecutionException Semaphore CyclicBarrier ScheduledExecutorService ForkJoinPool RecursiveTask CopyOnWriteArrayList Phaser Exchanger",
    "java.util.concurrent.atomic": "AtomicInteger AtomicLong AtomicBoolean AtomicReference LongAdder",
    "java.util.concurrent.locks": "ReentrantLock Lock Condition ReadWriteLock ReentrantReadWriteLock StampedLock",
    "java.time": "LocalDate LocalTime LocalDateTime Duration Period Instant ZonedDateTime ZoneId DayOfWeek Month Year YearMonth OffsetDateTime ZoneOffset Clock",
    "java.time.format": "DateTimeFormatter DateTimeParseException FormatStyle", "java.time.temporal": "ChronoUnit TemporalAdjusters ChronoField",
    "java.math": "BigInteger BigDecimal RoundingMode MathContext", "java.util.regex": "Pattern Matcher PatternSyntaxException MatchResult", "java.text": "DecimalFormat NumberFormat SimpleDateFormat MessageFormat Normalizer Collator",
    "java.nio.charset": "StandardCharsets Charset", "java.nio": "ByteBuffer IntBuffer CharBuffer ByteOrder",
    "java.lang.reflect": "Method Field Constructor Modifier InvocationTargetException Proxy InvocationHandler", "java.lang.annotation": "Retention RetentionPolicy Target ElementType Documented Repeatable Inherited",
}


def java_imports(text, top):
    """import lines for the library classes that [text] uses without one."""
    bare = re.sub(r'"(\\.|[^"\\\n])*"|//.*', "", text)
    used = set(re.findall(r"(?<![\w.])[A-Z]\w*", bare))
    own = set(re.findall(r"\b(?:class|interface|enum|record)\s+(\w+)", bare))
    have = " ".join(top)
    out = []
    for package, names in JAVA_USES.items():
        if f"import {package}.*;" in have:
            continue
        out += [f"import {package}.{n};" for n in names.split() if n in used and n not in own and not re.search(rf"import [\w.]+\.{n};", have)]
    return out


def whole_java(code):
    top, types, methods, body = [], [], [], []
    for p in pieces(code):
        line = first_line(p).strip()
        if line.startswith(("import ", "package ")):
            top.append(p.strip("\n"))
        elif re.match(TYPE, line):
            types.append(p.strip("\n"))
        elif re.match(r"(?!return|else|new|throw)((public|private|protected|static|final|synchronized)\s+)*(<.*?>\s*)?[\w.<>,?\[\] ]+\s+\w+\([^;]*\)[^;=]*\{", line) and " new " not in line:
            methods.append(p.strip("\n") if re.search(r"\bstatic\b", line) else p.strip("\n").replace(line, re.sub(r"^((public|private|protected)\s+)?", lambda m: m[0] + "static ", line), 1))
        else:
            body.append(p)
    if not body and types and not methods and not any(re.search(r"\bpublic\b", first_line(t)) for t in types) and False:
        return code
    indent = lambda text, by: "\n".join(" " * by + l if l.strip() else "" for l in text.strip("\n").split("\n"))
    if any(re.match(r"\s*public\b", first_line(t)) for t in types):
        types = [re.sub(r"^public\s+", "", t, count=1, flags=re.M) for t in types]
    top = sorted(set(top + java_imports(code, top)))
    main = "public class Main {\n" + "".join(indent(m, 4) + "\n\n" for m in methods)
    main += "    public static void main(String[] args) throws Exception {\n" + (indent("\n".join(body), 8) + "\n" if body else "") + "    }\n}"
    return "\n\n".join(x for x in ["\n".join(top), main, *types] if x)


CSHARP_USES = {
    "System.Text": "StringBuilder Encoding Rune", "System.Text.Json": "JsonSerializer JsonSerializerOptions JsonDocument JsonElement JsonException JsonNamingPolicy", "System.Text.Json.Nodes": "JsonNode JsonObject JsonArray",
    "System.Text.RegularExpressions": "Regex Match MatchCollection RegexOptions GeneratedRegex",
    "System.Collections.Concurrent": "ConcurrentDictionary ConcurrentQueue ConcurrentBag BlockingCollection ConcurrentStack", "System.Collections.Immutable": "ImmutableArray ImmutableList ImmutableDictionary",
    "System.Collections": "IEnumerable IEnumerator ArrayList Hashtable BitArray", "System.Diagnostics": "Stopwatch Debug", "System.Globalization": "CultureInfo NumberStyles DateTimeStyles", "System.Reflection": "BindingFlags PropertyInfo MethodInfo FieldInfo TargetInvocationException",
    "System.Numerics": "BigInteger BitOperations Complex Vector2 Vector3 INumber IAdditionOperators", "System.Runtime.CompilerServices": "CallerMemberName Unsafe CallerArgumentExpression InlineArray", "System.Runtime.InteropServices": "StructLayout LayoutKind MemoryMarshal Marshal CollectionsMarshal",
    "System.Collections.Frozen": "FrozenDictionary FrozenSet", "System.Threading.Channels": "Channel", "System.Diagnostics.CodeAnalysis": "NotNull MaybeNull NotNullWhen SetsRequiredMembers", "System.Linq.Expressions": "Expression", "System.IO.Compression": "GZipStream ZipArchive CompressionMode",
    "System.Security.Cryptography": "SHA256 RandomNumberGenerator Aes MD5 HMACSHA256", "System.Collections.ObjectModel": "ObservableCollection ReadOnlyCollection Collection", "System.Xml.Linq": "XElement XDocument XAttribute",
}


def whole_csharp(code):
    """C# lets statements stand on their own, but they come after the usings and before the types."""
    top, types, body = [], [], []
    for p in pieces(code):
        line = first_line(p).strip()
        (top if re.match(r"(global )?using [\w.= <>]+;", line) else types if re.match(TYPE, line) else body).append(p.strip("\n"))
    # (what's in the braces of $"..." is code)
    bare = re.sub(r'\$?"(\\.|[^"\\\n])*"|//.*', lambda m: " ".join(re.findall(r"\{([^{}]+)", m[0])) if m[0][0] == "$" else "", code)
    used, own = set(re.findall(r"(?<![\w.])[A-Z]\w*", bare)), set(re.findall(r"\b(?:class|interface|enum|record|struct)\s+(\w+)", bare))
    top += [f"using {n};" for n, names in CSHARP_USES.items() if (used - own) & set(names.split()) and f"using {n};" not in top
            and not (n == "System.Collections" and not re.search(r"\b(IEnumerable|IEnumerator)\b(?!<)|ArrayList|Hashtable|BitArray", bare))]
    if top == [] and (not types or code.strip().startswith(body[0].strip() if body else "\0") and all(code.index(t) > code.index(b) for t in types for b in body)) and body:
        return code
    return "\n\n".join(x for x in ["\n".join(sorted(set(top))), "\n".join(body) or "return;", *types] if x)


def run_compiled(lang, jobs):
    """Runs [{id, code, input}] with the app's own compiler, on several cores. Gives {id: result}."""
    results = {}
    def part(some):
        with tempfile.NamedTemporaryFile("w", suffix=".json", delete=False) as f:
            json.dump(some, f)
        how = ["node", os.path.join(ROOT, "tools/cpp/run.mjs")] if lang == "cpp" else [sys.executable, os.path.join(ROOT, "tools", lang, "run.py")]
        p = subprocess.run(how + ["--jobs", f.name], capture_output=True, text=True)
        os.unlink(f.name)
        if p.returncode:
            raise RuntimeError(p.stderr)
        return [json.loads(l) for l in p.stdout.splitlines()]
    n = max(1, min(os.cpu_count() - 1, len(jobs) // 8 + 1))
    with concurrent.futures.ThreadPoolExecutor(n) as pool:
        for rs in pool.map(part, [jobs[i::n] for i in range(n)]):
            results.update({r["id"]: r for r in rs})
    return results


def verify_compiled(lang, lessons, run=None):
    """verify_lesson for the compiled languages, all lessons in one go."""
    jobs, modes = [], {}
    for l in lessons:
        ex = l.get("exercise")
        for i, b in enumerate(l["body"] + (ex["prompt"] if ex else [])):
            if b["t"] == "code" and b["lang"].split(" ")[0] == lang and b["lang"] != lang + " part":
                key = f"{l['id']}#{i}"
                modes[key] = b["lang"]
                jobs.append({"id": key, "code": b.get("full", b["text"]), "input": "5\n7\nKim\n"})
        if ex:
            for which in ("solution", "starter"):
                if which == "solution" or (ex["starter"] and ("output" in ex or "check" in ex)):
                    jobs.append({"id": f"{l['id']}#{which}", "code": compiled_check(lang, ex[which], ex), "input": ex.get("input", "")})
    results = (run or (lambda j: run_compiled(lang, j)))(jobs)
    codes = {j["id"]: j["code"] for j in jobs}
    for l in lessons:
        probs, ex = [], l.get("exercise")
        for key, mode in modes.items():
            if key.split("#")[0] != l["id"]:
                continue
            r = results[key]
            warned = "warning:" in r["all"]
            if r["ok"] == (mode == lang + " error") or (warned != (mode == lang + " warn") and mode != lang + " error"):
                probs.append(f"example: {r['all'][:900]}\n{codes[key]}")
        if ex:
            def judge(which, code):
                r = results[f"{l['id']}#{which}"]
                printed, _, mark = r["out"].partition("\1")
                bad = check(ex, code, printed)
                if not r["ok"]:
                    bad.append(r["all"][:900])
                elif "check" in ex and mark.strip() != "ok":
                    bad.append(mark.strip() or "the check never finished")
                if which == "solution" and "warning:" in r["all"]:
                    bad.append(r["all"][:900])
                return bad
            probs += judge("solution", ex["solution"])
            if f"{l['id']}#starter" in results and not judge("starter", ex["starter"]):
                probs.append("starter code already passes")
        yield l["id"], probs


def is_game(code):
    return re.search(r"\b(InitWindow|init_window)\(", code) is not None


def verify_games(lang, lessons):
    """The lessons with raylib: every example has to run for a second, and exercises are played like in the app."""
    jobs = []
    for l in lessons:
        ex = l.get("exercise")
        for n, b in enumerate(l["body"] + (ex["prompt"] if ex else [])):
            if b["t"] == "code" and b["lang"] in (lang, lang + " error"):
                jobs.append((l["id"], b["lang"][len(lang) + 1:] or "example", b["text"], "1 no text ~~~"))
        if ex:
            jobs += [(l["id"], which, ex[which], ex["play"]) for which in ("solution", "starter")]
    tools = os.path.join(ROOT, "tools")

    def part(some):
        if lang in ("java", "csharp"):
            with tempfile.NamedTemporaryFile("w", suffix=".json", delete=False) as f:
                json.dump([{"id": i, "code": c, "play": p} for i, (_, _, c, p) in enumerate(some)], f)
            p = subprocess.run([sys.executable, os.path.join(tools, lang, "run.py"), "--jobs", f.name], capture_output=True, text=True)
            os.unlink(f.name)
            rows = [json.loads(x) for x in p.stdout.splitlines()]
        else:
            command = [sys.executable, os.path.join(tools, "python_host.py")] if lang == "python" else ["node", os.path.join(tools, "web_host.js")]
            p = subprocess.run(command, input=json.dumps([{{"cpp": "cpp", "javascript": "js"}.get(lang, "code"): c, "play": p} for _, _, c, p in some]), capture_output=True, text=True)
            rows = json.loads(p.stdout or "[]")
            for r in rows:
                r["all"] = "".join(t + "\n" * (lang == "javascript") for _, t in r["out"])
        if p.returncode or len(rows) != len(some):
            raise RuntimeError(p.stderr[-3000:])
        return rows
    n = 1 if lang in ("cpp", "javascript") else min(3, len(jobs))
    results = [None] * len(jobs)
    with concurrent.futures.ThreadPoolExecutor(n or 1) as pool:
        for k, rows in enumerate(pool.map(part, [jobs[k::n] for k in range(n)])):
            results[k::n] = rows
    bad = {}
    for (lid, what, code, _), r in zip(jobs, results):
        good = r.get("mark") == "ok" and (r["ok"] or lang in ("cpp", "javascript"))
        if good == (what in ("error", "starter")) or what != "starter" and "warning:" in r["all"]:
            bad.setdefault(lid, []).append("starter code already passes" if what == "starter" else f"{what}: {r.get('mark')}\n{r['all'][:1200]}")
    return [(l["id"], bad.get(l["id"])) for l in lessons]


def godot_jobs(jobs):
    """Runs [{code, check, window, seconds}] in Godot (CODR_GODOT is its program) with the app's own project; gives [(marks, lines)]."""
    def one(job):
        with tempfile.TemporaryDirectory() as folder:
            with open(os.path.join(folder, "job.json"), "w") as f:
                json.dump(job, f)
            try:
                subprocess.run([os.environ.get("CODR_GODOT", "godot"), "--headless", "--path", os.path.join(ROOT, "tools", "godot", "project"), "--", folder],
                               capture_output=True, timeout=60)
            except subprocess.TimeoutExpired:
                pass
            path = os.path.join(folder, "out.txt")
            return [l.partition(" ")[::2] for l in open(path, encoding="utf-8", errors="replace").read().splitlines()] if os.path.exists(path) else []
    with concurrent.futures.ThreadPoolExecutor(2 * os.cpu_count()) as pool:
        return list(pool.map(one, jobs))


def verify_godot(lessons):
    """Every example has to run (for half a second, if it draws), and exercises are checked the way the app does."""
    jobs, about = [], []
    for l in lessons:
        ex = l.get("exercise")
        for b in l["body"] + (ex["prompt"] if ex else []):
            if b["t"] == "code" and b["lang"] in ("gdscript", "gdscript error"):
                draws = ".tscn" in b["text"] or "add_child(" in b["text"] or not re.search(r"^extends Node$", b["text"], re.M)
                jobs.append({"code": b["text"], "check": "await wait(0.6)" if draws else "", "seconds": 4 if re.search(r"await|_process|timeout", b["text"]) else 0.1})
                about.append((l["id"], b["lang"][9:] or "example", b, b["text"]))
        for what in ("solution", "starter") if ex else ():
            jobs.append({"code": ex[what], "check": ex.get("play", ""), "seconds": 2 if "await" in ex[what] else 0.1})
            about.append((l["id"], what, ex, ex[what]))
    bad = {}
    for (lid, what, ex, code), rows in zip(about, godot_jobs(jobs)):
        everything = "\n".join(k + " " + t for k, t in rows)
        broke = not any(k == "end" for k, _ in rows) or any(k in ("e", "w") for k, _ in rows)
        if what in ("example", "error"):
            if broke != (what == "error"):
                bad.setdefault(lid, []).append(f"example: {everything[-600:]}\n{code[:300]}")
            continue
        probs = check(ex, code, "\n".join(t for k, t in rows if k == "o"))
        if broke:
            probs.append("trouble:\n" + everything[-600:])
        if "play" in ex and not any(k == "ok" for k, _ in rows):
            probs.append(next((t for k, t in rows if k == "no"), "the check never finished"))
        if what == "solution" and probs:
            bad.setdefault(lid, []).extend(probs)
        if what == "starter" and not probs:
            bad.setdefault(lid, []).append("starter code already passes")
    return [(l["id"], bad.get(l["id"])) for l in lessons]


def verify_on(lang, only, run):
    """Everything in a course's examples and exercises, run by something else (on_phone.py). Gives the exit code."""
    lessons = json.load(open(os.path.join(OUT, lang + ".json"), encoding="utf-8"))["lessons"]
    failures = 0
    for lid, probs in verify_compiled(lang, [l for l in lessons if not only or any(l["id"].startswith(o) for o in only)], run):
        if probs:
            failures += 1
            print(f"  FAIL {lid}: " + "\n    ".join(probs))
    print(f"{lang}: {failures} of {len(lessons)} lessons failed")
    return failures > 0


def attempt(lang, ex, code):
    """What the app's Check button would say about this code."""
    if lang != "luau" or ("check" not in ex and "run" not in ex):
        return check(ex, code, run_solution(lang, code))
    printed, everything, mark = run_luau(in_world(ex.get("world"), with_check(code, ex)), ex.get("run"), 14)
    probs = check(ex, code, printed)
    if mark != "ok":
        probs.append(mark or "the check never finished:\n" + everything[-600:])
    return probs


def verify_lesson(lang, l):
    probs = []
    ex = l.get("exercise")
    if ex:
        probs = attempt(lang, ex, ex["solution"])
        # starter code should not already pass
        if not probs and ex.get("starter") and ("output" in ex or "check" in ex or l["id"].startswith("hunt-")) and not attempt(lang, ex, ex["starter"]):
            probs.append("starter code already passes")
    if lang == "luau":
        for b in l["body"] + (ex["prompt"] if ex else []):
            if b["t"] != "code" or b["lang"] not in ("luau", "luau 3d", "luau play", "luau error"):
                continue
            mode = b["lang"][5:]
            _, out, _ = run_luau(in_world(b.get("world"), b["text"]), None if mode in ("", "error") else mode, 2.5)
            bad = [x for x in out.split("\n") if x.startswith("[error")]
            if bool(bad) != (mode == "error"):
                probs.append(f"example: {bad or 'no error'}\n{b['text'][:200]}")
    return l["id"], probs


PY_CHECK = """

def check(ok, why):
    if not ok:
        print("\\1" + why)
        raise SystemExit
%s
print("\\1ok")
"""
JS_CHECK = """
;(async () => { const check = (ok, why) => { if (!ok) { console.log("\\x01" + why); throw 0; } }; const wait = (ms) => new Promise((r) => setTimeout(r, ms));
%s
;console.log("\\x01ok"); })();"""


def run_scripts(jobs):
    """jobs: (language, code, input, check, shot). The same results as run_compiled, but in one go for each engine."""
    def job(lang, code, typed, test, shot):
        if lang == "python":
            return {"code": code + PY_CHECK % test if test is not None else code, "input": typed or ""}
        if lang == "javascript":
            return {"js": code + JS_CHECK % test if test is not None else code}
        return {"page": code, "check": test, "shot": shot}
    results = [None] * len(jobs)

    def part(command, which):
        if which:
            p = subprocess.run(command, input=json.dumps([job(*jobs[i]) for i in which]), capture_output=True, text=True)
            if p.returncode:
                raise RuntimeError(p.stderr)
            for i, r in zip(which, json.loads(p.stdout)):
                results[i] = r
    python = [i for i, j in enumerate(jobs) if j[0] == "python"]
    tools = os.path.join(ROOT, "tools")
    n = min(4, os.cpu_count())
    work = [([sys.executable, os.path.join(tools, "python_host.py")], python[k::n]) for k in range(n)]
    work.append((["node", os.path.join(tools, "web_host.js")], [i for i, j in enumerate(jobs) if j[0] != "python"]))
    with concurrent.futures.ThreadPoolExecutor() as pool:
        list(pool.map(lambda w: part(*w), work))
    return results


def verify_scripts(course_lang, lessons, shots=None):
    """Python, JavaScript and HTML: every example, solution and starter. An example marked `error` has to end with one."""
    jobs, about = [], []
    for l in lessons:
        ex = l.get("exercise")
        for n, b in enumerate(l["body"] + (ex["prompt"] if ex else [])):
            lang, _, kind = b.get("lang", "").partition(" ")
            if b["t"] == "code" and lang in ("python", "javascript", "html") and kind in ("", "error"):
                about.append((l["id"], "error" if kind else "example", b, None))
                jobs.append((lang, b["text"], b.get("input", "3\n" * 9), None, shots and lang == "html" and f"{shots}/{l['id']}-{n}.png"))
        if ex:
            lang = "html" if ex.get("run") == "page" else course_lang
            jobs.append((lang, ex["solution"], ex.get("input"), ex.get("check"), shots and lang == "html" and f"{shots}/{l['id']}-x.png"))
            about.append((l["id"], "solution", ex, ex["solution"]))
            if ex.get("starter"):
                jobs.append((lang, ex["starter"], ex.get("input"), ex.get("check"), None))
                about.append((l["id"], "starter", ex, ex["starter"]))
    bad = {}
    for (lid, what, ex, code), r in zip(about, run_scripts(jobs)):
        everything = "".join(t + ("" if t.endswith("\n") else "\n") for _, t in r["out"])
        if course_lang == "python":
            everything = "".join(t for _, t in r["out"])
        broke = any(k == 2 for k, _ in r["out"]) or not (r["ok"] or r["mark"])
        if what in ("example", "error"):
            if broke != (what == "error"):
                bad.setdefault(lid, []).append(f"example: {everything[-500:] or 'no error'}\n{ex['text'][:300]}")
            continue
        printed, last = "", None  # like OutputBuffer: another kind of text starts a new line
        for k, t in r["out"]:
            if k != last and printed and not printed.endswith("\n"):
                printed += "\n"
            last = k
            if k in (0, 1):
                printed += t if course_lang == "python" else t + "\n"
        probs = check(ex, code, printed)
        if broke:
            probs.append("stopped with an error:\n" + everything[-500:])
        if "check" in ex and r["mark"] != "ok":
            probs.append(r["mark"] or "the check never finished")
        if what == "solution" and probs:
            bad.setdefault(lid, []).extend(probs)
        if what == "starter" and not probs:
            bad.setdefault(lid, []).append("starter code already passes")
    return [(l["id"], bad.get(l["id"])) for l in lessons]


def main():
    shots = next((a[8:] for a in sys.argv[1:] if a.startswith("--shots=")), None)  # pictures of all the web pages
    only = [a for a in sys.argv[1:] if a[0] not in "-@"]
    langs = [a[1:] for a in sys.argv[1:] if a[0] == "@"]
    verify = "--verify" in sys.argv
    os.makedirs(OUT, exist_ok=True)
    index = []
    failures = 0
    for name in sorted(os.listdir(SRC)):
        if name in ("hunts", "whys", "quizzes", "raylib") or not name.endswith(".txt") and not os.path.isdir(os.path.join(SRC, name)):
            continue
        course = parse_course(os.path.join(SRC, name))
        lang = course["language"]
        if lang in COMPILED and course["runnable"]:
            for l in course["lessons"] + course["hunts"]:
                before = ""
                for b in l["body"] + l.get("exercise", {}).get("prompt", []):
                    if b["t"] == "code" and b["lang"] == lang + " before":
                        before = b["text"]
                    if b["t"] == "code" and b["lang"] in (lang, lang + " error", lang + " warn"):
                        whole = whole_program(lang, b["text"], before)
                        if whole != b["text"]:
                            b["full"] = whole
                l["body"] = [b for b in l["body"] if b.get("lang") != lang + " before"]
        with open(os.path.join(OUT, lang + ".json"), "w", encoding="utf-8") as f:
            json.dump(course, f, ensure_ascii=False, indent=None, separators=(",", ":"))
        index.append({
            "language": lang,
            "name": course["name"],
            "blurb": course.get("blurb", ""),
            "runnable": course["runnable"],
            "order": int(course.get("order", "99")),
            "lessons": len(course["lessons"]),
            "hunts": len(course["hunts"]),
        })
        counts = {lv: sum(1 for l in course["lessons"] if l["level"] == lv) for lv in LEVELS}
        print(f"{lang:12} {len(course['lessons']):3} lessons {counts} placement={len(course['placement'])}")
        if verify and course["runnable"] and (not langs or lang in langs):
            todo = [l for l in course["lessons"] + course["hunts"] if not only or any(l["id"].startswith(o) for o in only)]
            if lang == "gdscript":
                for lid, probs in verify_godot(todo):
                    if probs:
                        failures += 1
                        print(f"  FAIL {lid}: " + "\n    ".join(probs))
                continue
            if lang != "luau":
                played = [l for l in todo if l["id"].startswith(lang + "-ray-")]
                todo = [l for l in todo if l not in played]
                for lid, probs in [*(verify_games(lang, played) if played else []), *(() if not todo else verify_compiled(lang, todo) if lang in COMPILED else verify_scripts(lang, todo, shots))]:
                    if probs:
                        failures += 1
                        print(f"  FAIL {lid}: " + "\n    ".join(probs))
                continue
            with concurrent.futures.ThreadPoolExecutor(3 * os.cpu_count()) as pool:
                for lid, probs in pool.map(lambda l: verify_lesson(lang, l), todo):
                    if probs:
                        failures += 1
                        print(f"  FAIL {lid}: " + "\n    ".join(probs))
    starter = open(os.path.join(SRC, "raylib", "starter.ray"), encoding="utf-8").read()  # what a new game in the playground is
    with open(os.path.join(OUT, "games.json"), "w", encoding="utf-8") as f:
        json.dump({lang: games.program(starter, lang) + "\n" for lang in games.LANGS}, f, indent=1)
    index.sort(key=lambda c: c["order"])
    with open(os.path.join(OUT, "index.json"), "w", encoding="utf-8") as f:
        json.dump(index, f, indent=1)
    if failures:
        print(f"{failures} exercise(s) failed verification")
        sys.exit(1)


if __name__ == "__main__":
    try:
        main()
    except ParseError as e:
        print("error:", e)
        sys.exit(1)
