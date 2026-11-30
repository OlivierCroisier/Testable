package net.mokatech.testable.sample.shapes;

/** Made testable through the field of Drawing: its abstract methods are not exposed. */
public abstract class Shape {

    private final String name;

    protected Shape(String name) {
        this.name = name;
    }

    protected abstract double area();

    String describe() {
        return name + " of area " + area();
    }
}
