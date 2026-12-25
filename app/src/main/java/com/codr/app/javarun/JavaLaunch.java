package com.codr.app.javarun;

import java.io.ByteArrayInputStream;
import java.io.OutputStream;
import java.io.PrintStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Runs a compiled program in this process, like the java command. */
public final class JavaLaunch {
    public interface Screen {
        /** kind: 0 what it prints, 1 a warning, 2 an error, 3 a note. */
        void say(int kind, String text);
        /** The program is about to do a line; only when it was compiled with steps. */
        void step(String row);
        /** The program is over. Nothing after this is shown. leaving: this process can't be used again. */
        void done(boolean ok, boolean leaving);
    }

    private static Screen screen;
    private static boolean over;
    private static Pipe out, err;

    /** System.out or System.err, sent on in pieces that end between characters. */
    private static final class Pipe extends OutputStream {
        final int kind;
        private byte[] held = new byte[8192];
        private int size;
        private long last;

        Pipe(int kind) { this.kind = kind; }

        @Override public void write(int b) { write(new byte[]{(byte) b}, 0, 1); }

        @Override public void write(byte[] b, int from, int n) {
            synchronized (JavaLaunch.class) {
                if (over) return;
                // keeps the two in the order they were written
                (this == out ? err : out).send(true);
                while (n > 0) {
                    int part = Math.min(n, held.length - size);
                    System.arraycopy(b, from, held, size, part);
                    size += part; from += part; n -= part;
                    if (size == held.length) send(false);
                }
                if (System.nanoTime() - last > 40_000_000L) send(false);
            }
        }

        void send(boolean all) {
            int end = size;
            if (!all) while (end > 0 && size - end < 3 && (held[end - 1] & 0xC0) == 0x80) end--;
            if (!all && end > 0 && end - 1 >= 0 && (held[end - 1] & 0xC0) == 0xC0) end--; else end = size;
            last = System.nanoTime();
            if (end == 0) return;
            screen.say(kind, new String(held, 0, end, StandardCharsets.UTF_8));
            System.arraycopy(held, end, held, 0, size - end);
            size -= end;
        }
    }

    private static synchronized void finish(int code, boolean ok, boolean leaving) {
        if (over) return;
        out.send(true);
        err.send(true);
        if (code != 0) screen.say(3, "The program ended with code " + code + "\n");
        over = true;
        screen.done(ok, leaving);
    }

    static synchronized void step(String row) {
        if (over) return;
        out.send(true);
        err.send(true);
        screen.step(row);
    }

    /** Ends the program with a note. */
    static void stop(String why) {
        synchronized (JavaLaunch.class) {
            if (!over) { out.send(true); err.send(true); screen.say(3, why); }
        }
        finish(0, false, true);
        while (true) try { Thread.sleep(1000); } catch (InterruptedException e) { /* waits here until the process is ended */ }
    }

    /** What the program's calls to System.exit do. */
    public static void exit(int code) {
        finish(code, true, true);
        while (true) try { Thread.sleep(1000); } catch (InterruptedException e) { /* waits here until the process is ended */ }
    }

    /** Something to say from another thread, while output waits to be sent. */
    static synchronized void tick() {
        if (out != null && !over) { out.send(false); err.send(false); }
    }

