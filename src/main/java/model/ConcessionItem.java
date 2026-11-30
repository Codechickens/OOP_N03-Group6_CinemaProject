package model;

import java.util.Collection;
import java.util.Locale;

/** Fixed, server-controlled menu of drinks and snacks sold with a ticket. */
public enum ConcessionItem {
    COLA("COLA", "Cola", 25_000),
    PEPSI("PEPSI", "Pepsi", 25_000),
    POPCORN_CLASSIC("POPCORN_CLASSIC", "Popcorn (Traditional)", 35_000),
    POPCORN_CHEESE("POPCORN_CHEESE", "Popcorn (Cheese)", 45_000);

    private final String code;
    private final String name;
    private final double price;

    ConcessionItem(String code, String name, double price) {
        this.code = code;
        this.name = name;
        this.price = price;
    }

    public String getCode() { return code; }
    public String getName() { return name; }
    public double getPrice() { return price; }

    public static ConcessionItem fromCode(String code) {
        if (code == null || code.isBlank()) {
            return null;
        }
        String normalized = code.trim().toUpperCase(Locale.ROOT).replace(' ', '_');
        for (ConcessionItem item : values()) {
            if (item.code.equals(normalized)) {
                return item;
            }
        }
        return null;
    }

    /** Sums the line totals of a concession order; unknown/null lines are ignored. */
    public static double total(Collection<ConcessionLine> lines) {
        if (lines == null) {
            return 0;
        }
        return lines.stream()
                .filter(line -> line != null && line.item() != null)
                .mapToDouble(ConcessionLine::amount)
                .sum();
    }
}
