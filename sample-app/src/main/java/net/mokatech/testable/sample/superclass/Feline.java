package net.mokatech.testable.sample.superclass;

/** Not annotated: made testable by the extends clause of Cat. */
public class Feline extends Animal {

    private int whiskers = 24;

    public Feline(String type) {
        super(type);
    }
}
