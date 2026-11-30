package net.mokatech.testable.sample.orders;

/** Made testable through the annotated return type of Order.customer(). */
public class Customer {

    private final String reference;

    public Customer(String reference) {
        this.reference = reference;
    }
}
