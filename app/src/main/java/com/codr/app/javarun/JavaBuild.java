package com.codr.app.javarun;

import com.android.tools.r8.ByteDataView;
import com.android.tools.r8.ClassFileResourceProvider;
import com.android.tools.r8.CompilationMode;
import com.android.tools.r8.D8;
import com.android.tools.r8.D8Command;
import com.android.tools.r8.DexIndexedConsumer;
import com.android.tools.r8.Diagnostic;
import com.android.tools.r8.DiagnosticsHandler;
import com.android.tools.r8.ProgramResource;
import com.android.tools.r8.origin.Origin;

import org.eclipse.jdt.core.compiler.CategorizedProblem;
import org.eclipse.jdt.core.compiler.CharOperation;
import org.eclipse.jdt.internal.compiler.ClassFile;
import org.eclipse.jdt.internal.compiler.Compiler;
import org.eclipse.jdt.internal.compiler.DefaultErrorHandlingPolicies;
import org.eclipse.jdt.internal.compiler.batch.CompilationUnit;
import org.eclipse.jdt.internal.compiler.classfmt.ClassFileReader;
import org.eclipse.jdt.internal.compiler.env.ICompilationUnit;
import org.eclipse.jdt.internal.compiler.env.INameEnvironment;
import org.eclipse.jdt.internal.compiler.env.NameEnvironmentAnswer;
import org.eclipse.jdt.internal.compiler.impl.CompilerOptions;
import org.eclipse.jdt.internal.compiler.problem.DefaultProblemFactory;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Compiles Java with the Eclipse compiler, and turns the result into dex with D8. Also used by tools/java on a computer. */
public final class JavaBuild {
    /** What one program was compiled into. [classes] is null when there are errors. */
    public static final class Result {
        public Map<String, byte[]> classes;
        /** The class with a main method, or null. */
        public String main;
        public String errors = "", warnings = "";
    }

    /** The classes every program can use (java.* as Android has it), by name with slashes. */
    private final Map<String, byte[]> library = new HashMap<>();
    private final Set<String> packages = new HashSet<>();

    /** [stubs] is a zip of class files: assets/java/library.bin. */
    public JavaBuild(InputStream stubs) throws IOException {
        try (ZipInputStream zip = new ZipInputStream(stubs)) {
            byte[] piece = new byte[1 << 14];
            for (ZipEntry e; (e = zip.getNextEntry()) != null; ) {
                if (!e.getName().endsWith(".class")) continue;
                ByteArrayOutputStream all = new ByteArrayOutputStream();
                for (int n; (n = zip.read(piece)) > 0; ) all.write(piece, 0, n);
                String name = e.getName().substring(0, e.getName().length() - 6);
                library.put(name, all.toByteArray());
                for (int i = name.lastIndexOf('/'); i > 0; i = name.lastIndexOf('/', i - 1)) packages.add(name.substring(0, i));
            }
        }
    }

    private final class Names implements INameEnvironment {
        @Override public NameEnvironmentAnswer findType(char[][] name) {
            return find(CharOperation.toString(name).replace('.', '/'));
        }

        @Override public NameEnvironmentAnswer findType(char[] name, char[][] in) {
            String p = CharOperation.toString(in).replace('.', '/');
            return find(p.isEmpty() ? new String(name) : p + "/" + new String(name));
        }

        private NameEnvironmentAnswer find(String name) {
            byte[] bytes = library.get(name);
            if (bytes == null) return null;
            try {
                return new NameEnvironmentAnswer(ClassFileReader.read(bytes, name + ".class", true), null);
            } catch (Exception e) {
                return null;
            }
        }

        @Override public boolean isPackage(char[][] parent, char[] name) {
            String p = parent == null ? "" : CharOperation.toString(parent).replace('.', '/');
            return packages.contains(p.isEmpty() ? new String(name) : p + "/" + new String(name));
        }

        @Override public void cleanup() {}
    }

    private static final Pattern PUBLIC = Pattern.compile("(?m)^\\s*public\\s+(?:(?:final|abstract|sealed|non-sealed|strictfp|static)\\s+)*(?:class|interface|enum|record|@interface)\\s+(\\w+)");

    /** Java 25 lets a small program be a main method without a class around it, with the usual imports done for it. */
    private static final Pattern LOOSE_MAIN = Pattern.compile("(?m)^(?:public\\s+)?(?:static\\s+)?void\\s+main\\s*\\(");
    private static final String USUAL = "import java.lang.*; import java.io.*; import java.math.*; import java.nio.file.*; import java.text.*; import java.time.*; import java.util.*;"
            + " import java.util.concurrent.*; import java.util.function.*; import java.util.regex.*; import java.util.stream.*; ";

