package net.mokatech.testable.sample.shapes;

public class Square extends Shape {

    private final double side;

    public Square(double side) {
        super("square");
        this.side = side;
    }

    @Override
    protected double area() {
        return side * side;
    }
}
