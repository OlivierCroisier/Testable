package net.mokatech.testable.sample.shapes;

import net.mokatech.testable.api.Testable;

@Testable
public class Drawing {

    /** Abstract classes can be made testable too. */
    @Testable
    private final Shape shape;

    public Drawing(Shape shape) {
        this.shape = shape;
    }
}
