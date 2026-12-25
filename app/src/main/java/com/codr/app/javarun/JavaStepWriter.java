package com.codr.app.javarun;

import org.eclipse.jdt.internal.compiler.ASTVisitor;
import org.eclipse.jdt.internal.compiler.ast.*;
import org.eclipse.jdt.internal.compiler.impl.Constant;
import org.eclipse.jdt.internal.compiler.lookup.BlockScope;
import org.eclipse.jdt.internal.compiler.lookup.ClassScope;
import org.eclipse.jdt.internal.compiler.lookup.MethodScope;
import org.eclipse.jdt.internal.compiler.lookup.CompilationUnitScope;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Puts a call to JavaSteps in front of every statement of a Java program, on the same line, so that line numbers stay
 * right. A variable that turns out to have no value yet somewhere, or can't be used there, is left out by {@link #drop}.
 */
final class JavaStepWriter extends ASTVisitor {
    private static final String CALL = "com.codr.app.javarun.JavaSteps.";

    /** A piece of text to put in. A step has a list of names; a brace doesn't. */
    private static final class Put {
        int at, order, own;
        String before, after = "";
        List<String> names;
    }

    private static final class Var {
        final String name; final int from; final boolean filled;
        Var(String name, int from, boolean filled) { this.name = name; this.from = from; this.filled = filled; }
    }

    private final String code;
    private final List<Put> puts = new ArrayList<>();
    private int count;
    private final Deque<List<Var>> scopes = new ArrayDeque<>();
    private final Deque<String> where = new ArrayDeque<>();
    private final Map<Object, Boolean> done = new IdentityHashMap<>();

    JavaStepWriter(String code) { this.code = code; where.push(""); }

    // ---- where things are ----

    private int lineOf(int at) {
        int n = 1;
        for (int i = 0; i < at; i++) if (code.charAt(i) == '\n') n++;
        return n;
    }

    private int startOf(Statement s) {
        int at = s instanceof LocalDeclaration ? ((LocalDeclaration) s).declarationSourceStart : s.sourceStart;
        if (!(s instanceof Expression)) return at;
        // the compiler leaves out the ( of ((Dog) a).bark()
        for (int i = at - 1; i >= 0; i--) {
            char c = code.charAt(i);
            if (c == '(') at = i;
            else if (!Character.isWhitespace(c)) break;
        }
        return at;
    }

    /** Just after the ; or } of a statement. */
    private int endOf(Statement s) {
        int at = s.sourceEnd;
        if (at < code.length() && (code.charAt(at) == ';' || code.charAt(at) == '}' && !(s instanceof Expression))) return at + 1;
        int to = code.indexOf(';', at);
        return to < 0 ? at + 1 : to + 1;
    }

    // ---- putting in ----

    private Put put(int at, int own, String before) {
        Put p = new Put();
        p.at = at; p.order = puts.size(); p.own = own; p.before = before;
        puts.add(p);
        return p;
    }

    private int step(int at, int line, String method, String after) {
        int own = ++count;
        Put p = put(at, own, CALL + method + "(" + line + ",\"" + where.peek() + "\",");
        p.after = after;
        p.names = new ArrayList<>();
        List<List<Var>> outside = new ArrayList<>(scopes);
        Collections.reverse(outside);
        for (List<Var> some : outside) for (Var v : some) {
            if (p.names.contains(v.name) || v.from >= at) continue;
            // int a; is shown from where something is done with it
            if (!v.filled && !Pattern.compile("\\b" + v.name + "\\b").matcher(code.substring(v.from, at)).find()) continue;
            p.names.add(v.name);
        }
        return own;
    }

    private void step(Statement s) {
        if (s instanceof Block || s instanceof EmptyStatement || s instanceof TypeDeclaration || s instanceof CaseStatement
                || s instanceof LabeledStatement && ((LabeledStatement) s).statement instanceof Block || s instanceof ExplicitConstructorCall) return;
        // a loop steps at its question, every time round
        if (s instanceof WhileStatement && asks(((WhileStatement) s).condition) || s instanceof ForStatement && asks(((ForStatement) s).condition)) return;
        int at = startOf(s);
        step(at, lineOf(at), "at", ";");
    }

    private static boolean asks(Expression e) { return e != null && (e.constant == null || e.constant == Constant.NotAConstant); }

    /** The question of a loop. */
    private void ask(Expression e, BlockScope scope) {
        if (!asks(e)) return;
        int at = startOf(e), line = lineOf(at), to = e.sourceEnd + 1;
        // startOf goes out to the ( of the loop itself
        at = e.sourceStart;
        String text = code.substring(e.sourceStart, to);
        // == instead of && because the compiler then still knows what's been filled in after the loop
        int own = step(at, line, "yes", text.contains("instanceof") ? "&&(" : "==(");
        e.traverse(this, scope);
        put(to, own, ")");
    }

    private void list(Statement[] all, BlockScope scope) {
        scopes.push(new ArrayList<>());
        body(all, scope);
        scopes.pop();
    }

