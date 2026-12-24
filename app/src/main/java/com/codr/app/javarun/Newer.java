package com.codr.app.javarun;

import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;
import java.util.regex.*;
import java.util.stream.*;

/**
 * Parts of Java's library that came after Android 13, for phones that don't have them. JavaBuild sends a program's calls here
 * when its phone lacks the method: x.name(a) becomes Newer.name(x, a), and a static X.name(a) becomes Newer.name(a).
 * So nothing in here may use a newer method itself.
 */
@SuppressWarnings({"unchecked", "rawtypes", "OptionalUsedAsFieldOrParameterType"})
public final class Newer {
    private Newer() {}

    // ---- text

    public static String formatted(String s, Object[] a) { return String.format(s, a); }
    public static String stripIndent(String s) { return Older.stripIndent(s); }
    public static String translateEscapes(String s) { return Older.translateEscapes(s); }
    public static Object transform(String s, Function f) { return f.apply(s); }
    public static boolean isEmpty(CharSequence s) { return s.length() == 0; }
    public static int compareTo(StringBuilder a, StringBuilder b) { return a.toString().compareTo(b.toString()); }

    public static String indent(String s, int n) {
        if (s.isEmpty()) return "";
        StringBuilder out = new StringBuilder();
        for (String line : s.split("\r\n|\r|\n", -1)) {
            int from = 0;
            while (n < 0 && from < -n && from < line.length() && Character.isWhitespace(line.charAt(from))) from++;
            for (int i = 0; i < n; i++) out.append(' ');
            out.append(line, from, line.length()).append('\n');
        }
        // a line end at the end doesn't start another line
        if (s.endsWith("\n") || s.endsWith("\r")) out.setLength(out.length() - 1 - Math.max(n, 0));
        return out.toString();
    }

    public static Stream tokens(Scanner s) {
        return stream(new Iterator<String>() {
            public boolean hasNext() { return s.hasNext(); }
            public String next() { return s.next(); }
        }, s::close);
    }

    public static Stream findAll(Scanner s, String p) { return findAll(s, Pattern.compile(p)); }

    public static Stream findAll(Scanner s, Pattern p) {
        List<MatchResult> all = new ArrayList<>();
        while (s.findWithinHorizon(p, 0) != null) all.add(s.match());
        return all.stream();
    }

    public static Stream results(Matcher m) {
        List<MatchResult> all = new ArrayList<>();
        m.reset();
        while (m.find()) all.add(m.toMatchResult());
        return all.stream();
    }

    public static String replaceAll(Matcher m, Function f) { return replace(m, f, false); }
    public static String replaceFirst(Matcher m, Function f) { return replace(m, f, true); }

    private static String replace(Matcher m, Function f, boolean once) {
        m.reset();
        StringBuffer out = new StringBuffer();
        while (m.find()) {
            m.appendReplacement(out, (String) f.apply(m));
            if (once) break;
        }
        return m.appendTail(out).toString();
    }

    public static Matcher appendReplacement(Matcher m, StringBuilder to, String with) {
        StringBuffer b = new StringBuffer();
        m.appendReplacement(b, with);
        to.append(b);
        return m;
    }

    public static StringBuilder appendTail(Matcher m, StringBuilder to) {
        StringBuffer b = new StringBuffer();
        m.appendTail(b);
        return to.append(b);
    }

    public static Predicate asMatchPredicate(Pattern p) { return s -> p.matcher((String) s).matches(); }
    public static Locale of(String language) { return new Locale(language); }
    public static Locale of(String language, String country) { return new Locale(language, country); }
    public static Locale of(String language, String country, String variant) { return new Locale(language, country, variant); }

    // ---- lists, sets and maps

    private static void some(Collection c) { if (c.isEmpty()) throw new NoSuchElementException(); }

