package net.mokatech.testable.sample.lombok;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class PizzaTest {

    @Test
    void shouldExposeTheMembersOfTheSourceAlongsideLombok() {
        // Lombok still works
        Pizza pizza = Pizza.builder().name("Margherita").diameter(30).build();
        assertEquals("Margherita", pizza.getName());

        TestablePizza testablePizza = (TestablePizza) pizza;
        assertEquals("Margherita", testablePizza.name$$());
        assertEquals(30, testablePizza.diameter$$());
        assertEquals("Margherita (30 cm)", testablePizza.describe$());
    }

    @Test
    void shouldNotExposeTheMethodsUsingTypesGeneratedByLombok() {
        // Its return type PizzaBuilder only exists in Lombok's in-memory rewriting of the class
        assertFalse(Arrays.stream(TestablePizza.class.getMethods()).map(Method::getName).anyMatch("toBuilder$"::equals));
    }

}
