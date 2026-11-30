package net.mokatech.testable.sample.superclass;

import net.mokatech.testable.api.Testable;

/** Opts its superclass in: Feline becomes testable, and TestableCat extends TestableFeline, which extends TestableAnimal. */
@Testable
public class Cat extends @Testable Feline {

    private String name;

    public Cat(String name) {
        super("cat");
        this.name = name;
    }
}
