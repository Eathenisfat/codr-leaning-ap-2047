// Going through a C# program step by step. A call to Steps.At is put in front of every statement, on the same line, so that
// line numbers in messages stay right. Roslyn knows which variables have a value there.
using System.Collections;
using System.Globalization;
using System.Reflection;
using System.Text;
using System.Text.RegularExpressions;
using Microsoft.CodeAnalysis;
using Microsoft.CodeAnalysis.CSharp;
using Microsoft.CodeAnalysis.CSharp.Syntax;

namespace Codr;

sealed class StepWriter(SemanticModel model) : CSharpSyntaxWalker
{
    /// <summary>Text to put in: where, and in which order when there's more at one place. Cut is how much it replaces, Own the step it belongs to.</summary>
    public record struct Put(int At, int Order, string Text, int Cut, int Own);

    public readonly List<Put> Puts = [];
    int own, count;

    void Add(int at, string text, int cut = 0) => Puts.Add(new Put(at, Puts.Count, text, cut, own));

    static string Quote(string s) => SymbolDisplay.FormatLiteral(s, true);

    /// <summary>The method, lambda or property around a place, or "" in the main program.</summary>
    static string Where(SyntaxNode n)
    {
        foreach (var a in n.Ancestors())
            switch (a)
            {
                case AnonymousFunctionExpressionSyntax: return "a lambda";
                case LocalFunctionStatementSyntax f: return f.Identifier.Text;
                case MethodDeclarationSyntax m: return m.Identifier.Text == "Main" ? "" : m.Identifier.Text;
                case ConstructorDeclarationSyntax c: return "new " + c.Identifier.Text;
                case OperatorDeclarationSyntax o: return "operator " + o.OperatorToken.Text;
                case AccessorDeclarationSyntax { Parent.Parent: PropertyDeclarationSyntax p } x: return x.Keyword.Text + " " + p.Identifier.Text;
                case IndexerDeclarationSyntax: return "this[]";
            }
        return "";
    }

    static bool Usable(ISymbol v, SyntaxNode at)
    {
        ITypeSymbol? t = v is ILocalSymbol l ? l.Type : (v as IParameterSymbol)?.Type;
        if (t is null or IErrorTypeSymbol or IPointerTypeSymbol or IFunctionPointerTypeSymbol || t.IsRefLikeType) return false;
        if (v is IParameterSymbol { IsThis: true }) return true;
        if (v.DeclaringSyntaxReferences.Length == 0) return false; // the args a small program doesn't write down
        // a static function can't reach what's outside it, and a parameter of the class itself is shown with `this`
        foreach (var a in at.Ancestors())
        {
            if (v.ContainingSymbol.DeclaringSyntaxReferences.Any(r => r.GetSyntax() == a)) return a is not TypeDeclarationSyntax;
            if (a is LocalFunctionStatementSyntax f && f.Modifiers.Any(SyntaxKind.StaticKeyword)) return false;
            if (a is AnonymousFunctionExpressionSyntax g && g.Modifiers.Any(SyntaxKind.StaticKeyword)) return false;
            if (a is TypeDeclarationSyntax) return false;
        }
        return true;
    }

