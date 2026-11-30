package net.mokatech.testable.sample.orders;

/** Made testable through the type-use annotation of Order. */
public class OrderLine {

    private final String product;
    private final int quantity;

    public OrderLine(String product, int quantity) {
        this.product = product;
        this.quantity = quantity;
    }

    public int getQuantity() {
        return quantity;
    }
}
