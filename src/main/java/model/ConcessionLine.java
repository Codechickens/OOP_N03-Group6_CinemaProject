package model;

/** One concession item and its quantity on an order. */
public record ConcessionLine(ConcessionItem item, int quantity) {
    public ConcessionLine {
        if (quantity < 0) {
            quantity = 0;
        }
    }

    public double amount() {
        return item == null ? 0 : item.getPrice() * quantity;
    }
}