    public static Object getFirst(List l) { some(l); return l.get(0); }
    public static Object getLast(List l) { some(l); return l.get(l.size() - 1); }
    public static Object removeFirst(List l) { some(l); return l.remove(0); }
    public static Object removeLast(List l) { some(l); return l.remove(l.size() - 1); }
    public static void addFirst(List l, Object x) { l.add(0, x); }
    public static void addLast(List l, Object x) { l.add(x); }
    public static Object getFirst(SortedSet s) { return s.first(); }
    public static Object getLast(SortedSet s) { return s.last(); }
    public static Object getFirst(LinkedHashSet s) { return s.iterator().next(); }
    public static Object getLast(LinkedHashSet s) { some(s); Object last = null; for (Object x : s) last = x; return last; }
    public static Object removeFirst(LinkedHashSet s) { Object x = getFirst(s); s.remove(x); return x; }
    public static Object removeLast(LinkedHashSet s) { Object x = getLast(s); s.remove(x); return x; }
    public static Object removeFirst(NavigableSet s) { some(s); return s.pollFirst(); }
    public static Object removeLast(NavigableSet s) { some(s); return s.pollLast(); }
    public static NavigableSet reversed(NavigableSet s) { return s.descendingSet(); }
    public static NavigableMap reversed(NavigableMap m) { return m.descendingMap(); }

    /** The same list, seen from the other end. */
    public static List reversed(List l) {
        return new AbstractList() {
            @Override public int size() { return l.size(); }
            @Override public Object get(int i) { return l.get(at(i)); }
            @Override public Object set(int i, Object x) { return l.set(at(i), x); }
            @Override public Object remove(int i) { return l.remove(at(i)); }
            @Override public void add(int i, Object x) {
                if (i < 0 || i > l.size()) throw new IndexOutOfBoundsException("Index: " + i + ", Size: " + l.size());
                l.add(l.size() - i, x);
            }
            private int at(int i) {
                if (i < 0 || i >= l.size()) throw new IndexOutOfBoundsException("Index " + i + " out of bounds for length " + l.size());
                return l.size() - 1 - i;
            }
        };
    }

    public static Map.Entry firstEntry(LinkedHashMap m) {
        return m.isEmpty() ? null : new AbstractMap.SimpleImmutableEntry((Map.Entry) m.entrySet().iterator().next());
    }

    public static Map.Entry lastEntry(LinkedHashMap m) {
        Map.Entry last = null;
        for (Object e : m.entrySet()) last = (Map.Entry) e;
        return last == null ? null : new AbstractMap.SimpleImmutableEntry(last);
    }

    public static Map.Entry pollFirstEntry(LinkedHashMap m) { Map.Entry e = firstEntry(m); if (e != null) m.remove(e.getKey()); return e; }
    public static Map.Entry pollLastEntry(LinkedHashMap m) { Map.Entry e = lastEntry(m); if (e != null) m.remove(e.getKey()); return e; }
    public static HashMap newHashMap(int n) { return new HashMap((int) Math.ceil(n / 0.75)); }
    public static HashSet newHashSet(int n) { return new HashSet((int) Math.ceil(n / 0.75)); }
    public static LinkedHashMap newLinkedHashMap(int n) { return new LinkedHashMap((int) Math.ceil(n / 0.75)); }
    public static LinkedHashSet newLinkedHashSet(int n) { return new LinkedHashSet((int) Math.ceil(n / 0.75)); }

    // ---- streams

    private static Stream stream(Iterator i, Runnable close) {
        return (Stream) StreamSupport.stream(Spliterators.spliteratorUnknownSize(i, Spliterator.ORDERED), false).onClose(close);
    }

    /** Gives values as long as they pass. */
    private static final class While implements Iterator {
        private final Iterator from;
        private final Predicate test;
        private Object next;
        private boolean ready, over;

        While(Iterator from, Predicate test) { this.from = from; this.test = test; }

        @Override public boolean hasNext() {
            if (ready || over) return ready;
            if (from.hasNext()) ready = test.test(next = from.next());
            over = !ready;
            return ready;
        }

        @Override public Object next() {
            if (!hasNext()) throw new NoSuchElementException();
            ready = false;
            return next;
        }
    }

    private static Predicate after(Predicate p) {
        boolean[] open = {false};
        return x -> open[0] || (open[0] = !p.test(x));
    }

    public static List toList(Stream s) { return Collections.unmodifiableList(new ArrayList(Arrays.asList(s.toArray()))); }
    public static Stream takeWhile(Stream s, Predicate p) { return stream(new While(s.iterator(), p), s::close); }
    public static Stream dropWhile(Stream s, Predicate p) { return ((Stream) s.sequential()).filter(after(p)); }
    public static Stream iterate(Object first, Predicate go, UnaryOperator next) { return stream(new While(Stream.iterate(first, next).iterator(), go), () -> {}); }
    public static Stream ofNullable(Object x) { return x == null ? Stream.empty() : Stream.of(x); }