    string Call(SyntaxNode n, string method = "At", bool end = false)
    {
        own = ++count;
        IEnumerable<ISymbol> known = [];
        try
        {
            var flow = n is StatementSyntax s ? model.AnalyzeDataFlow(s) : model.AnalyzeDataFlow((ExpressionSyntax)n);
            if (flow is { Succeeded: true }) known = end ? flow.DefinitelyAssignedOnExit : flow.DefinitelyAssignedOnEntry;
            // on an expression, Roslyn also names what the expression itself fills in; for those it's the loop that knows
            if (n is ExpressionSyntax && flow is { Succeeded: true })
            {
                var before = n.Parent is StatementSyntax loop and not DoStatementSyntax ? model.AnalyzeDataFlow(loop)?.DefinitelyAssignedOnEntry ?? [] : [];
                var made = n.Parent is ForStatementSyntax { Declaration.Variables: var some } ? some.Where(v => v.Initializer != null).Select(v => model.GetDeclaredSymbol(v)) : [];
                known = known.Where(v => !flow.WrittenInside.Contains(v, SymbolEqualityComparer.Default) ||
                    before.Contains(v, SymbolEqualityComparer.Default) && v.DeclaringSyntaxReferences.FirstOrDefault()?.GetSyntax() is not VariableDeclaratorSyntax { Initializer: null } || made.Contains(v, SymbolEqualityComparer.Default));
            }
        }
        catch (ArgumentException) { }
        int spot = end ? n.Span.End : n.SpanStart;
        var seen = known.Where(v => Usable(v, n) && !(v is ILocalSymbol { IsConst: true } c && c.Locations[0].SourceSpan.Start >= n.SpanStart && !end) && (v is IParameterSymbol { IsThis: true } || model.LookupSymbols(spot, name: v.Name).Contains(v, SymbolEqualityComparer.Default)))
            .OrderBy(v => v.Locations.FirstOrDefault() is { IsInSource: true } l && v is not IParameterSymbol { IsThis: true } ? l.SourceSpan.Start : -1).ToList();
        string Name(ISymbol v) => v is IParameterSymbol { IsThis: true } ? "this" : v.Name;
        int line = end ? 0 : n.GetLocation().GetLineSpan().StartLinePosition.Line + 1;
        string Code(ISymbol v) => Name(v) is var x && x != "this" && SyntaxFacts.GetKeywordKind(x) != SyntaxKind.None ? "@" + x : x;
        return $"global::Codr.Steps.{method}({line},{Quote(Where(n))},{Quote(string.Join(",", seen.Select(Name)))},[{string.Join(",", seen.Select(Code))}])";
    }

    void Step(StatementSyntax s)
    {
        if (s is BlockSyntax or EmptyStatementSyntax or LocalFunctionStatementSyntax or LabeledStatementSyntax) return;
        // a loop steps at its question, every time round
        if (s is WhileStatementSyntax w && Asks(w.Condition) || s is ForStatementSyntax { Condition: { } c } && Asks(c)) return;
        Add(s.SpanStart, Call(s) + ";");
    }

    bool Asks(ExpressionSyntax e) => !model.GetConstantValue(e).HasValue;

    void Ask(ExpressionSyntax? e)
    {
        if (e == null || !Asks(e)) return;
        // "is var _" always fits, so the compiler knows that it goes on to the learner's own question
        Add(e.SpanStart, Call(e, "Ask") + " is var _&&(");
        int me = own;
        Visit(e);
        own = me;
        Add(e.Span.End, ")");
    }

    /// <summary>What an if or a loop does, with or without { }.</summary>
    void Body(StatementSyntax? s)
    {
        if (s == null) return;
        if (s is BlockSyntax) { Visit(s); return; }
        int me = own = ++count;
        Add(s.SpanStart, "{");
        Step(s);
        Visit(s);
        own = me;
        Add(s.Span.End, "}");
    }

    public override void VisitBlock(BlockSyntax node)
    {
        foreach (var s in node.Statements) { Step(s); Visit(s); }
    }
    public override void VisitSwitchSection(SwitchSectionSyntax node)
    {
        foreach (var s in node.Statements) { Step(s); Visit(s); }
    }
    public override void VisitLabeledStatement(LabeledStatementSyntax node) { Step(node.Statement); Visit(node.Statement); }
    public override void VisitIfStatement(IfStatementSyntax node) { Visit(node.Condition); Body(node.Statement); Body(node.Else?.Statement); }
    public override void VisitWhileStatement(WhileStatementSyntax node)
    {
        if (Asks(node.Condition)) Ask(node.Condition);
        Body(node.Statement);
    }
    public override void VisitDoStatement(DoStatementSyntax node) { Body(node.Statement); Ask(node.Condition); }
    public override void VisitForStatement(ForStatementSyntax node)
    {
        Visit(node.Declaration);
        Ask(node.Condition);
        Body(node.Statement);
    }
    public override void VisitForEachStatement(ForEachStatementSyntax node) { Visit(node.Expression); Body(node.Statement); }
    public override void VisitForEachVariableStatement(ForEachVariableStatementSyntax node) { Visit(node.Expression); Body(node.Statement); }
    public override void VisitUsingStatement(UsingStatementSyntax node) => Body(node.Statement);
    public override void VisitLockStatement(LockStatementSyntax node) => Body(node.Statement);
    public override void VisitFixedStatement(FixedStatementSyntax node) => Body(node.Statement);
    public override void VisitAttributeList(AttributeListSyntax node) { }

