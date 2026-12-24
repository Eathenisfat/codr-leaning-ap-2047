// The Console that programs in Codr use. Printing and reading go to the real one; a phone has no cursor or colours,
// so those only remember what they were set to.
using System.Diagnostics.CodeAnalysis;
using System.Text;

namespace Codr;

public static class Console
{
    public static TextWriter Out => System.Console.Out;
    public static TextWriter Error => System.Console.Error;
    public static TextReader In => System.Console.In;
    public static void SetOut(TextWriter w) => System.Console.SetOut(w);
    public static void SetError(TextWriter w) => System.Console.SetError(w);
    public static void SetIn(TextReader r) => System.Console.SetIn(r);
    public static string? ReadLine() => System.Console.In.ReadLine();
    public static int Read() => System.Console.In.Read();
    /// <summary>The next character of the input. Without one it's Enter, for programs that wait for a key at the end.</summary>
    public static ConsoleKeyInfo ReadKey(bool intercept = false)
    {
        int c = System.Console.In.Read();
        if (c < 0) c = '\r';
        if (!intercept && c != '\r') Write((char)c);
        char u = char.ToUpperInvariant((char)c);
        ConsoleKey k = u is >= 'A' and <= 'Z' or >= '0' and <= '9' or ' ' ? (ConsoleKey)u : c is '\r' or '\n' ? ConsoleKey.Enter : ConsoleKey.None;
        return new ConsoleKeyInfo((char)c, k, char.IsUpper((char)c), false, false);
    }
    public static bool KeyAvailable => System.Console.In.Peek() >= 0;
    public static ConsoleColor ForegroundColor { get; set; } = ConsoleColor.Gray;
    public static ConsoleColor BackgroundColor { get; set; } = ConsoleColor.Black;
    public static void ResetColor() { ForegroundColor = ConsoleColor.Gray; BackgroundColor = ConsoleColor.Black; }
    public static void Clear() { }
    public static void Beep() { }
    public static void Beep(int frequency, int duration) { }
    public static string Title { get; set; } = "Codr";
    public static bool CursorVisible { get; set; } = true;
    public static int CursorLeft { get; set; }
    public static int CursorTop { get; set; }
    public static void SetCursorPosition(int left, int top) { CursorLeft = left; CursorTop = top; }
    public static (int Left, int Top) GetCursorPosition() => (CursorLeft, CursorTop);
    public static int WindowWidth { get; set; } = 48;
    public static int WindowHeight { get; set; } = 24;
    public static int BufferWidth { get; set; } = 48;
    public static int BufferHeight { get; set; } = 24;
    public static int LargestWindowWidth => 48;
    public static int LargestWindowHeight => 24;
    public static void SetWindowSize(int width, int height) { WindowWidth = width; WindowHeight = height; }
    public static Encoding OutputEncoding { get; set; } = Encoding.UTF8;
    public static Encoding InputEncoding { get; set; } = Encoding.UTF8;
    public static bool IsInputRedirected => true;
    public static bool IsOutputRedirected => true;
    public static bool IsErrorRedirected => true;
    public static bool TreatControlCAsInput { get; set; }
#pragma warning disable CS0067
    public static event ConsoleCancelEventHandler? CancelKeyPress;
#pragma warning restore CS0067
    public static void WriteLine() => Out.WriteLine();
    public static void Write(bool value) => Out.Write(value);
    public static void Write(char value) => Out.Write(value);
    public static void Write(char[]? value) => Out.Write(value);
    public static void Write(decimal value) => Out.Write(value);
    public static void Write(double value) => Out.Write(value);
    public static void Write(float value) => Out.Write(value);
    public static void Write(int value) => Out.Write(value);
    public static void Write(uint value) => Out.Write(value);
    public static void Write(long value) => Out.Write(value);
    public static void Write(ulong value) => Out.Write(value);
    public static void Write(object? value) => Out.Write(value);
    public static void Write(string? value) => Out.Write(value);
    public static void Write(ReadOnlySpan<char> value) => Out.Write(value);
    public static void Write(char[] buffer, int index, int count) => Out.Write(buffer, index, count);
    public static void Write([StringSyntax(StringSyntaxAttribute.CompositeFormat)] string format, object? arg0) => Out.Write(format, arg0);
    public static void Write([StringSyntax(StringSyntaxAttribute.CompositeFormat)] string format, object? arg0, object? arg1) => Out.Write(format, arg0, arg1);
    public static void Write([StringSyntax(StringSyntaxAttribute.CompositeFormat)] string format, object? arg0, object? arg1, object? arg2) => Out.Write(format, arg0, arg1, arg2);
    public static void Write([StringSyntax(StringSyntaxAttribute.CompositeFormat)] string format, params object?[]? arg) => Out.Write(format, arg ?? []);
    public static void Write([StringSyntax(StringSyntaxAttribute.CompositeFormat)] string format, params ReadOnlySpan<object?> arg) => Out.Write(format, arg);
    public static void WriteLine(bool value) => Out.WriteLine(value);
    public static void WriteLine(char value) => Out.WriteLine(value);
    public static void WriteLine(char[]? value) => Out.WriteLine(value);
    public static void WriteLine(decimal value) => Out.WriteLine(value);
    public static void WriteLine(double value) => Out.WriteLine(value);
    public static void WriteLine(float value) => Out.WriteLine(value);
    public static void WriteLine(int value) => Out.WriteLine(value);
    public static void WriteLine(uint value) => Out.WriteLine(value);
    public static void WriteLine(long value) => Out.WriteLine(value);
    public static void WriteLine(ulong value) => Out.WriteLine(value);
    public static void WriteLine(object? value) => Out.WriteLine(value);
    public static void WriteLine(string? value) => Out.WriteLine(value);
    public static void WriteLine(ReadOnlySpan<char> value) => Out.WriteLine(value);
    public static void WriteLine(char[] buffer, int index, int count) => Out.WriteLine(buffer, index, count);
    public static void WriteLine([StringSyntax(StringSyntaxAttribute.CompositeFormat)] string format, object? arg0) => Out.WriteLine(format, arg0);
    public static void WriteLine([StringSyntax(StringSyntaxAttribute.CompositeFormat)] string format, object? arg0, object? arg1) => Out.WriteLine(format, arg0, arg1);
    public static void WriteLine([StringSyntax(StringSyntaxAttribute.CompositeFormat)] string format, object? arg0, object? arg1, object? arg2) => Out.WriteLine(format, arg0, arg1, arg2);
    public static void WriteLine([StringSyntax(StringSyntaxAttribute.CompositeFormat)] string format, params object?[]? arg) => Out.WriteLine(format, arg ?? []);
    public static void WriteLine([StringSyntax(StringSyntaxAttribute.CompositeFormat)] string format, params ReadOnlySpan<object?> arg) => Out.WriteLine(format, arg);
}
