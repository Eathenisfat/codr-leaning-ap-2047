// Puts a call to codr::at (steps.hpp) in front of every statement of a C++ program, for going through it step by step.
// Works from Clang's own syntax tree. Everything goes on the line it's about, so line numbers stay right.
const enc = new TextEncoder(), dec = new TextDecoder();

export class StepWriter {
  /** [tree] is what -ast-dump=json printed for [code]. */
  constructor(code, tree) {
    this.bytes = enc.encode(code);
    // one character for each byte, because Clang counts in bytes
    this.text = Array.from(this.bytes, (b) => String.fromCharCode(b)).join("");
    this.puts = [];
    this.own = 0;
    this.done = new Set();
    this.scopes = [[]];
    this.where = "";
    this.classes = new Set();
    this.files(tree, { f: "" });
    this.decls(tree.inner, "outside");
  }

  /** The tree names a file only where it changes. */
  files(n, now) {
    if (!n || typeof n !== "object") return;
    if (typeof n.offset === "number") { if (n.file) now.f = n.file; n.f = now.f; return; }
    for (const k in n) this.files(n[k], now);
  }

  // ---- places ----

  at(loc) {
    if (!loc) return -1;
    const l = loc.expansionLoc ?? loc;
    return typeof l.offset === "number" && l.f === "main.cpp" ? l.offset : -1;
  }
  start(n) { return this.at(n.range?.begin); }
  after(n) { const l = n.range?.end; return this.at(l) + ((l?.expansionLoc ?? l)?.tokLen ?? 0); }
  line(at) { let n = 1; for (let i = this.text.indexOf("\n"); i >= 0 && i < at; i = this.text.indexOf("\n", i + 1)) n++; return n; }

  /** Goes past spaces and comments. */
  skip(at) {
    for (;;) {
      const m = /^(\s+|\/\/[^\n]*|\/\*[\s\S]*?\*\/)/.exec(this.text.slice(at, at + 2000));
      if (!m) return at;
      at += m[0].length;
    }
  }

  /** Just after the ; or } a statement ends with, or -1. */
  end(s) {
    const i = s.inner ?? [];
    if (["IfStmt", "WhileStmt", "ForStmt", "CXXForRangeStmt", "LabelStmt", "CaseStmt", "DefaultStmt", "AttributedStmt"].includes(s.kind)) return i.length ? this.end(i[i.length - 1]) : -1;
    const to = this.after(s);
    if (["CompoundStmt", "SwitchStmt", "CXXTryStmt", "NullStmt"].includes(s.kind) || this.text[to - 1] === ";") return to;
    const next = this.skip(to);
    return this.text[next] === ";" ? next + 1 : -1;
  }

  // ---- putting in ----

  put(at, own, before, names = null, after = "") { this.puts.push({ at, own, before, names, after }); }

  /** [names, how to write it] of everything that can be shown at [at]. */
  seen(at) {
    const out = new Map();
    for (const some of this.scopes) for (const v of some) {
      if (v.from >= at) continue;
      // int a; has nothing sensible in it until something is done with it
      if (!v.filled && !new RegExp("\\b" + v.name + "\\b").test(this.text.slice(v.from, at))) continue;
      out.delete(v.name);
      out.set(v.name, v.write ?? v.name);
    }
    return [...out];
  }

  call(at, line, how, after) {
    this.put(at, ++this.own, ` ::codr::${how}(${line},${JSON.stringify(this.where)},"`, this.seen(at), after);
    return this.own;
  }

  step(s) {
    if (["CompoundStmt", "NullStmt", "CaseStmt", "DefaultStmt", "LabelStmt"].includes(s.kind)) return;
    if (this.asks(s)) return; // steps at its question, every time round
    const at = this.start(s);
    if (at >= 0) this.call(at, this.line(at), "at", ";");
  }

  /** The question of a loop, when it has a plain one. */
  asks(s) {
    const i = s.inner ?? [];
    const e = s.kind === "WhileStmt" && !s.hasVar ? i[0] : s.kind === "DoStmt" ? i[1] : s.kind === "ForStmt" && !i[1]?.kind ? i[2] : null;
    if (!e?.kind) return null;
    if (/^(CXXBoolLiteralExpr|IntegerLiteral)$/.test(e.kind) || e.kind === "ImplicitCastExpr" && e.inner?.[0]?.kind === "IntegerLiteral") return null;
    return this.start(e) >= 0 ? e : null;
  }