    /// <summary>The => of a method becomes { step; return ...; }.</summary>
    void Arrow(ArrowExpressionClauseSyntax? arrow, SyntaxToken end, bool returns)
    {
        if (arrow == null || arrow.Expression is ThrowExpressionSyntax or RefExpressionSyntax) return;
        Add(arrow.ArrowToken.SpanStart, "{" + Call(arrow.Expression) + (returns ? ";return " : ";"), arrow.ArrowToken.Span.Length);
        int me = own;
        Visit(arrow.Expression);
        own = me;
        Add(end.SpanStart, ";}", 1);
    }
    static bool Returns(IMethodSymbol? m) => m != null && !m.ReturnsVoid && !(m.IsAsync && m.ReturnType is INamedTypeSymbol { TypeArguments.Length: 0 });

    public override void VisitMethodDeclaration(MethodDeclarationSyntax node)
    {
        if (node.Body is { } b) { Visit(b); if (node.Identifier.Text == "Main") End(b.Statements.LastOrDefault()); }
        else Arrow(node.ExpressionBody, node.SemicolonToken, Returns(model.GetDeclaredSymbol(node)));
    }
    public override void VisitLocalFunctionStatement(LocalFunctionStatementSyntax node)
    {
        if (node.Body is { } b) Visit(b);
        else Arrow(node.ExpressionBody, node.SemicolonToken, Returns(model.GetDeclaredSymbol(node) as IMethodSymbol));
    }
    public override void VisitOperatorDeclaration(OperatorDeclarationSyntax node)
    {
        if (node.Body is { } b) Visit(b); else Arrow(node.ExpressionBody, node.SemicolonToken, true);
    }
    public override void VisitCompilationUnit(CompilationUnitSyntax node)
    {
        var top = node.Members.OfType<GlobalStatementSyntax>().Select(g => g.Statement).ToList();
        foreach (var s in top) { Step(s); Visit(s); }
        End(top.LastOrDefault(s => s is not LocalFunctionStatementSyntax));
        foreach (var m in node.Members) if (m is not GlobalStatementSyntax) Visit(m);
    }

    /// <summary>After the last statement: the program is finished.</summary>
    void End(StatementSyntax? last)
    {
        if (last == null || last is ReturnStatementSyntax or ThrowStatementSyntax) return;
        if (model.AnalyzeControlFlow(last) is not { Succeeded: true, EndPointIsReachable: true }) return;
        Add(last.Span.End, Call(last, end: true) + ";");
    }

    /// <summary>The program with the steps in it, and which step each stretch of the new text belongs to.</summary>
    public static string Apply(string code, IEnumerable<Put> puts, List<(int From, int To, int Own)> spans)
    {
        var made = new StringBuilder();
        int at = 0;
        foreach (var p in puts.OrderBy(p => p.At).ThenBy(p => p.Order))
        {
            made.Append(code, at, p.At - at);
            spans.Add((made.Length, made.Length + p.Text.Length, p.Own));
            made.Append(p.Text);
            at = p.At + p.Cut;
        }
        return made.Append(code, at, code.Length - at).ToString();
    }
}

/// <summary>What a program with steps in it calls.</summary>
public static class Steps
{
    const int Most = 2000;
    static int taken;
    static bool finished;
    [ThreadStatic] static bool busy;
    internal static Action<string>? Tell;
    internal static Action<string>? Stop;

    internal static void Begin() { taken = 0; finished = false; }
    /// <summary>For a program that ended without getting to its last line.</summary>
    internal static void End() { if (!finished) At(0, "", "", []); }

    public static bool Ask(int line, string where, string names, object?[] values) { At(line, where, names, values); return true; }

    public static void At(int line, string where, string names, object?[] values)
    {
        if (busy || Tell == null) return; // a ToString shouldn't be stepped through
        busy = true;
        try
        {
            if (Interlocked.Increment(ref taken) > Most) { Stop!($"Only the first {Most} steps are kept.\n"); return; }
            if (line == 0) finished = true;
            var row = new StringBuilder().Append(line).Append('\t').Append(where);
            var name = names.Split(',');
            for (int i = 0; i < values.Length; i++) row.Append('\t').Append(name[i]).Append('\t').Append(Clean(Show(values[i], 0)));
            Tell(row.ToString());
        }
        finally { busy = false; }
    }

