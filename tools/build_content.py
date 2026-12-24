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
    check after 2:     (the same, but started two seconds in: for code that never ends. Can't see locals.)
    require: regex :: message shown when the code does not match
    hint: A hint.

    --- quiz
    (same question format as placement, without the [level])

Usage: build_content.py [--verify] [lesson-id-start ...]
  --verify  also runs every exercise solution and checks it passes.
"""
import concurrent.futures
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
LEVELS = ("beginner", "intermediate", "advanced")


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
        key = s.rstrip(":") if s.endswith(":") and s[:-1] in ("starter", "solution", "output", "contains", "check", "code") else None
        if key:
            i += 1
            while i < len(lines) and not lines[i].strip():
                i += 1
            if i >= len(lines) or not lines[i].strip().startswith("```"):
                raise ParseError(f"{key}: must be followed by a code block")
            _, code, i = take_code(lines, i)
            if key == "check":
                if "--" in code:
                    raise ParseError("no comments in check: it's joined into one line")
                code = " ".join(l.strip() for l in code.split("\n"))
            if key == "code":
                gap = re.compile(r"^([ \t]*)--<[ ]?([^\n]*)\n(.*?)^[ \t]*-->\n?", re.M | re.S)
                if not gap.search(code + "\n"):
                    raise ParseError("code: needs a gap, from --< to -->")
                ex["starter"] = gap.sub(lambda m: (f"{m[1]}-- {m[2]}\n" if m[2] else "") + "\n", code + "\n").rstrip("\n")
                ex["solution"] = gap.sub(lambda m: m[3], code + "\n").rstrip("\n")
            else:
                ex[key] = code
            continue
        if s.startswith("require:"):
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
            if ex["run"] not in ("3d", "play"):
                raise ParseError("run: is 3d or play")
        elif s.startswith("hint:"):
            ex["hint"] = s[5:].strip()
        elif s.startswith("why:"):
            ex["why"] = s[4:].strip()
        else:
            prompt.append(lines[i])
        i += 1
    ex["prompt"] = parse_body(prompt)
    if "solution" not in ex:
        raise ParseError("exercise needs a solution")
    ex.setdefault("starter", "")
    if not ex["require"]:
        del ex["require"]
    if not {"output", "contains", "require", "check"} & set(ex):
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
        for part in re.split(r"^(?=--== )", code, flags=re.M):
            if part.strip():
                out[part.split("\n", 1)[0].strip()] = part.rstrip("\n")
        return out
    if not new.startswith("--== "):
        raise ParseError("builds on: needs scripts under --== lines")
    return "\n".join({**split(base), **split(new)}.values())


def parse_course(path):
    files = [os.path.join(path, f) for f in sorted(os.listdir(path)) if f.endswith(".txt")] if os.path.isdir(path) else [path]
    lines = "\n".join(open(f, encoding="utf-8").read() for f in files).split("\n")
    course = {"lessons": [], "placement": []}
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
            m = re.match(r"lesson\s+([\w-]+)\s*\|\s*(\w+)\s*\|\s*(.+)", header)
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
            if "units" in course:
                lesson["unit"] = len(course["units"]) - 1
            course["lessons"].append(lesson)
        except ParseError as e:
            raise ParseError(f"{os.path.basename(path)} [{header}]: {e}") from None
    ids = [l["id"] for l in course["lessons"]]
    if len(ids) != len(set(ids)):
        raise ParseError(f"{path}: duplicate lesson ids")
    return course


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
    with tempfile.TemporaryDirectory() as d:
        if lang == "luau":
            return run_luau(code, None, 20)[1]
        if lang == "python":
            p = os.path.join(d, "s.py")
            open(p, "w").write(code)
            r = subprocess.run([sys.executable, "-I", p], capture_output=True, text=True, timeout=20, cwd=d)
            return r.stdout + r.stderr
        if lang == "javascript":
            p = os.path.join(d, "s.js")
            open(p, "w").write(code)
            r = subprocess.run(["node", p], capture_output=True, text=True, timeout=20, cwd=d)
            return r.stdout + r.stderr
        if lang == "html":
            return ""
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
        if not probs and ex.get("starter") and ("output" in ex or "check" in ex) and not attempt(lang, ex, ex["starter"]):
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


def main():
    only = [a for a in sys.argv[1:] if not a.startswith("-")]
    verify = "--verify" in sys.argv
    os.makedirs(OUT, exist_ok=True)
    index = []
    failures = 0
    for name in sorted(os.listdir(SRC)):
        if not name.endswith(".txt") and not os.path.isdir(os.path.join(SRC, name)):
            continue
        course = parse_course(os.path.join(SRC, name))
        lang = course["language"]
        with open(os.path.join(OUT, lang + ".json"), "w", encoding="utf-8") as f:
            json.dump(course, f, ensure_ascii=False, indent=None, separators=(",", ":"))
        index.append({
            "language": lang,
            "name": course["name"],
            "blurb": course.get("blurb", ""),
            "runnable": course["runnable"],
            "order": int(course.get("order", "99")),
            "lessons": len(course["lessons"]),
        })
        counts = {lv: sum(1 for l in course["lessons"] if l["level"] == lv) for lv in LEVELS}
        print(f"{lang:12} {len(course['lessons']):3} lessons {counts} placement={len(course['placement'])}")
        if verify and course["runnable"]:
            todo = [l for l in course["lessons"] if not only or any(l["id"].startswith(o) for o in only)]
            with concurrent.futures.ThreadPoolExecutor(3 * os.cpu_count()) as pool:
                for lid, probs in pool.map(lambda l: verify_lesson(lang, l), todo):
                    if probs:
                        failures += 1
                        print(f"  FAIL {lid}: " + "\n    ".join(probs))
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
