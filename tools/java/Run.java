import com.codr.app.javarun.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Compiles with the app's compiler. One program to a process, because a program can leave threads and settings behind. */
public class Run {
    public static void main(String[] a) throws Exception {
        PrintStream real = new PrintStream(new FileOutputStream(FileDescriptor.out), false, "UTF-8");
        JavaBuild build = new JavaBuild(new FileInputStream(a[0]));
        if (a[1].equals("compile")) {               // library, "compile", folder with N.java, ("steps"): writes N/*.class or N.err
            for (int i = 0; Files.exists(Path.of(a[2], i + ".java")); i++) {
                JavaBuild.Result r = a.length > 3 ? build.compileWithSteps(Files.readString(Path.of(a[2], i + ".java"))) : build.compile(Files.readString(Path.of(a[2], i + ".java")));
                Path to = Path.of(a[2], "" + i);
                Files.createDirectories(to);
                Files.writeString(to.resolve("errors"), r.errors);
                Files.writeString(to.resolve("warnings"), r.warnings);
                if (r.classes == null) continue;
                for (var c : r.classes.entrySet()) {
                    byte[] b = c.getValue().clone();
                    b[7] = 65; // so that Java 21 will run it
                    Files.write(to.resolve(c.getKey() + ".class"), b);
                }
                Files.writeString(to.resolve("main"), r.main == null ? "" : r.main);
                try { build.dex(r.classes, 33); } catch (Exception e) { Files.writeString(to.resolve("errors"), "D8: " + e.getMessage()); }
            }
            return;
        }
        // library, "run", folder with class files, main, ("steps"): input is stdin; kinds other than 0 start with \2, steps with \4
        String input = new String(System.in.readAllBytes(), StandardCharsets.UTF_8);
        ClassLoader loader = new java.net.URLClassLoader(new java.net.URL[]{Path.of(a[2]).toUri().toURL()}, Run.class.getClassLoader());
        JavaLaunch.run(loader, a[3], input, a.length > 4, new JavaLaunch.Screen() {
            public void say(int kind, String text) { real.print(kind == 0 ? text : "\2" + text + "\3"); }
            public void step(String row) { real.print("\4" + row + "\5"); }
            public void done(boolean ok, boolean leaving) { real.flush(); Runtime.getRuntime().halt(ok ? 0 : 1); }
        });
    }
}
