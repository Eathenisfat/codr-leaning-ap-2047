#!/usr/bin/env python3
"""Turns content/*.txt course files into app/src/main/assets/courses/*.json.

Course file format (one file per language):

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

    === lesson some-id | beginner | Lesson title
    Paragraphs. `inline code` and **bold** work.

    ```luau
    code block
    ```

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
    output:            (exact output, or use "contains:" for partial)
    ```
    hi
    ```
    require: regex :: message shown when the code does not match
    hint: A hint.

    --- quiz
    (same question format as placement, without the [level])

Usage: build_content.py [--verify]
  --verify  also runs every exercise solution and checks it passes.
"""
import json
import os
import re
import subprocess
import sys
import tempfile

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
        key = s.rstrip(":") if s.endswith(":") and s[:-1] in ("starter", "solution", "output", "contains") else None
        if key:
            i += 1
            while i < len(lines) and not lines[i].strip():
                i += 1
            if i >= len(lines) or not lines[i].strip().startswith("```"):
                raise ParseError(f"{key}: must be followed by a code block")
            _, code, i = take_code(lines, i)
            ex[key] = code
            continue
        if s.startswith("require:"):
            body = s[len("require:"):].strip()
            if "::" not in body:
                raise ParseError("require needs 'regex :: message'")
            rx, msg = body.split("::", 1)
            re.compile(rx.strip())
            ex["require"].append({"re": rx.strip(), "msg": msg.strip()})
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
    if "output" not in ex and "contains" not in ex and "require" not in ex:
        raise ParseError("exercise needs output:, contains: or require:")
    return ex


def parse_course(path):
    with open(path, encoding="utf-8") as f:
        lines = f.read().split("\n")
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
            if "exercise" in parts:
                lesson["exercise"] = parse_exercise(parts["exercise"])
            if "quiz" in parts:
                lesson["quiz"] = parse_questions(parts["quiz"], False)
            if "exercise" not in lesson and "quiz" not in lesson:
                raise ParseError("lesson needs an exercise or a quiz")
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


def run_solution(lang, code):
    with tempfile.TemporaryDirectory() as d:
        if lang == "luau":
            p = os.path.join(d, "s.luau")
            open(p, "w").write(code)
            host = os.environ.get("CODR_LUAU_HOST", "/tmp/codr_luau_host")
            r = subprocess.run([host, os.path.join(ROOT, "app/src/main/assets/luau/shim.luau"), p],
                               capture_output=True, text=True, timeout=20)
            return r.stdout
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


def main():
    verify = "--verify" in sys.argv
    os.makedirs(OUT, exist_ok=True)
    index = []
    failures = 0
    for name in sorted(os.listdir(SRC)):
        if not name.endswith(".txt"):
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
            for l in course["lessons"]:
                ex = l.get("exercise")
                if not ex:
                    continue
                out = run_solution(lang, ex["solution"])
                probs = check(ex, ex["solution"], out)
                # starter code should not already pass (unless it's a fix-the-bug with no output)
                if not probs and ex.get("starter") and "output" in ex:
                    sout = run_solution(lang, ex["starter"])
                    if not check(ex, ex["starter"], sout):
                        probs.append("starter code already passes")
                if probs:
                    failures += 1
                    print(f"  FAIL {l['id']}: " + "\n    ".join(probs))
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
