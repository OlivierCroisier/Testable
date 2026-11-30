package net.mokatech.testable.sample.shapes;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DrawingTest {

    @Test
    void shouldExposeAbstractClassesThroughTheirSubclassInstances() {
        TestableShape shape = ((TestableDrawing) new Drawing(new Square(2))).shape$$();

        assertEquals("square", shape.name$$());
        assertEquals("square of area 4.0", shape.describe$());
    }

    @Test
    void shouldNotExposeAbstractMethods() {
        assertThrows(NoSuchMethodException.class, () -> TestableShape.class.getMethod("area$"));
    }

}