  ask(s) {
    const e = this.asks(s);
    if (!e) return;
    const own = this.call(this.start(e), this.line(this.start(e)), "yes", "&&(");
    this.lambdas(e);
    this.put(this.after(e), own, ")");
  }

  // ---- going through ----

  scope(what) { this.scopes.push([]); what(); this.scopes.pop(); }

  add(v, filled = true) {
    if (v.name && !v.isImplicit && this.at(v.loc) >= 0) this.scopes.at(-1).push({ name: v.name, from: this.at(v.loc), filled });
  }

  /** What an if or a loop does, with or without { }. */
  inner(s) {
    if (!s?.kind || s.kind === "NullStmt") return;
    if (s.kind === "CompoundStmt") return this.visit(s);
    const from = this.start(s), to = this.end(s);
    if (from < 0 || to < 0) return;
    const own = ++this.own;
    this.put(from, own, "{");
    this.scope(() => { this.step(s); this.visit(s); });
    this.put(to, own, "}");
  }

  visit(s) {
    if (!s?.kind) return;
    // inside a macro there's no place to put anything
    if (s.range?.begin?.expansionLoc && !s.range.begin.expansionLoc.isMacroArgExpansion && s.kind !== "CompoundStmt" && /Stmt$/.test(s.kind) && s.kind !== "DeclStmt" && s.kind !== "ReturnStmt") return;
    const i = s.inner ?? [];
    switch (s.kind) {
      case "CompoundStmt":
        return this.scope(() => { for (const x of i) { this.step(x); this.visit(x); } });
      case "DeclStmt":
        for (const d of i) this.local(d);
        return;
      case "IfStmt": return this.scope(() => {
        const rest = [...i];
        const no = s.hasElse ? rest.pop() : null, yes = rest.pop();
        for (const x of rest) this.visit(x);
        this.inner(yes);
        this.inner(no);
      });
      case "WhileStmt": return this.scope(() => {
        if (s.hasVar) this.visit(i[0]);
        this.ask(s);
        this.inner(i.at(-1));
      });
      case "DoStmt": this.inner(i[0]); return this.ask(s);
      case "ForStmt": return this.scope(() => {
        this.visit(i[0]);
        this.visit(i[1]);
        this.ask(s);
        this.inner(i.at(-1));
      });
      case "CXXForRangeStmt": return this.scope(() => {
        this.visit(i[0]);
        this.lambdas(i[1]);
        for (const d of i.at(-2)?.inner ?? []) { this.add(d); for (const b of d.inner ?? []) if (b.kind === "BindingDecl") this.add(b); }
        this.inner(i.at(-1));
      });
      case "SwitchStmt": return this.scope(() => {
        for (const x of i.slice(0, -1)) this.visit(x);
        this.visit(i.at(-1));
      });
      case "CaseStmt": case "DefaultStmt": case "LabelStmt": {
        const x = i.at(-1);
        if (!x || s.kind === "CaseStmt" && i.length < 2) return;
        this.step(x);
        return this.visit(x);
      }
      case "CXXTryStmt": for (const x of i) this.visit(x); return;
      case "CXXCatchStmt": return this.scope(() => { if (i[0]?.kind === "VarDecl") this.add(i[0]); this.visit(i.at(-1)); });
      default: this.lambdas(s);
    }
  }

  local(d) {
    if (d.kind === "VarDecl" || d.kind === "DecompositionDecl") {
      this.lambdas(d);
      const type = d.type?.desugaredQualType ?? d.type?.qualType ?? "";
      this.add(d, !!d.init || !/^[\w ]*(\*|\b(int|char|bool|float|double|long|short)\b)[ \w]*(\[\d+\])*$/.test(type));
      for (const b of d.inner ?? []) if (b.kind === "BindingDecl") this.add(b);
    } else this.decl(d, "function");
  }

