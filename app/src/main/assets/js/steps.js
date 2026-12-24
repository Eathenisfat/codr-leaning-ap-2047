// Gives a program calls to __s(line, function, variables), one before each statement, for going through it step by step.
// Everything is put in without new lines, so error messages keep the right line numbers.
function addSteps(code) {
  const tree = acorn.parse(code, { ecmaVersion: "latest", sourceType: "script", locations: true, allowHashBang: true });
  const cuts = []; // [place, text], put in from the back
  const put = (at, text) => cuts.push([at, cuts.length, text]);

  const names = (p, out = []) => {
    if (!p) return out;
    if (p.type === "Identifier") out.push(p.name);
    else if (p.type === "ObjectPattern") p.properties.forEach((q) => names(q.value || q.argument, out));
    else if (p.type === "ArrayPattern") p.elements.forEach((q) => names(q, out));
    else if (p.type === "AssignmentPattern") names(p.left, out);
    else if (p.type === "RestElement") names(p.argument, out);
    return out;
  };
  // let, const and class of a block
  const declared = (list) => list.flatMap((s) =>
    s.type === "VariableDeclaration" && s.kind !== "var" ? s.declarations.flatMap((d) => names(d.id)) : []);
  // var goes through blocks, but not into other functions
  const vars = (n, out = []) => {
    if (!n || typeof n !== "object") return out;
    if (Array.isArray(n)) { n.forEach((x) => vars(x, out)); return out; }
    if (/Function|^Class/.test(n.type || "")) return out;
    if (n.type === "VariableDeclaration" && n.kind === "var") n.declarations.forEach((d) => names(d.id, out));
    for (const k in n) if (k !== "loc" && n[k] && typeof n[k] === "object") vars(n[k], out);
    return out;
  };
  const call = (n, ctx) => {
    const seen = [...new Set(ctx.vars)].filter((v) => v !== "arguments");
    return "__s(" + n.loc.start.line + "," + JSON.stringify(ctx.fn) + ",()=>[" + seen.map((v) => "[" + JSON.stringify(v) + ",()=>" + v + "]").join(",") + "])";
  };
  const inside = (ctx, more, fn) => ({ vars: ctx.vars.concat(more), fn: fn === undefined ? ctx.fn : fn });

  function list(body, ctx) {
    ctx = inside(ctx, declared(body));
    let start = true;
    for (const s of body) {
      if (start && s.directive) continue;
      start = false;
      statement(s, ctx);
    }
    return ctx;
  }
  function statement(s, ctx, label) {
    const quiet = ["FunctionDeclaration", "BlockStatement", "EmptyStatement"].includes(s.type);
    const loop = s.type === "WhileStatement" || (s.type === "ForStatement" && s.test);
    if (!quiet && !label && !(loop)) put(s.start, call(s, ctx) + ";");
    walk(s, ctx);
  }
  // the body of an if or a loop, with or without { }
  function body(s, ctx) {
    if (!s) return;
    if (s.type === "BlockStatement") { list(s.body, ctx); return; }
    put(s.start, "{");
    statement(s, ctx);
    put(s.end, "}");
  }
  function func(n, ctx, name) {
    const params = n.params.flatMap((p) => names(p));
    const own = inside(ctx, params, (n.id && n.id.name) || name || "a function");
    n.params.forEach((p) => walk(p, ctx));
    if (n.body.type === "BlockStatement") list(n.body.body, inside(own, vars(n.body)));
    else {
      put(n.body.start, "(" + call(n.body, own) + ",");
      walk(n.body, own);
      put(n.body.end, ")");
    }
  }
  function walk(n, ctx, name) {
    if (!n || typeof n !== "object") return;
    if (Array.isArray(n)) { n.forEach((x) => walk(x, ctx)); return; }
    switch (n.type) {
      case "FunctionDeclaration": case "FunctionExpression": case "ArrowFunctionExpression": return func(n, ctx, name);
      case "BlockStatement": case "StaticBlock": list(n.body, ctx); return;
      case "IfStatement": walk(n.test, ctx); body(n.consequent, ctx); body(n.alternate, ctx); return;
      case "WhileStatement":
        put(n.test.start, "(" + call(n, ctx) + ",("); walk(n.test, ctx); put(n.test.end, "))");
        body(n.body, ctx); return;
      case "DoWhileStatement": body(n.body, ctx); walk(n.test, ctx); return;
      case "ForStatement": {
        const c = n.init && n.init.type === "VariableDeclaration" ? inside(ctx, declared([n.init])) : ctx;
        walk(n.init, c);
        if (n.test) { put(n.test.start, "(" + call(n, c) + ",("); walk(n.test, c); put(n.test.end, "))"); }
        walk(n.update, c); body(n.body, c); return;
      }
      case "ForInStatement": case "ForOfStatement": {
        const c = n.left.type === "VariableDeclaration" ? inside(ctx, declared([n.left])) : ctx;
        walk(n.right, ctx); body(n.body, c); return;
      }
      case "LabeledStatement": statement(n.body, ctx, true); return;
      case "SwitchStatement": {
        walk(n.discriminant, ctx);
        const c = inside(ctx, declared(n.cases.flatMap((x) => x.consequent)));
        for (const x of n.cases) { walk(x.test, c); x.consequent.forEach((s) => statement(s, c)); }
        return;
      }
      case "CatchClause": list(n.body.body, inside(ctx, names(n.param))); return;
      case "VariableDeclarator": walk(n.id, ctx); walk(n.init, ctx, n.id.name); return;
      case "AssignmentExpression": walk(n.left, ctx); walk(n.right, ctx, n.left.name || (n.left.property && n.left.property.name)); return;
      case "MethodDefinition": case "Property": case "PropertyDefinition":
        if (n.computed) walk(n.key, ctx);
        walk(n.value, ctx, n.key && n.key.name); return;
    }
    for (const k in n) if (k !== "loc" && n[k] && typeof n[k] === "object") walk(n[k], ctx);
  }

  const top = { vars: vars(tree.body), fn: "" };
  const all = list(tree.body, top);
  put(code.length, "\n;" + call({ loc: { start: { line: 0 } } }, all) + ";");
  cuts.sort((a, b) => a[0] - b[0] || a[1] - b[1]);
  let out = "", at = 0;
  for (const [place, , text] of cuts) { out += code.slice(at, place) + text; at = place; }
  return out + code.slice(at);
}
