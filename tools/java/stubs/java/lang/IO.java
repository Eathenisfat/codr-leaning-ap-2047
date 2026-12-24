package java.lang;

/** Only for compiling against: com.codr.app.javarun.IO does the work. */
public final class IO {
    private IO() {}
    public static native void println(Object o);
    public static native void println();
    public static native void print(Object o);
    public static native String readln();
    public static native String readln(String prompt);
}
