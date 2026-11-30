package net.mokatech.testable.sample.orders;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class OrderTest {

    private final Order order = new Order("42", List.of(new OrderLine("pen", 2), new OrderLine("ink", 3)));

    // Records are final: javac rejects a direct cast to an interface they do not implement at compile time, hence the cast through Object
    @Test
    void shouldCallRecordMethods() {
        assertEquals(5, ((TestableOrder) (Object) order).totalQuantity$());
    }

    @Test
    void shouldNotExposeRecordFieldsAndAccessors() {
        Set<String> methods = Arrays.stream(TestableOrder.class.getDeclaredMethods())
                                    .map(method -> method.getName())
                                    .collect(Collectors.toSet());

        assertFalse(methods.contains("id$$"));
        assertFalse(methods.contains("lines$$"));
        assertFalse(methods.contains("id$"));
        assertFalse(methods.contains("lines$"));
    }

    @Test
    void shouldMakeTypeUseAnnotatedTypesTestable() {
        TestableOrderLine line = (TestableOrderLine) order.lines().get(0);
        assertEquals("pen", line.product$$());
        assertEquals(2, line.quantity$$());
    }

    @Test
    void shouldReturnTheTestableInterfaceOfAnnotatedReturnTypes() {
        TestableCustomer customer = ((TestableOrder) (Object) order).customer$();
        assertEquals("C-42", customer.reference$$());
    }

}