  /** Finds the lambdas in an expression. */
  lambdas(n) {
    if (!n || typeof n !== "object") return;
    if (n.kind === "LambdaExpr") return this.lambda(n);
    if (n.kind === "CompoundStmt") return;
    for (const x of n.inner ?? []) this.lambdas(x);
  }

  lambda(n) {
    const from = this.start(n);
    const body = n.inner?.findLast((x) => x.kind === "CompoundStmt");
    if (from < 0 || !body || this.done.has(from)) return;
    this.done.add(from);
    const find = (x) => x.kind === "CXXMethodDecl" && x.name === "operator()" ? x : (x.inner ?? []).map(find).find(Boolean);
    const method = find(n.inner[0]);
    const list = this.text.slice(from + 1, this.close(from));
    const inside = this.text.slice(this.start(body), this.after(body));
    const has = (name, where) => new RegExp("\\b" + name + "\\b").test(where);
    const all = /^\s*[&=]\s*(,|$)/.test(list);
    // only what the lambda already has: anything more would change what it takes along
    const kept = this.seen(from).filter(([name]) => name !== "this" && (has(name, list) || all && has(name, inside)));
    const outside = [this.scopes, this.where];
    this.scopes = [kept.map(([name]) => ({ name, from: -1, filled: true }))];
    for (const m of list.matchAll(/(?:^|,)\s*&?\s*(\w+)\s*=/g)) this.scopes[0].push({ name: m[1], from: -1, filled: true });
    this.where = "a lambda";
    if (!method?.immediate) this.scope(() => { for (const p of method?.inner ?? []) if (p.kind === "ParmVarDecl") this.add(p); this.visit(body); });
    [this.scopes, this.where] = outside;
  }

  close(at) {
    let deep = 0;
    for (let i = at; i < this.text.length; i++) {
      if ("[({".includes(this.text[i])) deep++;
      else if ("])}".includes(this.text[i]) && --deep === 0) return i;
    }
    return this.text.length;
  }

  decls(list, place) { for (const d of list ?? []) this.decl(d, place); }

  /** [place]: outside, class or function. */
  decl(d, place) {
    if (d.isImplicit) return;
    switch (d.kind) {
      case "NamespaceDecl": case "LinkageSpecDecl": return this.decls(d.inner, "outside");
      case "ClassTemplateDecl": // after the template itself come the versions Clang made from it
        return this.decls([d.inner?.find((x) => x.kind === "CXXRecordDecl")].filter(Boolean), place);
      case "FunctionTemplateDecl":
        return this.decls([d.inner?.find((x) => /^(Function|CXXMethod|CXXConstructor|CXXConversion)Decl$/.test(x.kind))].filter(Boolean), place);
      case "FriendDecl": return this.decls(d.inner, place);
      case "CXXRecordDecl": case "ClassTemplateSpecializationDecl": case "ClassTemplatePartialSpecializationDecl": return this.type(d, place);
      case "EnumDecl": return this.names(d, place);
      case "VarDecl": return this.lambdas(d);
      case "FunctionDecl": case "CXXMethodDecl": case "CXXConstructorDecl": case "CXXDestructorDecl": case "CXXConversionDecl": return this.body(d);
    }
  }

  body(d) {
    const body = d.inner?.find((x) => x.kind === "CompoundStmt");
    const at = body ? this.start(body) : -1;
    if (at < 0 || this.text[at] !== "{" || d.explicitlyDefaulted || d.immediate || this.done.has(at)) return;
    this.done.add(at);
    const outside = [this.scopes, this.where];
    const main = d.kind === "FunctionDecl" && d.name === "main";
    this.where = main ? "" : d.kind === "CXXConstructorDecl" ? "new " + d.name.replace(/<.*/, "") : d.name;
    this.scopes = [[]];
    const itself = d.inner.some((x) => x.kind === "ParmVarDecl" && /^\s*this\b/.test(this.text.slice(this.start(x))));
    if (d.kind !== "FunctionDecl" && d.storageClass !== "static" && !itself) this.scopes[0].push({ name: "this", write: "*this", from: -1, filled: true });
    for (const p of d.inner) if (p.kind === "ParmVarDecl" && !main) this.add(p);
    if (main) {
      const i = body.inner ?? [];
      this.scopes.push([]);
      for (const x of i) { this.step(x); this.visit(x); }
      if (i.at(-1)?.kind !== "ReturnStmt") this.call(this.after(body) - 1, 0, "at", ";");
    } else this.visit(body);
    [this.scopes, this.where] = outside;
  }

