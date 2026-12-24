package com.codr.app.javarun;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/** java.lang.IO from Java 25, which no phone has yet. JavaBuild points programs here. */
public final class IO {
    private static BufferedReader in;

    private IO() {}

    public static void println(Object o) { System.out.println(o); }
    public static void println() { System.out.println(); }
    public static void print(Object o) { System.out.print(o); System.out.flush(); }

    public static String readln() {
        try {
            synchronized (IO.class) {
                if (in == null) in = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
                return in.readLine();
            }
        } catch (IOException e) {
            throw new java.io.IOError(e);
        }
    }

    public static String readln(String prompt) {
        print(prompt);
        return readln();
    }
}
