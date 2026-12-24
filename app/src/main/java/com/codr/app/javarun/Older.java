package com.codr.app.javarun;

/** What the Eclipse compiler needs and Android 13 and older don't have. build.gradle.kts sends its calls here. */
@SuppressWarnings("unused")
public final class Older {
    // Runtime.Version, as far as comparing "21" with "25" goes
    private final int feature;

    private Older(int feature) { this.feature = feature; }

    public static Older parse(String s) { return new Older(Integer.parseInt(s.split("[^0-9]", 2)[0])); }

    public int compareTo(Older o) { return Integer.compare(feature, o.feature); }

    @Override public String toString() { return "" + feature; }

    /** String.stripIndent, for text blocks. */
    public static String stripIndent(String s) {
        if (s.isEmpty()) return "";
        String[] lines = s.split("\r\n|\r|\n", -1);
        int least = Integer.MAX_VALUE;
        for (int i = 0; i < lines.length; i++) {
            int n = 0;
            while (n < lines[i].length() && Character.isWhitespace(lines[i].charAt(n))) n++;
            // blank lines don't count, except the last one, where the closing quotes are
            if (n < lines[i].length() || i == lines.length - 1) least = Math.min(least, n);
        }
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < lines.length; i++) {
            int end = lines[i].length();
            while (end > 0 && Character.isWhitespace(lines[i].charAt(end - 1))) end--;
            if (i > 0) out.append('\n');
            if (end > least) out.append(lines[i], least, end);
        }
        return out.toString();
    }

    /** String.translateEscapes. */
    public static String translateEscapes(String s) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c != '\\') { out.append(c); continue; }
            c = ++i < s.length() ? s.charAt(i) : 0;
            switch (c) {
                case 'b': out.append('\b'); break;
                case 'f': out.append('\f'); break;
                case 'n': out.append('\n'); break;
                case 'r': out.append('\r'); break;
                case 's': out.append(' '); break;
                case 't': out.append('\t'); break;
                case '\'': case '"': case '\\': out.append(c); break;
                case '\n': break;
                case '\r': if (i + 1 < s.length() && s.charAt(i + 1) == '\n') i++; break;
                default:
                    if (c < '0' || c > '7') throw new IllegalArgumentException("Invalid escape sequence: \\" + c);
                    int code = 0, most = c <= '3' ? 3 : 2;
                    for (int n = 0; n < most && i < s.length() && s.charAt(i) >= '0' && s.charAt(i) <= '7'; n++) code = code * 8 + s.charAt(i++) - '0';
                    i--;
                    out.append((char) code);
            }
        }
        return out.toString();
    }
}