  /** Gives a class a function that tells what's in it, private things too. */
  type(d, place) {
    if (!d.completeDefinition) return;
    const at = this.after(d) - 1;
    if (at < 0 || this.text[at] !== "}" || this.done.has(at)) return;
    this.done.add(at);
    this.decls(d.inner, place === "function" ? "function" : "class");
    if (d.tagUsed === "union" || !d.name) return;
    this.classes.add(d.name);
    const own = ++this.own;
    this.put(at, own, " public: void codr_fields(std::string& codr_s, int codr_d) const {");
    for (const b of d.bases ?? []) {
      const name = b.type.qualType.replace(/<.*/, "").split("::").pop();
      if (this.classes.has(name)) this.put(at, ++this.own, `this->${b.type.qualType}::codr_fields(codr_s, codr_d);`);
    }
    for (const f of d.inner ?? []) if (f.kind === "FieldDecl" && f.name) this.put(at, ++this.own, `::codr::field(codr_s,"${f.name}",this->${f.name},codr_d);`);
    this.put(at, own, "}");
  }

  /** So that an enum shows as Red and not as 0. */
  names(d, place) {
    if (place === "function" || !d.name) return;
    const at = this.after(d), to = this.text.indexOf(";", at) + 1;
    if (at < 1 || !to || this.done.has(at) || this.text[at - 1] !== "}") return;
    this.done.add(at);
    const all = (d.inner ?? []).filter((x) => x.kind === "EnumConstantDecl").map((x) => `if (v == ${d.name}::${x.name}) return "${x.name}"; `).join("");
    this.put(to, ++this.own, ` ${place === "class" ? "friend" : "inline"} constexpr const char* codr_name(${d.name} v) { ${all}return nullptr; }`);
  }

  // ---- the program with everything in it ----

  write() {
    let at = 0, made = "";
    this.spans = [];
    const sorted = this.puts.map((p, i) => [p, i]).sort((a, b) => a[0].at - b[0].at || a[1] - b[1]);
    for (const [p] of sorted) {
      made += this.text.slice(at, p.at);
      at = p.at;
      const from = made.length;
      made += p.before;
      if (p.names) {
        made += p.names.map((v) => v[0]).join(",") + '"';
        for (const v of p.names) {
          made += ",";
          this.spans.push({ from: made.length, to: made.length + v[1].length, put: p, name: v[0] });
          made += v[1];
        }
        made += ")" + p.after;
      }
      this.spans.push({ from, to: made.length, put: p });
    }
    this.made = made + this.text.slice(at);
    return dec.decode(Uint8Array.from(this.made, (c) => c.charCodeAt(0)));
  }

  /** Leaves out what the compiler didn't like, going by what it [said]. False when nothing of that was put in here. */
  drop(said) {
    const starts = [0];
    for (let i = this.made.indexOf("\n"); i >= 0; i = this.made.indexOf("\n", i + 1)) starts.push(i + 1);
    const gone = new Set();
    let found = false;
    // a mistake inside steps.hpp is followed by a note about where that was asked for
    for (const block of said.split(/^(?=\S+:\d+:\d+: (?:fatal )?error:)/m)) {
      const places = [...block.matchAll(/^main\.cpp:(\d+):(\d+): (error|note)/gm)];
      if (!/ error:/.test(block)) continue;
      const hits = places.map((m) => {
        const at = starts[m[1] - 1] + +m[2] - 1;
        return this.spans.filter((s) => s.from <= at && at < s.to).sort((a, b) => a.to - a.from - (b.to - b.from))[0];
      }).filter(Boolean);
      const hit = hits.find((h) => h.name) ?? hits[0];
      if (!hit) continue;
      found = true;
      if (hit.name) hit.put.names = hit.put.names.filter((v) => v[0] !== hit.name);
      else gone.add(hit.put.own);
    }
    this.puts = this.puts.filter((p) => !gone.has(p.own));
    return found;
  }
}