    public Result compile(String code) {
        String shown = code;
        if (LOOSE_MAIN.matcher(code).find()) code = USUAL + code;
        Matcher m = PUBLIC.matcher(code);
        String file = (m.find() ? m.group(1) : "Main") + ".java";

        Map<String, String> how = new HashMap<>();
        String version = CompilerOptions.VERSION_25;
        how.put(CompilerOptions.OPTION_Source, version);
        how.put(CompilerOptions.OPTION_Compliance, version);
        how.put(CompilerOptions.OPTION_TargetPlatform, version);
        how.put(CompilerOptions.OPTION_LineNumberAttribute, CompilerOptions.GENERATE);
        how.put(CompilerOptions.OPTION_LocalVariableAttribute, CompilerOptions.GENERATE);
        how.put(CompilerOptions.OPTION_SourceFileAttribute, CompilerOptions.GENERATE);
        how.put(CompilerOptions.OPTION_MethodParametersAttribute, CompilerOptions.GENERATE);
        CompilerOptions options = new CompilerOptions(how);
        // only the warnings that point at a likely mistake
        for (String w : options.getMap().keySet())
            if (w.startsWith("org.eclipse.jdt.core.compiler.problem.") && CompilerOptions.WARNING.equals(options.getMap().get(w))) how.put(w, CompilerOptions.IGNORE);
        for (String w : new String[]{CompilerOptions.OPTION_ReportUncheckedTypeOperation, CompilerOptions.OPTION_ReportComparingIdentical,
                CompilerOptions.OPTION_ReportNoEffectAssignment, CompilerOptions.OPTION_ReportFinallyBlockNotCompletingNormally,
                CompilerOptions.OPTION_ReportDeadCode, CompilerOptions.OPTION_ReportPossibleAccidentalBooleanAssignment,
                CompilerOptions.OPTION_ReportUnlikelyCollectionMethodArgumentType, CompilerOptions.OPTION_ReportUnlikelyEqualsArgumentType})
            how.put(w, CompilerOptions.WARNING);
        options = new CompilerOptions(how);

        Result result = new Result();
        Map<String, byte[]> classes = new TreeMap<>();
        StringBuilder errors = new StringBuilder(), warnings = new StringBuilder();
        String[] lines = shown.split("\n", -1);
        int extra = code.length() - shown.length();
        int[] count = {0};
        Compiler compiler = new Compiler(new Names(), DefaultErrorHandlingPolicies.proceedWithAllProblems(), options, r -> {
            CategorizedProblem[] all = r.getProblems();
            if (all != null) for (CategorizedProblem p : all) {
                if (p.isError() ? count[0]++ < 6 : p.isWarning()) (p.isError() ? errors : warnings).append(describe(p, file, lines, extra));
            }
            if (!r.hasErrors()) for (ClassFile c : r.getClassFiles()) classes.put(new String(c.fileName()), c.getBytes());
        }, new DefaultProblemFactory(Locale.ENGLISH));
        // it would start a thread of its own to read ahead
        compiler.useSingleThread = true;
        compiler.compile(new ICompilationUnit[]{new CompilationUnit(code.toCharArray(), file, "UTF-8")});

        result.errors = errors.toString();
        result.warnings = warnings.toString();
        if (errors.length() > 0) return result;
        result.classes = new TreeMap<>();
        for (Map.Entry<String, byte[]> c : classes.entrySet()) {
            byte[] bytes = Patch.io(Patch.exits(c.getValue()));
            result.classes.put(c.getKey().replace('/', '.'), bytes);
            try {
                ClassFileReader reader = ClassFileReader.read(bytes, c.getKey());
                if (result.main == null && reader.getMethods() != null) for (org.eclipse.jdt.internal.compiler.env.IBinaryMethod x : reader.getMethods()) {
                    String sign = new String(x.getMethodDescriptor());
                    if (new String(x.getSelector()).equals("main") && (sign.equals("([Ljava/lang/String;)V") || sign.equals("()V"))) result.main = c.getKey().replace('/', '.');
                }
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }
        return result;
    }

    private static String describe(CategorizedProblem p, String file, String[] lines, int start) {
        int line = p.getSourceLineNumber();
        StringBuilder s = new StringBuilder(file).append(':').append(line).append(p.isError() ? ": error: " : ": warning: ").append(p.getMessage()).append('\n');
        if (line >= 1 && line <= lines.length) {
            for (int i = 0; i < line - 1; i++) start += lines[i].length() + 1;
            String text = lines[line - 1].replace('\t', ' ');
            int from = Math.max(0, Math.min(p.getSourceStart() - start, text.length())), to = Math.max(from, Math.min(p.getSourceEnd() - start, text.length() - 1));
            String number = String.format(Locale.ROOT, "%5d | ", line);
            s.append(number).append(text).append("\n      | ");
            for (int i = 0; i < from; i++) s.append(' ');
            s.append('^');
            for (int i = from; i < to; i++) s.append('~');
            s.append('\n');
        }
        return s.toString();
    }

    /** Turns class files into dex files for a phone with this version of Android. */
    public List<ByteBuffer> dex(Map<String, byte[]> classes, int api) throws Exception {
        StringBuilder wrong = new StringBuilder();
        List<ByteBuffer> out = new ArrayList<>();
        D8Command.Builder b = D8Command.builder(new DiagnosticsHandler() {
            @Override public void error(Diagnostic d) { wrong.append(d.getDiagnosticMessage()).append('\n'); }
            @Override public void warning(Diagnostic d) {}
            @Override public void info(Diagnostic d) {}
        });
        for (byte[] c : classes.values()) b.addClassProgramData(c, Origin.unknown());
        Set<String> known = new HashSet<>();
        for (String n : library.keySet()) known.add("L" + n + ";");
        b.addLibraryResourceProvider(new ClassFileResourceProvider() {
            @Override public Set<String> getClassDescriptors() { return known; }
            @Override public ProgramResource getProgramResource(String d) {
                byte[] bytes = library.get(d.substring(1, d.length() - 1));
                return bytes == null ? null : ProgramResource.fromBytes(Origin.unknown(), ProgramResource.Kind.CF, bytes, java.util.Collections.singleton(d));
            }
        });
        b.setMode(CompilationMode.DEBUG).setMinApiLevel(api).setProgramConsumer(new DexIndexedConsumer.ForwardingConsumer(null) {
            @Override public void accept(int index, ByteDataView data, Set<String> names, DiagnosticsHandler handler) {
                synchronized (out) { out.add(ByteBuffer.wrap(data.copyByteData())); }
            }
        });
        try {
            D8.run(b.build());
        } catch (com.android.tools.r8.CompilationFailedException e) {
            throw new Exception(wrong.length() > 0 ? wrong.toString() : String.valueOf(e.getMessage()), e);
        }
        return out;
    }

    /** Small changes to a class file, made in its table of constants. */
    static final class Patch {
        /** Sends System.exit to JavaLaunch.exit: the real one would end the process before the output has been read. */
        static byte[] exits(byte[] c) {
            try {
                return swap(c, "java/lang/System", "exit", "com/codr/app/javarun/JavaLaunch");
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        }

        /** Names JavaLaunch's IO instead of java.lang.IO. */
        static byte[] io(byte[] c) {
            byte[] from = "..java/lang/IO".getBytes(java.nio.charset.StandardCharsets.ISO_8859_1);
            from[0] = 0;
            from[1] = 12;
            byte[] to = "com/codr/app/javarun/IO".getBytes(java.nio.charset.StandardCharsets.ISO_8859_1);
            for (int i = 10; i + from.length < c.length; i++) {
                if (c[i - 1] != 1 || !java.util.Arrays.equals(from, java.util.Arrays.copyOfRange(c, i, i + from.length))) continue;
                ByteArrayOutputStream all = new ByteArrayOutputStream();
                all.write(c, 0, i);
                all.write(0); all.write(to.length);
                all.write(to, 0, to.length);
                all.write(c, i + from.length, c.length - i - from.length);
                return all.toByteArray();
            }
            return c;
        }

        private static byte[] swap(byte[] c, String owner, String method, String to) throws IOException {
            DataInputStream in = new DataInputStream(new java.io.ByteArrayInputStream(c));
            in.readInt(); in.readInt();
            int n = in.readUnsignedShort(), end;
            String[] text = new String[n];
            int[] tag = new int[n], a = new int[n], d = new int[n], at = new int[n];
            for (int i = 1; i < n; i++) {
                at[i] = c.length - in.available();
                tag[i] = in.readUnsignedByte();
                switch (tag[i]) {
                    case 1: text[i] = in.readUTF(); break;
                    case 3: case 4: in.readInt(); break;
                    case 5: case 6: in.readLong(); i++; break;
                    case 7: case 8: case 16: case 19: case 20: a[i] = in.readUnsignedShort(); break;
                    case 15: in.readUnsignedByte(); in.readUnsignedShort(); break;
                    default: a[i] = in.readUnsignedShort(); d[i] = in.readUnsignedShort();
                }
            }
            end = c.length - in.available();
            byte[] out = c.clone();
            boolean found = false;
            for (int i = 1; i < n; i++) {
                if (tag[i] != 10 || !owner.equals(text[a[a[i]]]) || !method.equals(text[a[d[i]]])) continue;
                found = true;
                out[at[i] + 1] = (byte) ((n + 1) >> 8);
                out[at[i] + 2] = (byte) (n + 1);
            }
            if (!found) return c;
            ByteArrayOutputStream all = new ByteArrayOutputStream();
            java.io.DataOutputStream w = new java.io.DataOutputStream(all);
            w.write(out, 0, 8);
            w.writeShort(n + 2);
            w.write(out, 10, end - 10);
            w.writeByte(1); w.writeUTF(to);      // n: the name
            w.writeByte(7); w.writeShort(n);     // n + 1: the class
            w.write(out, end, out.length - end);
            return all.toByteArray();
        }
    }
}
