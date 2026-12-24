package com.codr.app.javarun;

/** java.util.HexFormat, for phones without it. */
public final class HexFormat {
    private final String between, prefix, suffix, digits;

    private HexFormat(String between, String prefix, String suffix, boolean upper) {
        this.between = between;
        this.prefix = prefix;
        this.suffix = suffix;
        digits = upper ? "0123456789ABCDEF" : "0123456789abcdef";
    }

    public static HexFormat of() { return new HexFormat("", "", "", false); }
    public static HexFormat ofDelimiter(String d) { return new HexFormat(d, "", "", false); }
    public HexFormat withDelimiter(String d) { return new HexFormat(d, prefix, suffix, isUpperCase()); }
    public HexFormat withPrefix(String p) { return new HexFormat(between, p, suffix, isUpperCase()); }
    public HexFormat withSuffix(String s) { return new HexFormat(between, prefix, s, isUpperCase()); }
    public HexFormat withUpperCase() { return new HexFormat(between, prefix, suffix, true); }
    public HexFormat withLowerCase() { return new HexFormat(between, prefix, suffix, false); }
    public boolean isUpperCase() { return digits.charAt(10) == 'A'; }

    public String formatHex(byte[] b) { return formatHex(b, 0, b.length); }

    public String formatHex(byte[] b, int from, int to) {
        StringBuilder s = new StringBuilder();
        for (int i = from; i < to; i++) s.append(i > from ? between : "").append(prefix).append(toHexDigits(b[i])).append(suffix);
        return s.toString();
    }

    public byte[] parseHex(CharSequence text) {
        String s = text.toString();
        if (s.isEmpty()) return new byte[0];
        int one = prefix.length() + 2 + suffix.length(), step = one + between.length();
        if ((s.length() + between.length()) % step != 0) throw new IllegalArgumentException("found: " + s.length() + " characters, which doesn't fit");
        byte[] b = new byte[(s.length() + between.length()) / step];
        for (int i = 0; i < b.length; i++) {
            String part = s.substring(i * step, i * step + one);
            if (!part.startsWith(prefix) || !part.endsWith(suffix) || i > 0 && !s.startsWith(between, i * step - between.length())) throw new IllegalArgumentException("not in this format: " + part);
            b[i] = (byte) fromHexDigits(part.substring(prefix.length(), prefix.length() + 2));
        }
        return b;
    }

    private String digits(long v, int n) {
        char[] c = new char[n];
        for (int i = n - 1; i >= 0; i--, v >>>= 4) c[i] = digits.charAt((int) (v & 15));
        return new String(c);
    }

    public String toHexDigits(byte v) { return digits(v, 2); }
    public String toHexDigits(char v) { return digits(v, 4); }
    public String toHexDigits(short v) { return digits(v, 4); }
    public String toHexDigits(int v) { return digits(v, 8); }
    public String toHexDigits(long v) { return digits(v, 16); }
    public String toHexDigits(long v, int n) { return digits(v, n); }
    public static boolean isHexDigit(int c) { return c < 128 && Character.digit(c, 16) >= 0; }

    public static int fromHexDigit(int c) {
        if (!isHexDigit(c)) throw new NumberFormatException("not a hexadecimal digit: \"" + (char) c + "\"");
        return Character.digit(c, 16);
    }

    public static int fromHexDigits(CharSequence s) { return (int) fromHexDigitsToLong(s); }

    public static long fromHexDigitsToLong(CharSequence s) {
        long v = 0;
        for (int i = 0; i < s.length(); i++) v = v << 4 | fromHexDigit(s.charAt(i));
        return v;
    }
}