    private void body(Statement[] all, BlockScope scope) { body(all, scope, false); }

    /** [arrow]: the parts of a switch with ->, where there can be only one statement without { }. */
    private void body(Statement[] all, BlockScope scope, boolean arrow) {
        if (all == null) return;
        Statement before = null;
        for (Statement s : all) {
            if (s instanceof CaseStatement) { before = null; continue; }
            // int a = 1, b = 2; is one line of work
            boolean same = s instanceof LocalDeclaration && before instanceof LocalDeclaration && code.substring(before.sourceEnd, s.sourceStart).indexOf(';') < 0;
            if (!same && !arrow) step(s);
            visitOne(s, scope);
            before = s;
        }
    }

    /** What an if or a loop does, with or without { }. */
    private void inner(Statement s, BlockScope scope) {
        if (s == null) return;
        if (s instanceof Block) { visitOne(s, scope); return; }
        if (s instanceof EmptyStatement) return;
        int own = ++count;
        put(startOf(s), own, "{");
        scopes.push(new ArrayList<>());
        step(s);
        visitOne(s, scope);
        scopes.pop();
        put(last(s), own, "}");
    }

    /** Where a statement ends, also when it ends with one that has no { }. */
    private int last(Statement s) {
        if (s instanceof IfStatement) return last(((IfStatement) s).elseStatement != null ? ((IfStatement) s).elseStatement : ((IfStatement) s).thenStatement);
        if (s instanceof WhileStatement) return last(((WhileStatement) s).action);
        if (s instanceof ForStatement) return last(((ForStatement) s).action);
        if (s instanceof ForeachStatement) return last(((ForeachStatement) s).action);
        if (s instanceof LabeledStatement) return last(((LabeledStatement) s).statement);
        return endOf(s);
    }

    private void add(LocalDeclaration v, boolean filled) {
        String n = new String(v.name);
        if (!n.equals("_") && !n.isEmpty()) scopes.peek().add(new Var(n, v.sourceEnd + 1, filled));
    }

    private void visitOne(Statement s, BlockScope scope) {
        if (s == null || done.put(s, true) != null) return;
        if (s instanceof LocalDeclaration) {
            LocalDeclaration v = (LocalDeclaration) s;
            if (v.initialization != null) v.initialization.traverse(this, scope);
            add(v, v.initialization != null);
        } else if (s instanceof Block) {
            list(((Block) s).statements, scope);
        } else if (s instanceof IfStatement) {
            IfStatement i = (IfStatement) s;
            i.condition.traverse(this, scope);
            inner(i.thenStatement, scope);
            inner(i.elseStatement, scope);
        } else if (s instanceof WhileStatement) {
            ask(((WhileStatement) s).condition, scope);
            inner(((WhileStatement) s).action, scope);
        } else if (s instanceof DoStatement) {
            inner(((DoStatement) s).action, scope);
            ask(((DoStatement) s).condition, scope);
        } else if (s instanceof ForStatement) {
            ForStatement f = (ForStatement) s;
            scopes.push(new ArrayList<>());
            if (f.initializations != null) for (Statement x : f.initializations) visitOne(x, scope);
            if (f.condition != null) ask(f.condition, scope);
            inner(f.action, scope);
            scopes.pop();
        } else if (s instanceof ForeachStatement) {
            ForeachStatement f = (ForeachStatement) s;
            f.collection.traverse(this, scope);
            scopes.push(new ArrayList<>());
            add(f.elementVariable, true);
            inner(f.action, scope);
            scopes.pop();
        } else if (s instanceof LabeledStatement) {
            visitOne(((LabeledStatement) s).statement, scope);
        } else if (s instanceof SynchronizedStatement) {
            visitOne(((SynchronizedStatement) s).block, scope);
        } else if (s instanceof TryStatement) {
            TryStatement t = (TryStatement) s;
            scopes.push(new ArrayList<>());
            for (Statement r : t.resources) if (r instanceof LocalDeclaration) visitOne(r, scope);
            visitOne(t.tryBlock, scope);
            scopes.pop();
            if (t.catchBlocks != null) for (int i = 0; i < t.catchBlocks.length; i++) {
                scopes.push(new ArrayList<>());
                add(t.catchArguments[i], true);
                visitOne(t.catchBlocks[i], scope);
                scopes.pop();
            }
            visitOne(t.finallyBlock, scope);
        } else if (s instanceof SwitchStatement) { // and the switch that gives a value
            ((SwitchStatement) s).expression.traverse(this, scope);
            scopes.push(new ArrayList<>());
            body(((SwitchStatement) s).statements, scope, (((SwitchStatement) s).switchBits & SwitchStatement.LabeledRules) != 0);
            scopes.pop();
        } else if (s instanceof ReturnStatement) {
            if (((ReturnStatement) s).expression != null) ((ReturnStatement) s).expression.traverse(this, scope);
        } else if (s instanceof YieldStatement) {
            if (((YieldStatement) s).expression != null) ((YieldStatement) s).expression.traverse(this, scope);
        } else {
            done.remove(s);
            s.traverse(this, scope); // finds the lambdas and classes in it
        }
    }

