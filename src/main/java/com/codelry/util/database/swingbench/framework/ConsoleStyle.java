package com.codelry.util.database.swingbench.framework;

/**
 * ANSI colors for wizard and charbench output. Disabled when {@code NO_COLOR} is set
 * or {@code TERM} is {@code dumb}.
 */
public final class ConsoleStyle {
    private static final boolean ENABLED = System.getenv("NO_COLOR") == null
            && !"dumb".equalsIgnoreCase(System.getenv("TERM"));

    private ConsoleStyle() {
    }

    public static boolean enabled() {
        return ENABLED;
    }

    public static synchronized void println(String line) {
        System.out.println(line);
    }

    public static String bold(String text) {
        return paint("1", text);
    }

    public static String green(String text) {
        return paint("32", text);
    }

    public static String boldGreen(String text) {
        return paint("1;32", text);
    }

    public static String red(String text) {
        return paint("31", text);
    }

    public static String cyan(String text) {
        return paint("36", text);
    }

    public static String boldCyan(String text) {
        return paint("1;36", text);
    }

    private static String paint(String code, String text) {
        if (!ENABLED || text == null || text.isEmpty()) {
            return text;
        }
        return "\u001B[" + code + "m" + text + "\u001B[0m";
    }
}
