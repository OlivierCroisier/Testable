package net.mokatech.testable.sample.orders;

import net.mokatech.testable.api.Testable;

import java.util.List;

/**
 * Records are testable: their methods are exposed, but not their fields, already readable through their accessors.
 * The type-use annotation makes OrderLine testable.
 */
@Testable
public record Order(String id, List<@Testable OrderLine> lines) {

    private int totalQuantity() {
        return lines.stream().mapToInt(OrderLine::getQuantity).sum();
    }

    /** The annotated return type makes Customer testable, and customer$() returns a TestableCustomer. */
    @Testable
    Customer customer() {
        return new Customer("C-" + id);
    }

    public List<@Testable OrderLine> orderLines() {
        return lines;
    }
}
