package com.codr.app.javarun;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/** What a Java program with steps in it calls: {@link JavaStepWriter} puts the calls in. */
public final class JavaSteps {
    static final int MOST = 2000;
    private static int taken;
    private static boolean finished;
    /** Null when nobody wants to hear about steps. */
    static volatile ClassLoader program;
    private static final ThreadLocal<Boolean> busy = new ThreadLocal<>();

    static synchronized void begin(ClassLoader loader) { taken = 0; finished = false; program = loader; }

    /** For a program that ended without getting to its last line. */
    static void end() { if (!finished) at(0, "", "", new Object[0]); }

    public static boolean yes(int line, String where, String names, Object[] values) { at(line, where, names, values); return true; }

    public static void at(int line, String where, String names, Object[] values) {
        if (program == null || busy.get() != null) return;
        busy.set(true);
        try {
            synchronized (JavaSteps.class) {
                if (++taken > MOST) { JavaLaunch.stop("Only the first " + MOST + " steps are kept.\n"); return; }
                if (line == 0) finished = true;
            }
            StringBuilder row = new StringBuilder().append(line).append('\t').append(where);
            String[] name = names.split(",");
            for (int i = 0; i < values.length; i++) row.append('\t').append(name[i]).append('\t').append(clean(show(values[i], 0)));
            JavaLaunch.step(row.toString());
        } finally {
            busy.remove();
        }
    }

    private static String clean(String s) {
        return (s.length() <= 200 ? s : s.substring(0, 200) + "…").replace("\t", " ").replace("\r", "").replace("\n", "\\n");
    }

    private static String show(Object v, int depth) {
        try {
            if (v == null) return "null";
            if (v instanceof String || v instanceof StringBuilder || v instanceof StringBuffer) return "\"" + v + "\"";
            if (v instanceof Character) return "'" + ((Character) v == 0 ? "\\0" : v) + "'";
            if (v instanceof Number && v.getClass().getName().startsWith("java.") || v instanceof Boolean) return v.toString();
            if (v instanceof Enum) return ((Enum<?>) v).name();
            Class<?> c = v.getClass();
            if (c.isArray()) {
                int n = Array.getLength(v);
                if (n > 30 || depth > 2) return c.getComponentType().getSimpleName() + "[" + n + "]";
                List<String> all = new ArrayList<>();
                for (int i = 0; i < n; i++) all.add(show(Array.get(v, i), depth + 1));
                return "[" + String.join(", ", all) + "]";
            }
            if (c.isSynthetic() || c.getName().contains("$$Lambda") || c.getName().contains("ExternalSynthetic")) return "a function";
            if (c.getClassLoader() == program) { // the learner's own: its fields, without running its code
                if (v instanceof Throwable) return c.getSimpleName() + ": " + ((Throwable) v).getMessage();
                if (depth > 1) return c.getSimpleName();
                List<String> all = new ArrayList<>();
                for (Class<?> k = c; k != null && k.getClassLoader() == program; k = k.getSuperclass()) {
                    List<String> own = new ArrayList<>();
                    for (Field f : k.getDeclaredFields()) {
                        if (Modifier.isStatic(f.getModifiers()) || f.isSynthetic()) continue;
                        f.setAccessible(true);
                        own.add(f.getName() + "=" + show(f.get(v), depth + 1));
                    }
                    all.addAll(0, own);
                }
                return c.getSimpleName() + "(" + String.join(", ", all.subList(0, Math.min(12, all.size()))) + ")";
            }
            if (v instanceof Throwable) return c.getSimpleName() + ": " + ((Throwable) v).getMessage();
            if (v instanceof Collection || v instanceof Map) {
                int n = v instanceof Map ? ((Map<?, ?>) v).size() : ((Collection<?>) v).size();
                if (n > 30 || depth > 2) return c.getSimpleName() + " of " + n;
                List<String> all = new ArrayList<>();
                if (v instanceof Map) for (Map.Entry<?, ?> e : ((Map<?, ?>) v).entrySet()) all.add(show(e.getKey(), depth + 1) + ": " + show(e.getValue(), depth + 1));
                else for (Object x : (Collection<?>) v) all.add(show(x, depth + 1));
                return v instanceof Map ? "{" + String.join(", ", all) + "}" : "[" + String.join(", ", all) + "]";
            }
            String s = v.toString();
            if (s.matches("(?s)[\\w.$]+@[0-9a-f]+") || v instanceof java.util.Scanner) return v instanceof java.util.stream.BaseStream ? "a stream" : c.getSimpleName();
            return s;
        } catch (Throwable e) {
            return "?";
        }
    }
}
