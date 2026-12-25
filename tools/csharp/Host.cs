// Compiles C# with Roslyn and runs it, all inside the process that called Run. Built into assets by tools/csharp/build.sh.
using System.Collections.Immutable;
using System.Globalization;
using System.Reflection;
using System.Runtime.InteropServices;
using System.Runtime.Loader;
using System.Text;
using Microsoft.CodeAnalysis;
using Microsoft.CodeAnalysis.CSharp;
using Microsoft.CodeAnalysis.CSharp.Syntax;
using Microsoft.CodeAnalysis.Emit;
using Microsoft.CodeAnalysis.Text;

namespace Codr;

public static unsafe class Host
{
    // what Say's first argument means; ProgramService uses the same ones
    const int Out = 0, Warn = 1, Error = 2, Info = 3, Started = 4, Done = 5, Step = 6;

    static delegate* unmanaged<int, byte*, int, void> screen;
    static bool over;
    static readonly object gate = new();
    static TextPipe? output, errors;

    static void Say(int kind, string text)
    {
        byte[] b = Encoding.UTF8.GetBytes(text);
        fixed (byte* p = b.Length == 0 ? new byte[1] : b) screen(kind, p, b.Length);
    }

    /// <summary>The program is over: "1" or "0", with an x when the process is ending too. Nothing after this is shown.</summary>
    static void Finish(bool ok, int code = 0, bool leaving = false)
    {
        lock (gate)
        {
            if (over) return;
            output?.Send();
            errors?.Send();
            if (code != 0) Say(Info, $"The program ended with code {code}\n");
            over = true;
            Say(Done, (ok ? "1" : "0") + (leaving ? "x" : ""));
        }
    }

    /// <summary>Console.Out or Console.Error: gathers text, and sends it after 50 ms or 4000 characters.</summary>
    sealed class TextPipe(int kind) : TextWriter
    {
        readonly StringBuilder held = new();
        long last;
        public override Encoding Encoding => Encoding.UTF8;
        public override void Write(char c) => Write(c.ToString());
        public override void Write(char[] b, int from, int n) => Write(new string(b, from, n));
        public override void Write(ReadOnlySpan<char> s) => Write(new string(s));
        public override void WriteLine(string? s) => Write(s + "\n");
        public override void WriteLine() => Write("\n");
        public override void Write(string? s)
        {
            lock (gate)
            {
                if (over || string.IsNullOrEmpty(s)) return;
                (this == output ? errors : output)!.Send(); // keeps the two in order
                held.Append(s);
                if (held.Length > 4000 || Environment.TickCount64 - last > 50) Send();
            }
        }
        public override void Flush() => Send();
        public void Send()
        {
            lock (gate)
            {
                last = Environment.TickCount64;
                if (over || held.Length == 0) return;
                Say(kind, held.ToString());
                held.Clear();
            }
        }
    }

    static readonly CSharpParseOptions Parse = new(LanguageVersion.Latest);

    /// <summary>What a new project gets from the .NET SDK, and Codr's own Console for the parts a phone doesn't have.</summary>
    static readonly SyntaxTree Usual = CSharpSyntaxTree.ParseText("""
        global using System;
        global using System.Collections.Generic;
        global using System.IO;
        global using System.Linq;
        global using System.Net.Http;
        global using System.Threading;
        global using System.Threading.Tasks;
        global using Console = Codr.Console;
        """, Parse, "usual.cs", Encoding.UTF8);

    static ImmutableArray<MetadataReference> References => field.IsDefault ? field = Load() : field;

    /// <summary>Host.dll carries the reference assemblies: only what's public, so it's quicker than reading the real ones.</summary>
    static ImmutableArray<MetadataReference> Load()
    {
        var all = ImmutableArray.CreateBuilder<MetadataReference>();
        using var zip = new System.IO.Compression.ZipArchive(typeof(Host).Assembly.GetManifestResourceStream("ref.zip")!);
        foreach (var e in zip.Entries)
        {
            using var s = e.Open();
            var m = new MemoryStream();
            s.CopyTo(m);
            all.Add(MetadataReference.CreateFromImage(m.ToArray()));
        }
        all.Add(MetadataReference.CreateFromFile(typeof(Host).Assembly.Location));
        return all.ToImmutable();
    }

    /// <summary>x.Start() of a Thread becomes Codr.Threads.Start(x), so that the program can be seen to wait for its threads.</summary>
    sealed class ThreadStarts(SemanticModel model) : CSharpSyntaxRewriter
    {
        public override SyntaxNode? VisitInvocationExpression(InvocationExpressionSyntax node)
        {
            bool start = node.Expression is MemberAccessExpressionSyntax { Name.Identifier.Text: "Start" } &&
                         model.GetSymbolInfo(node).Symbol?.ContainingType?.ToDisplayString() == "System.Threading.Thread";
            var inner = (InvocationExpressionSyntax)base.VisitInvocationExpression(node)!;
            if (!start) return inner;
            var m = (MemberAccessExpressionSyntax)inner.Expression;
            return SyntaxFactory.InvocationExpression(SyntaxFactory.ParseExpression("global::Codr.Threads.Start"),
                inner.ArgumentList.WithArguments(inner.ArgumentList.Arguments.Insert(0, SyntaxFactory.Argument(m.Expression.WithoutLeadingTrivia())))).WithTriviaFrom(inner);
        }
    }