    // ---- places where a list of statements begins ----

    @Override public boolean visit(SwitchExpression s, BlockScope scope) { visitOne(s, scope); return false; }

    @Override public boolean visit(LambdaExpression l, BlockScope scope) {
        if (done.put(l, true) != null || !(l.body instanceof Block)) return !(l.body instanceof Block) && l.body instanceof Expression;
        where.push("a lambda");
        scopes.push(new ArrayList<>());
        if (l.arguments != null) for (Argument a : l.arguments) add(a, true);
        visitOne(l.body, scope);
        scopes.pop();
        where.pop();
        return false;
    }

    private void method(AbstractMethodDeclaration m, String name) {
        if (m.statements == null || done.put(m, true) != null) return;
        where.push(name);
        // a method can't see the variables around its class, except those of an anonymous one, which has more of its own to show
        List<List<Var>> outside = new ArrayList<>(scopes);
        scopes.clear();
        scopes.push(new ArrayList<>());
        if (!m.isStatic() && !name.isEmpty()) scopes.peek().add(new Var("this", 0, true));
        if (m.arguments != null) for (Argument a : m.arguments) if (!name.isEmpty()) add(a, true);
        body(m.statements, m.scope);
        if (name.isEmpty()) step(m.bodyEnd, 0, "at", ";");
        scopes.clear();
        scopes.addAll(outside);
        where.pop();
    }

    @Override public boolean visit(MethodDeclaration m, ClassScope scope) {
        String n = new String(m.selector);
        method(m, n.equals("main") ? "" : n);
        return false;
    }
    @Override public boolean visit(ConstructorDeclaration m, ClassScope scope) {
        if (!m.isDefaultConstructor()) method(m, "new " + new String(m.selector));
        return false;
    }
    @Override public boolean visit(Initializer i, MethodScope scope) {
        if (i.block != null) visitOne(i.block, scope);
        return false;
    }
    @Override public boolean visit(LocalDeclaration v, BlockScope scope) { return true; }

    void read(CompilationUnitDeclaration unit) {
        scopes.push(new ArrayList<>());
        if (unit.types != null) for (TypeDeclaration t : unit.types) t.traverse(this, unit.scope);
        scopes.pop();
    }

    // ---- the program with everything put in ----

    /** Which stretch of the new text is which piece; name is -1 for the piece itself. */
    private static final class Span {
        final int from, to, name; final Put put;
        Span(int from, int to, int name, Put put) { this.from = from; this.to = to; this.name = name; this.put = put; }
    }
    private List<Span> spans = new ArrayList<>();

    String write() {
        spans = new ArrayList<>();
        List<Put> sorted = new ArrayList<>(puts);
        sorted.sort((a, b) -> a.at != b.at ? Integer.compare(a.at, b.at) : Integer.compare(a.order, b.order));
        StringBuilder made = new StringBuilder();
        int at = 0;
        for (Put p : sorted) {
            made.append(code, at, p.at);
            at = p.at;
            int from = made.length();
            made.append(p.before);
            if (p.names != null) {
                made.append('"').append(String.join(",", p.names)).append("\",new Object[]{");
                for (int i = 0; i < p.names.size(); i++) {
                    if (i > 0) made.append(',');
                    int a = made.length();
                    made.append(p.names.get(i));
                    spans.add(new Span(a, made.length(), i, p));
                }
                made.append("})").append(p.after);
            }
            spans.add(new Span(from, made.length(), -1, p));
        }
        return made.append(code, at, code.length()).toString();
    }

    /** Leaves out what the compiler didn't like. False when none of it was put in here. */
    boolean drop(List<int[]> errors, Set<String> changing) {
        Set<Put> gone = new HashSet<>();
        Map<Put, Set<String>> names = new IdentityHashMap<>();
        for (int[] e : errors) {
            Span hit = null;
            // the smallest piece that holds the whole mistake, or else any that touches it
            for (Span s : spans) {
                boolean holds = s.from <= e[0] && s.to >= e[1];
                if (holds ? hit == null || s.name >= 0 : hit == null && s.name < 0 && s.from < e[1] && s.to > e[0]) hit = s;
            }
            if (hit == null) continue;
            if (hit.name < 0) gone.add(hit.put);
            else names.computeIfAbsent(hit.put, k -> new HashSet<>()).add(hit.put.names.get(hit.name));
        }
        // the compiler can point at the loop that changes a variable, and not at the lambda that uses it
        boolean found = false;
        for (Put p : puts) if (p.names != null && p.before.contains("\"a lambda\"")) found |= p.names.removeAll(changing);
        if (gone.isEmpty() && names.isEmpty()) return found;
        for (Map.Entry<Put, Set<String>> n : names.entrySet()) n.getKey().names.removeAll(n.getValue());
        Set<Integer> owns = new HashSet<>();
        for (Put p : gone) owns.add(p.own);
        puts.removeIf(p -> owns.contains(p.own));
        return true;
    }
}