    private static List many(BiConsumer f, Object x) {
        List out = new ArrayList();
        f.accept(x, (Consumer) out::add);
        return out;
    }

    public static Stream mapMulti(Stream s, BiConsumer f) { return s.flatMap(x -> many(f, x).stream()); }

    public static IntStream mapMultiToInt(Stream s, BiConsumer f) {
        return s.flatMapToInt(x -> { IntStream.Builder b = IntStream.builder(); f.accept(x, (IntConsumer) b::add); return b.build(); });
    }

    public static DoubleStream mapMultiToDouble(Stream s, BiConsumer f) {
        return s.flatMapToDouble(x -> { DoubleStream.Builder b = DoubleStream.builder(); f.accept(x, (DoubleConsumer) b::add); return b.build(); });
    }

    public static IntStream takeWhile(IntStream s, IntPredicate p) { return takeWhile(s.boxed(), x -> p.test((Integer) x)).mapToInt(x -> (Integer) x); }
    public static IntStream dropWhile(IntStream s, IntPredicate p) { return dropWhile(s.boxed(), x -> p.test((Integer) x)).mapToInt(x -> (Integer) x); }
    public static LongStream takeWhile(LongStream s, LongPredicate p) { return takeWhile(s.boxed(), x -> p.test((Long) x)).mapToLong(x -> (Long) x); }
    public static LongStream dropWhile(LongStream s, LongPredicate p) { return dropWhile(s.boxed(), x -> p.test((Long) x)).mapToLong(x -> (Long) x); }
    public static DoubleStream takeWhile(DoubleStream s, DoublePredicate p) { return takeWhile(s.boxed(), x -> p.test((Double) x)).mapToDouble(x -> (Double) x); }
    public static DoubleStream dropWhile(DoubleStream s, DoublePredicate p) { return dropWhile(s.boxed(), x -> p.test((Double) x)).mapToDouble(x -> (Double) x); }
    public static IntStream iterate(int first, IntPredicate go, IntUnaryOperator next) { return takeWhile(IntStream.iterate(first, next), go); }
    public static LongStream iterate(long first, LongPredicate go, LongUnaryOperator next) { return takeWhile(LongStream.iterate(first, next), go); }
    public static DoubleStream iterate(double first, DoublePredicate go, DoubleUnaryOperator next) { return takeWhile(DoubleStream.iterate(first, next), go); }

    public static Collector teeing(Collector a, Collector b, BiFunction both) {
        return Collector.of(() -> new Object[]{a.supplier().get(), b.supplier().get()},
            (Object[] two, Object x) -> { a.accumulator().accept(two[0], x); b.accumulator().accept(two[1], x); },
            (p, q) -> new Object[]{a.combiner().apply(p[0], q[0]), b.combiner().apply(p[1], q[1])},
            two -> both.apply(a.finisher().apply(two[0]), b.finisher().apply(two[1])));
    }

    // ---- threads and time

    public static long threadId(Thread t) { return t.getId(); }
    public static boolean isVirtual(Thread t) { return false; }

    public static Object resultNow(Future f) {
        if (!f.isDone()) throw new IllegalStateException("Task has not completed");
        if (f.isCancelled()) throw new IllegalStateException("Task was cancelled");
        try { return f.get(); } catch (ExecutionException e) { throw new IllegalStateException("Task completed with exception"); } catch (InterruptedException e) { throw new IllegalStateException(e); }
    }

    public static Throwable exceptionNow(Future f) {
        if (!f.isDone()) throw new IllegalStateException("Task has not completed");
        if (f.isCancelled()) throw new IllegalStateException("Task was cancelled");
        try { f.get(); } catch (ExecutionException e) { return e.getCause(); } catch (InterruptedException e) { throw new IllegalStateException(e); }
        throw new IllegalStateException("Task completed with a result");
    }

    public static CompletableFuture exceptionallyCompose(CompletableFuture f, Function g) {
        return f.handle((x, e) -> e == null ? f : g.apply(e)).thenCompose(x -> (CompletionStage) x);
    }

    public static Stream datesUntil(java.time.LocalDate from, java.time.LocalDate to) {
        long n = to.toEpochDay() - from.toEpochDay();
        if (n < 0) throw new IllegalArgumentException(to + " < " + from);
        return LongStream.range(0, n).mapToObj(from::plusDays);
    }

    public static java.time.LocalDate ofInstant(java.time.Instant i, java.time.ZoneId z) { return i.atZone(z).toLocalDate(); }
}