    static int count;

    static bool Compile(string code, bool steps, out byte[] dll, out byte[] pdb)
    {
        dll = pdb = [];
        var text = SourceText.From(code, Encoding.UTF8);
        var tree = CSharpSyntaxTree.ParseText(text, Parse, "main.cs");
        var options = new CSharpCompilationOptions(OutputKind.ConsoleApplication, optimizationLevel: OptimizationLevel.Debug,
            nullableContextOptions: NullableContextOptions.Enable, allowUnsafe: true, concurrentBuild: true)
            .WithSpecificDiagnosticOptions(new Dictionary<string, ReportDiagnostic> { ["CS8019"] = ReportDiagnostic.Suppress, ["CS1701"] = ReportDiagnostic.Suppress, ["CS1702"] = ReportDiagnostic.Suppress });
        var made = CSharpCompilation.Create("main" + ++count, [Usual, tree], References, options);
        if (code.Contains("Thread"))
        {
            var changed = new ThreadStarts(made.GetSemanticModel(tree)).Visit(tree.GetRoot());
            if (changed != tree.GetRoot())
            {
                // the first compilation is the one that reports mistakes: it has the learner's own columns
                if (!made.GetDiagnostics().Any(d => d.Severity == DiagnosticSeverity.Error))
                    made = made.ReplaceSyntaxTree(tree, CSharpSyntaxTree.Create((CSharpSyntaxNode)changed, Parse, "main.cs", Encoding.UTF8));
            }
        }
        MemoryStream a = new(), b = new();
        var result = made.Emit(a, b, options: new EmitOptions(debugInformationFormat: DebugInformationFormat.PortablePdb));
        var shown = result.Diagnostics.Where(d => d.Severity >= DiagnosticSeverity.Warning && !d.IsSuppressed).OrderBy(d => d.Location.SourceSpan.Start).ToList();
        var bad = shown.Where(d => d.Severity == DiagnosticSeverity.Error).ToList();
        foreach (var d in (bad.Count > 0 ? bad : shown).Take(6)) Say(bad.Count > 0 ? Error : Warn, Describe(d, text));
        if (!result.Success) return false;
        if (steps) WithSteps(made, code, ref a, ref b);
        dll = a.ToArray();
        pdb = b.ToArray();
        return true;
    }

    /// <summary>Compiles it again with a call at every step. A step that doesn't fit somewhere is left out.</summary>
    static void WithSteps(CSharpCompilation made, string code, ref MemoryStream dll, ref MemoryStream pdb)
    {
        var tree = made.SyntaxTrees.First(t => t.FilePath is "main.cs");
        string text = tree.GetText().ToString();
        var writer = new StepWriter(made.GetSemanticModel(tree));
        writer.Visit(tree.GetRoot());
        var puts = writer.Puts;
        for (int round = 0; round < 5 && puts.Count > 0; round++)
        {
            List<(int From, int To, int Own)> spans = [];
            var next = made.ReplaceSyntaxTree(tree, CSharpSyntaxTree.ParseText(StepWriter.Apply(text, puts, spans), Parse, "main.cs", Encoding.UTF8));
            MemoryStream a = new(), b = new();
            var result = next.Emit(a, b, options: new EmitOptions(debugInformationFormat: DebugInformationFormat.PortablePdb));
            if (result.Success) { dll = a; pdb = b; return; }
            var bad = result.Diagnostics.Where(d => d.Severity == DiagnosticSeverity.Error)
                .SelectMany(d => spans.Where(s => s.From <= d.Location.SourceSpan.End && s.To >= d.Location.SourceSpan.Start).Select(s => s.Own)).ToHashSet();
            if (Environment.GetEnvironmentVariable("CODR_LOUD") != null) foreach (var d in result.Diagnostics.Where(d => d.Severity == DiagnosticSeverity.Error)) Say(Warn, "LOUD " + d + "\n");
            if (bad.Count == 0) break;
            puts = puts.Where(p => !bad.Contains(p.Own)).ToList();
        }
        Say(Warn, "This program can't be gone through step by step, so it just ran.\n");
    }

    static string Describe(Diagnostic d, SourceText text)
    {
        string kind = d.Severity == DiagnosticSeverity.Error ? "error" : "warning";
        string says = d.GetMessage(CultureInfo.InvariantCulture);
        if (d.Id == "CS5001") says = "there's nothing to run: the program needs statements, or a static Main method";
        if (!d.Location.IsInSource || d.Location.SourceTree!.FilePath != "main.cs") return $"{kind} {d.Id}: {says}\n";
        var at = d.Location.GetLineSpan().Span;
        var line = text.Lines[Math.Min(at.Start.Line, text.Lines.Count - 1)].ToString().Replace('\t', ' ');
        int to = at.End.Line == at.Start.Line ? at.End.Character : line.Length;
        return $"main.cs:{at.Start.Line + 1}: {kind} {d.Id}: {says}\n{at.Start.Line + 1,5} | {line}\n      | {new string(' ', at.Start.Character)}^{new string('~', Math.Max(0, to - at.Start.Character - 1))}\n";
    }

