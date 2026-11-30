package net.mokatech.testable.sample.superclass;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CatTest {

    @Test
    void shouldExposeTheFieldsOfAnnotatedSuperclasses() {
        TestableCat cat = (TestableCat) new Cat("Felix");

        assertEquals("Felix", cat.name$$());
        assertEquals(24, cat.whiskers$$());
        assertEquals("cat", cat.type$$());
    }

}