    static string Clean(string s) => (s.Length <= 200 ? s : s[..200] + "…").Replace("\t", " ").Replace("\r", "").Replace("\n", "\\n");

    static readonly Regex Hidden = new(@"^<(\w+)>");

    static string Show(object? v, int depth)
    {
        try
        {
            switch (v)
            {
                case null: return "null";
                case string s: return "\"" + s + "\"";
                case char c: return "'" + (c == '\0' ? "\\0" : c.ToString()) + "'";
                case bool b: return b ? "true" : "false";
                case StringBuilder b: return "\"" + b + "\"";
                case Delegate: return "a function";
                case Exception e: return e.GetType().Name + ": " + e.Message;
            }
            var t = v.GetType();
            if (t.IsPrimitive || v is decimal) return ((IFormattable)v).ToString(null, CultureInfo.InvariantCulture);
            if (t.IsEnum) return v.ToString()!;
            if (v is System.Runtime.CompilerServices.ITuple tuple) return "(" + string.Join(", ", Enumerable.Range(0, tuple.Length).Select(i => Show(tuple[i], depth + 1))) + ")";
            if (v is Array { Rank: 2 } grid)
            {
                if (grid.Length > 100) return $"{Name(t.GetElementType()!)}[{grid.GetLength(0)}, {grid.GetLength(1)}]";
                return "[" + string.Join(", ", Enumerable.Range(0, grid.GetLength(0)).Select(r => "[" + string.Join(", ", Enumerable.Range(0, grid.GetLength(1)).Select(c => Show(grid.GetValue(r, c), depth + 1))) + "]")) + "]";
            }
            // only what's really there: going through a yield or a LINQ query would run it
            bool kept = v is ICollection || t.GetInterfaces().Any(i => i.IsGenericType && i.GetGenericTypeDefinition() == typeof(ICollection<>));
            if (kept && v is IEnumerable all)
            {
                if (depth > 2) return Name(t);
                var items = all.Cast<object?>().Take(31).ToList();
                if (items.Count > 30) return $"{Name(t)} of {(v is ICollection k ? k.Count : t.GetProperty("Count")?.GetValue(v))}";
                if (v is IDictionary map) return "{" + string.Join(", ", map.Keys.Cast<object>().Select(k => Show(k, depth + 1) + ": " + Show(map[k], depth + 1))) + "}";
                return "[" + string.Join(", ", items.Select(i => Show(i, depth + 1))) + "]";
            }
            if (t.Assembly.GetName().Name!.StartsWith("main")) // the learner's own: its fields, without running its code
            {
                if (depth > 1) return Name(t);
                var parts = new List<string>();
                for (var c = t; c != null && c != typeof(object) && c != typeof(ValueType); c = c.BaseType)
                    parts.InsertRange(0, c.GetFields(BindingFlags.Instance | BindingFlags.Public | BindingFlags.NonPublic | BindingFlags.DeclaredOnly)
                        .Where(f => c.Assembly == t.Assembly).Select(f => (Hidden.Match(f.Name) is { Success: true } m ? m.Groups[1].Value : f.Name) + "=" + Show(f.GetValue(v), depth + 1)));
                return (t.Name.StartsWith('<') ? "" : Name(t)) + "(" + string.Join(", ", parts.Take(12)) + ")";
            }
            if (t.Name.StartsWith('<')) return "a sequence";
            string text = v.ToString() ?? "";
            return text == t.ToString() || text == t.FullName ? (v is IEnumerable ? "a sequence" : Name(t)) : text;
        }
        catch (Exception) { return "?"; }
    }

    static string Name(Type t)
    {
        if (t.IsArray) return Name(t.GetElementType()!) + "[]";
        string n = Type.GetTypeCode(t) switch
        {
            TypeCode.Int32 when !t.IsEnum => "int", TypeCode.Int64 when !t.IsEnum => "long", TypeCode.Double => "double", TypeCode.String => "string", TypeCode.Boolean => "bool", TypeCode.Char => "char", _ => t.Name,
        };
        return t.IsGenericType ? n.Split('`')[0] + "<" + string.Join(", ", t.GetGenericArguments().Select(Name)) + ">" : n;
    }
}
