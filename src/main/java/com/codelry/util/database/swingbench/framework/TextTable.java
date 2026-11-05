package com.codelry.util.database.swingbench.framework;

import java.util.List;

/** Two-column ASCII table in the Swingbench wizard style. */
public final class TextTable {
    private TextTable() {
    }

    public static void print(String title, List<String[]> rows) {
        int c1 = "Description".length();
        int c2 = "Value".length();
        for (String[] row : rows) {
            c1 = Math.max(c1, row[0].length());
            c2 = Math.max(c2, row[1].length());
        }
        String rule = "+" + "-".repeat(c1 + 2) + "+" + "-".repeat(c2 + 2) + "+";
        ConsoleStyle.println("");
        ConsoleStyle.println(ConsoleStyle.boldCyan(title));
        ConsoleStyle.println(ConsoleStyle.cyan(rule));
        ConsoleStyle.println(ConsoleStyle.cyan("| ")
                + ConsoleStyle.bold(pad("Description", c1))
                + ConsoleStyle.cyan(" | ")
                + ConsoleStyle.bold(pad("Value", c2))
                + ConsoleStyle.cyan(" |"));
        ConsoleStyle.println(ConsoleStyle.cyan(rule));
        for (String[] row : rows) {
            ConsoleStyle.println(ConsoleStyle.cyan("| ")
                    + pad(row[0], c1)
                    + ConsoleStyle.cyan(" | ")
                    + ConsoleStyle.green(pad(row[1], c2))
                    + ConsoleStyle.cyan(" |"));
        }
        ConsoleStyle.println(ConsoleStyle.cyan(rule));
    }

    private static String pad(String value, int width) {
        if (value.length() >= width) {
            return value;
        }
        return value + " ".repeat(width - value.length());
    }
}