    public static void run(ClassLoader loader, String main, String input, boolean steps, Screen to) {
        JavaSteps.begin(steps ? loader : null);
        synchronized (JavaLaunch.class) {
            screen = to;
            over = false;
            out = new Pipe(0);
            err = new Pipe(2);
        }
        try {
            System.setIn(new ByteArrayInputStream(input.getBytes(StandardCharsets.UTF_8)));
            System.setOut(new PrintStream(out, true, "UTF-8"));
            System.setErr(new PrintStream(err, true, "UTF-8"));
        } catch (java.io.UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> crash(t, e));
        boolean[] ok = {true};
        ThreadGroup group = new ThreadGroup("main") {
            @Override public void uncaughtException(Thread t, Throwable e) {
                if (t.getName().equals("main")) ok[0] = false;
                crash(t, e);
            }
        };
        Thread pump = new Thread(() -> { while (!over) { try { Thread.sleep(50); } catch (InterruptedException e) { return; } tick(); } }, "output");
        pump.setDaemon(true);
        pump.start();
        Thread first = new Thread(group, () -> {
            Thread.currentThread().setContextClassLoader(loader);
            try {
                Class<?> c = Class.forName(main, true, loader);
                Method m;
                try { m = c.getDeclaredMethod("main", String[].class); } catch (NoSuchMethodException e) { m = c.getDeclaredMethod("main"); }
                m.setAccessible(true);
                Object self = null;
                if (!Modifier.isStatic(m.getModifiers())) {
                    java.lang.reflect.Constructor<?> make = c.getDeclaredConstructor();
                    make.setAccessible(true);
                    self = make.newInstance();
                }
                if (m.getParameterTypes().length == 1) m.invoke(self, (Object) new String[0]); else m.invoke(self);
                // the check of an exercise, when there is one
                try { m = Class.forName("CodrCheck", true, loader).getDeclaredMethod("run"); } catch (ClassNotFoundException e) { return; }
                m.setAccessible(true);
                try { m.invoke(null); } catch (InvocationTargetException e) { if (!e.getCause().getClass().getName().equals("CodrCheck$Stop")) throw e; }
            } catch (InvocationTargetException e) {
                throw JavaLaunch.<RuntimeException>sneaky(e.getCause());
            } catch (ExceptionInInitializerError e) {
                throw e;
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }, "main", 4L << 20);
        first.start();
        // it's over when every thread that isn't a daemon is
        while (true) {
            Thread[] some = new Thread[group.activeCount() + 16];
            int n = group.enumerate(some);
            Thread alive = null;
            for (int i = 0; i < n; i++) if (!some[i].isDaemon()) alive = some[i];
            if (alive == null) break;
            try { alive.join(); } catch (InterruptedException e) { return; }
        }
        if (ok[0]) JavaSteps.end();
        finish(0, ok[0], false);
    }

    @SuppressWarnings("unchecked")
    private static <T extends Throwable> T sneaky(Throwable e) throws T { throw (T) e; }

    private static void crash(Thread t, Throwable e) {
        synchronized (JavaLaunch.class) {
            if (over) return;
            out.send(true);
            err.send(true);
            StringBuilder s = new StringBuilder("Exception in thread \"" + t.getName() + "\" ");
            int depth = 0;
            for (Throwable x = e; x != null && depth < 5; x = x.getCause(), depth++) {
                if (depth > 0) s.append("Caused by: ");
                s.append(describe(x)).append('\n');
                StackTraceElement[] trace = x.getStackTrace();
                int shown = 0;
                for (StackTraceElement f : trace) {
                    // the lines that start the program aren't the learner's
                    if (f.getClassName().startsWith("com.codr.") || f.getClassName().startsWith("jdk.internal.") || f.getClassName().equals("java.lang.Thread") && f.getMethodName().equals("run") || f.getMethodName().equals("invoke") && f.getClassName().startsWith("java.lang.reflect.")) continue;
                    if (shown++ == 12) { s.append("\t...\n"); break; }
                    s.append("\tat ").append(f).append('\n');
                }
            }
            screen.say(2, s.toString());
        }
    }

    private static final Pattern INDEX = Pattern.compile("length=(\\d+); index=(-?\\d+)");
    private static final Pattern MISSING = Pattern.compile("No (?:\\w+ )*method (\\w+)\\(.* in class L([\\w/$]+);.*", Pattern.DOTALL);

    /** Android words a few messages in its own way; these are the ones a computer has. */
    static String describe(Throwable e) {
        String m = e.getMessage();
        if (e instanceof ArithmeticException && "divide by zero".equals(m)) return e.getClass().getName() + ": / by zero";
        if (m != null && e instanceof IndexOutOfBoundsException) {
            Matcher x = INDEX.matcher(m);
            if (x.find()) return e.getClass().getName() + ": Index " + x.group(2) + " out of bounds for length " + x.group(1);
        }
        if (e instanceof NoSuchMethodError || e instanceof NoClassDefFoundError || e instanceof NoSuchFieldError) {
            Matcher x = MISSING.matcher(String.valueOf(m));
            String what = x.matches() ? x.group(2).replace('/', '.') + "." + x.group(1) : String.valueOf(m);
            return e.getClass().getName() + ": " + what + "\n  This phone's Android doesn't have that part of Java's library; it's in newer versions.";
        }
        return e.toString();
    }
}