    sealed class Room() : AssemblyLoadContext(null, isCollectible: true);

    static bool prepared;

    static void Prepare()
    {
        if (prepared) return;
        prepared = true;
        // the same everywhere, whatever language the phone is set to
        CultureInfo.DefaultThreadCurrentCulture = CultureInfo.DefaultThreadCurrentUICulture = CultureInfo.CurrentCulture = CultureInfo.CurrentUICulture = CultureInfo.GetCultureInfo("en-US");
        AppDomain.CurrentDomain.UnhandledException += (_, e) => { Crash(e.ExceptionObject as Exception); Finish(false, 0, true); Thread.Sleep(Timeout.Infinite); };
        AppDomain.CurrentDomain.ProcessExit += (_, _) => Finish(true, Environment.ExitCode, true);
    }

    static void Crash(Exception? e)
    {
        lock (gate)
        {
            if (over) return;
            output?.Send();
            errors?.Send();
            // the lines that started the program aren't the learner's
            var lines = $"Unhandled exception. {e}".Split('\n').Where(l => !l.Contains("at Codr.Host") && !l.Contains("at System.Reflection.") && !l.Contains("at InvokeStub_") && !l.Contains("at System.RuntimeMethodHandle")
                && !l.Contains("at System.Threading.ExecutionContext.") && !l.Contains("at System.Threading.Thread.Start") && !l.Contains("End of stack trace from previous"));
            Say(Error, string.Join("\n", lines) + "\n");
        }
    }

    /// <summary>Called from host.cpp. An empty program only gets things ready.</summary>
    public static int Run(IntPtr code, IntPtr input, IntPtr say)
    {
        screen = (delegate* unmanaged<int, byte*, int, void>)say;
        lock (gate) over = false;
        output = errors = null;
        try
        {
            Prepare();
            // a first character 1 asks for steps
            string text = Marshal.PtrToStringUTF8(code)!;
            bool steps = text.StartsWith('\u0001');
            Steps.Tell = null;
            if (!Compile(text.TrimStart('\u0001'), steps, out var dll, out var pdb)) { Finish(false); return 0; }
            output = new TextPipe(Out);
            errors = new TextPipe(Error);
            System.Console.SetOut(output);
            System.Console.SetError(errors);
            System.Console.SetIn(TextReader.Synchronized(new StringReader(Marshal.PtrToStringUTF8(input)!)));
            Say(Started, "");
            if (steps)
            {
                Steps.Begin();
                Steps.Tell = row => { lock (gate) { if (over) return; output.Send(); errors.Send(); Say(Step, row); } };
                Steps.Stop = why => { lock (gate) { if (!over) { output.Send(); errors.Send(); Say(Info, why); } } Finish(false, 0, true); Thread.Sleep(Timeout.Infinite); };
            }
            bool ok = true;
            int left = 0;
            // (a last tick of the program before can still come when this one has only just begun)
            using var pump = new Timer(_ => { output?.Send(); errors?.Send(); }, null, 50, 50);
            var room = new Room();
            var main = new Thread(() =>
            {
                try
                {
                    var entry = room.LoadFromStream(new MemoryStream(dll), new MemoryStream(pdb)).EntryPoint!;
                    var result = entry.Invoke(null, entry.GetParameters().Length == 0 ? [] : [Array.Empty<string>()]);
                    if (result is int n) left = n;
                    // the check of an exercise, when there is one
                    try { entry.Module.Assembly.GetType("CodrCheck")?.GetMethod("Run")!.Invoke(null, null); }
                    catch (TargetInvocationException e) when (e.InnerException!.GetType().FullName == "CodrCheck+Stop") { }
                }
                catch (TargetInvocationException e) { ok = false; Crash(e.InnerException); }
            }, 16 << 20);
            main.Start();
            main.Join();
            if (ok) Threads.Wait();
            if (ok && steps) Steps.End();
            Finish(ok, left);
            room.Unload();
        }
        catch (Exception e)
        {
            Say(Error, "The compiler stopped: " + e + "\n");
            Finish(false);
        }
        return 0;
    }
}

/// <summary>The threads a program has started.</summary>
public static class Threads
{
    static readonly List<Thread> started = [];

    static void Keep(Thread t) { lock (started) started.Add(t); }

    public static void Start(Thread t) { t.Start(); Keep(t); }
    public static void Start(Thread t, object? with) { t.Start(with); Keep(t); }

    internal static void Wait()
    {
        while (true)
        {
            Thread? t;
            lock (started)
            {
                t = started.Find(x => x.IsAlive && !x.IsBackground);
                if (t == null) { started.Clear(); return; }
            }
            t.Join();
        }
    }
}
