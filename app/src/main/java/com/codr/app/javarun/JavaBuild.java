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

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Handle;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;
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

    /** So that a program with steps in it knows JavaSteps, which on a phone isn't there as a class file. */
    private void addSteps() {
        String name = Patch.HERE + "JavaSteps";
        if (library.containsKey(name)) return;
        ClassWriter w = new ClassWriter(0);
        w.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL, name, null, "java/lang/Object", null);
        for (String m : new String[]{"at:V", "yes:Z"})
            w.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | Opcodes.ACC_NATIVE, m.substring(0, m.indexOf(':')), "(ILjava/lang/String;Ljava/lang/String;[Ljava/lang/Object;)" + m.substring(m.length() - 1), null, null).visitEnd();
        w.visitEnd();
        library.put(name, w.toByteArray());
        for (int i = name.lastIndexOf('/'); i > 0; i = name.lastIndexOf('/', i - 1)) packages.add(name.substring(0, i));
    }

    /** The same program, telling JavaSteps about every line it does. */
    public Result compileWithSteps(String code) {
        JavaStepWriter[] writer = {null};
        Result plain = compile(code, writer, null, null);
        if (plain.classes == null || writer[0] == null) return plain;
        addSteps();
        for (int round = 0; round < 12; round++) {
            List<int[]> wrong = new ArrayList<>();
            Set<String> changing = new HashSet<>();
            Result r = compile(writer[0].write(), null, wrong, changing);
            if (r.classes != null) { r.warnings = plain.warnings; return r; }
            if (System.getenv("CODR_LOUD") != null) System.err.println(r.errors);
            if (!writer[0].drop(wrong, changing)) break;
        }
        plain.warnings += "This program can't be gone through step by step, so it just ran.\n";
        return plain;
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

    public Result compile(String code) { return compile(code, null, null, null); }

    /** [writer] gets the steps for this code; [wrong] the places of all errors, and [changing] the variables a lambda can't use. */
    private Result compile(String code, JavaStepWriter[] writer, List<int[]> wrong, Set<String> changing) {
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
        String whole = code;
        int[] count = {0};
        Compiler compiler = new Compiler(new Names(), DefaultErrorHandlingPolicies.proceedWithAllProblems(), options, r -> {
            CategorizedProblem[] all = r.getProblems();
            if (all != null) for (CategorizedProblem p : all) {
                if (wrong != null && p.isError()) wrong.add(new int[]{p.getSourceStart() - extra, p.getSourceEnd() + 1 - extra});
                if (changing != null && p.isError() && p.getMessage().contains("effectively final")) changing.add(p.getArguments()[0]);
                if (p.isError() ? count[0]++ < 6 : p.isWarning()) (p.isError() ? errors : warnings).append(describe(p, file, lines, extra));
            }
            if (!r.hasErrors()) for (ClassFile c : r.getClassFiles()) classes.put(new String(c.fileName()), c.getBytes());
        }, new DefaultProblemFactory(Locale.ENGLISH)) {
            @Override public void process(org.eclipse.jdt.internal.compiler.ast.CompilationUnitDeclaration unit, int i) {
                super.process(unit, i);
                if (writer == null || unit.compilationResult.hasErrors()) return;
                // the usual imports go in front again when it's compiled
                writer[0] = new JavaStepWriter(whole);
                writer[0].read(unit);
            }
        };
        // it would start a thread of its own to read ahead
        compiler.useSingleThread = true;
        compiler.compile(new ICompilationUnit[]{new CompilationUnit(code.toCharArray(), file, "UTF-8")});

        result.errors = errors.toString();
        result.warnings = warnings.toString();
        if (errors.length() > 0) return result;
        result.classes = new TreeMap<>();
        for (Map.Entry<String, byte[]> c : classes.entrySet()) {
            byte[] bytes = Patch.all(c.getValue());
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

    /** Small changes to a program's class files, so that they fit a phone. */
    static final class Patch {
        static final String HERE = "com/codr/app/javarun/";
        /** For trying it out on a computer: use Newer also where the library has the method. */
        static final boolean ALWAYS = System.getenv("CODR_NEWER") != null;
        private static final Map<String, List<java.lang.reflect.Method>> newer = new HashMap<>();
        private static final Map<String, Boolean> known = new HashMap<>();

        static {
            for (java.lang.reflect.Method m : Newer.class.getDeclaredMethods()) {
                if (!java.lang.reflect.Modifier.isPublic(m.getModifiers())) continue;
                List<java.lang.reflect.Method> same = newer.get(m.getName());
                if (same == null) newer.put(m.getName(), same = new ArrayList<>());
                same.add(m);
            }
        }

        static byte[] all(byte[] c) {
            ClassWriter to = new ClassWriter(0);
            new ClassReader(c).accept(new ClassRemapper(Opcodes.ASM9, to, new Remapper() {
                @Override public String map(String name) {
                    // java.lang.IO is JavaLaunch's
                    if (name.equals("java/lang/IO")) return HERE + "IO";
                    if (name.equals("java/util/HexFormat") && (ALWAYS || find(name) == null)) return HERE + "HexFormat";
                    return name;
                }
            }) {
                @Override public MethodVisitor visitMethod(int access, String name, String sign, String generic, String[] errors) {
                    return new MethodVisitor(Opcodes.ASM9, super.visitMethod(access, name, sign, generic, errors)) {
                        @Override public void visitMethodInsn(int op, String owner, String name, String sign, boolean isInterface) {
                            String s = op == Opcodes.INVOKESPECIAL ? null : there(op == Opcodes.INVOKESTATIC, owner, name, sign);
                            if (s == null) super.visitMethodInsn(op, owner, name, sign, isInterface);
                            else super.visitMethodInsn(Opcodes.INVOKESTATIC, s, name, now, false);
                        }

                        @Override public void visitInvokeDynamicInsn(String name, String sign, Handle how, Object... with) {
                            for (int i = 0; i < with.length; i++) {
                                if (!(with[i] instanceof Handle)) continue;
                                Handle h = (Handle) with[i];
                                if (h.getTag() == Opcodes.H_NEWINVOKESPECIAL || h.getTag() == Opcodes.H_INVOKESPECIAL || h.getTag() < Opcodes.H_INVOKEVIRTUAL) continue;
                                String s = there(h.getTag() == Opcodes.H_INVOKESTATIC, h.getOwner(), h.getName(), h.getDesc());
                                if (s != null) with[i] = new Handle(Opcodes.H_INVOKESTATIC, s, h.getName(), now, false);
                            }
                            super.visitInvokeDynamicInsn(name, sign, how, with);
                        }
                    };
                }
            }, 0);
            return to.toByteArray();
        }

        private static String now;

        /** The class to call instead, with the method's new description in now. Or null, when it's fine as it is. */
        private static String there(boolean isStatic, String owner, String name, String sign) {
            // the real one would end the process before the output has been read
            if (owner.equals("java/lang/System") && name.equals("exit")) { now = sign; return HERE + "JavaLaunch"; }
            List<java.lang.reflect.Method> some = owner.startsWith("java/") ? newer.get(name) : null;
            if (some == null) return null;
            Class<?> from = find(owner);
            if (from == null) return null;
            for (java.lang.reflect.Method m : some) {
                String s = Type.getMethodDescriptor(m);
                Class<?>[] takes = m.getParameterTypes();
                if (!isStatic) {
                    if (takes.length == 0 || !takes[0].isAssignableFrom(from) || !("(" + s.substring(1 + Type.getDescriptor(takes[0]).length())).equals(sign)) continue;
                    takes = java.util.Arrays.copyOfRange(takes, 1, takes.length);
                } else if (!s.equals(sign)) continue;
                String key = owner + name + sign;
                Boolean has = known.get(key);
                if (has == null) {
                    try { from.getMethod(name, takes); has = true; } catch (NoSuchMethodException | LinkageError e) { has = false; }
                    known.put(key, has);
                }
                if (has && !ALWAYS) return null;
                now = s;
                return HERE + "Newer";
            }
            return null;
        }

        private static Class<?> find(String name) {
            try { return Class.forName(name.replace('/', '.'), false, Patch.class.getClassLoader()); } catch (ClassNotFoundException | LinkageError e) { return null; }
        }
    }
}
