package net.mokatech.testable;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.annotation.processing.AbstractProcessor;
import javax.annotation.processing.RoundEnvironment;
import javax.annotation.processing.SupportedAnnotationTypes;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.Element;
import javax.lang.model.element.TypeElement;
import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;
import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TestableAnnotationProcessorTest {

    @TempDir
    Path output;

    /** Where the application is compiled with its own processors, for the tests involving them. */
    @TempDir
    Path application;

    // ------------------------------------------------------------------------
    // Testable classes
    // ------------------------------------------------------------------------

    @Test
    void shouldExposeNonStaticFieldsAndMethodsWhateverTheirVisibility() {
        compile(source("p/Foo.java", """
                package p;
                import net.mokatech.testable.api.Testable;
                @Testable
                public class Foo {
                    private int a;
                    int b;
                    protected String c;
                    public long d;
                    private static int ignoredStatic;
                    private int add(int x, int y) { return x + y; }
                    void packageMethod() {}
                    protected String protectedMethod() { return c; }
                    public String publicMethod() { return c; }
                    private static void ignoredStaticMethod() {}
                }
                """)).assertNoErrors();

        String foo = generated("p.TestableFoo");
        assertContains(foo, "int a$$();", "int b$$();", "java.lang.String c$$();", "long d$$();",
                       "int add$(int x, int y);", "void packageMethod$();", "java.lang.String protectedMethod$();", "java.lang.String publicMethod$();");
        assertNotContains(foo, "ignoredStatic");
    }

    @Test
    void shouldNotExposeAbstractMethods() {
        compile(source("p/Shape.java", """
                package p;
                import net.mokatech.testable.api.Testable;
                @Testable
                public abstract class Shape {
                    private String name;
                    protected abstract double area();
                    String describe() { return name + area(); }
                }
                """)).assertNoErrors();

        String shape = generated("p.TestableShape");
        assertContains(shape, "java.lang.String name$$();", "java.lang.String describe$();");
        assertNotContains(shape, "area");
    }

    @Test
    void shouldNotExposeTheAccessorsAndObjectMethodsOfRecords() {
        compile(source("p/Point.java", """
                package p;
                import net.mokatech.testable.api.Testable;
                @Testable
                public record Point(int x, int y) {
                    public int y() { return y; }
                    private int sum() { return x + y; }
                    @Override public String toString() { return "point"; }
                }
                """)).assertNoErrors();

        String point = generated("p.TestablePoint");
        // The language model cannot tell them from the implicit ones: left out even when explicit (they are public anyway)
        assertContains(point, "int sum$();");
        assertNotContains(point, "x$$", "y$$", "x$()", "y$()", "equals", "hashCode", "toString");
    }

    @Test
    void shouldMakeTheTypesOfAnnotatedRecordComponentsTestable() {
        compile(source("p/Order.java", """
                package p;
                import net.mokatech.testable.api.Testable;
                import java.util.List;
                @Testable
                public record Order(@Testable Customer customer, List<@Testable Line> lines) {}
                """),
                source("p/Customer.java", "package p; public class Customer { private String name; }"),
                source("p/Line.java", "package p; public class Line { private int quantity; }")).assertNoErrors();

        assertContains(generated("p.TestableCustomer"), "java.lang.String name$$();");
        assertContains(generated("p.TestableLine"), "int quantity$$();");
    }

    @Test
    void shouldExposeEnums() {
        compile(source("p/Color.java", """
                package p;
                import net.mokatech.testable.api.Testable;
                @Testable
                public enum Color {
                    RED("#F00"), BLUE("#00F") { @Override public String toString() { return "blue"; } };
                    private final String hex;
                    Color(String hex) { this.hex = hex; }
                    private String lower() { return hex.toLowerCase(); }
                }
                """)).assertNoErrors();

        String color = generated("p.TestableColor");
        assertContains(color, "java.lang.String hex$$();", "java.lang.String lower$();");
        assertNotContains(color, "values", "valueOf", "toString");
    }

    @Test
    void shouldMakeTopLevelClassesOfPackagesTestable() {
        compile(source("p/package-info.java", """
                @Testable
                package p;
                import net.mokatech.testable.api.Testable;
                """),
                source("p/Foo.java", """
                        package p;
                        public class Foo {
                            private int a;
                            public static class Nested { private int b; }
                        }
                        """),
                source("p/Kind.java", "package p; public enum Kind { A; private int c; }"),
                source("p/Api.java", "package p; public interface Api {}")).assertNoErrors();

        assertContains(generated("p.TestableFoo"), "int a$$();");
        assertContains(generated("p.TestableKind"), "int c$$();");
        assertFalse(exists("p.TestableFoo$Nested"));
        assertFalse(exists("p.TestableApi"));
    }

    @Test
    void shouldNameInterfacesOfStaticNestedClassesAfterTheirBinaryName() {
        compile(source("p/Outer.java", """
                package p;
                import net.mokatech.testable.api.Testable;
                public class Outer {
                    @Testable
                    public static class Node { private int value; }
                    @Testable
                    record Pair(int a) { private int twice() { return 2 * a; } }
                }
                """)).assertNoErrors();

        assertContains(generated("p.TestableOuter$Node"), "public interface TestableOuter$Node", "@net.mokatech.testable.api.TestableInterface(\"p.Outer$Node\")");
        assertContains(generated("p.TestableOuter$Pair"), "int twice$();");
    }

    @Test
    void shouldKeepTheTypeParametersOfGenericClasses() {
        compile(source("p/Box.java", """
                package p;
                import net.mokatech.testable.api.Testable;
                import java.util.List;
                @Testable
                public class Box<T extends Comparable<T>, V> {
                    private T value;
                    private List<? extends V> values;
                    private <R extends Comparable<R>> R max(List<R> list) { return null; }
                }
                """)).assertNoErrors();

        assertContains(generated("p.TestableBox"),
                       "public interface TestableBox<T extends java.lang.Comparable<T>, V>",
                       "T value$$();",
                       "java.util.List<? extends V> values$$();",
                       "<R extends java.lang.Comparable<R>> R max$(java.util.List<R> list);");
    }

    @Test
    void shouldReportGeneratedInterfacesOnlyInVerboseMode() {
        JavaFileObject foo = source("p/Foo.java", "package p; import net.mokatech.testable.api.Testable; @Testable public class Foo { private int a; }");

        assertFalse(compile(foo).has(Diagnostic.Kind.NOTE, "Generated p.TestableFoo"));
        assertTrue(compile(List.of("-Atestable.verbose"), foo).has(Diagnostic.Kind.NOTE, "Generated p.TestableFoo"));
    }

    @Test
    void shouldIgnoreInaccessibleTypes() {
        Compilation compilation = compile(source("p/Vault.java", """
                package p;
                import net.mokatech.testable.api.Testable;
                @Testable
                public class Vault {
                    private Secret secret;
                    private String open(Secret secret) { return ""; }
                    private static class Secret {}
                }
                """));
        compilation.assertNoErrors();

        assertNotContains(generated("p.TestableVault"), "secret$$", "open$");
        assertTrue(compilation.has(Diagnostic.Kind.NOTE, "Field type p.Vault.Secret is not accessible"));
    }

    // ------------------------------------------------------------------------
    // Inheritance
    // ------------------------------------------------------------------------

    @Test
    void shouldExtendTheInterfaceOfTheTestableDirectSuperclass() {
        Compilation compilation = compile(source("p/Animal.java", """
                package p;
                import net.mokatech.testable.api.Testable;
                @Testable
                public class Animal<T> {
                    private T food;
                    private String name;
                    protected String sound() { return "..."; }
                }
                """),
                source("p/Dog.java", """
                        package p;
                        import net.mokatech.testable.api.Testable;
                        @Testable
                        public class Dog extends Animal<String> {
                            private String name;
                            @Override protected String sound() { return "Woof"; }
                            private String bark() { return "Woof!"; }
                        }
                        """));
        compilation.assertNoErrors();

        String dog = generated("p.TestableDog");
        assertContains(dog, "public interface TestableDog extends p.TestableAnimal<java.lang.String> {",
                       // Same type as the hidden field: redeclared, the subclass's field wins
                       "java.lang.String name$$();",
                       "java.lang.String bark$();");
        // Overrides are reached through the inherited interface method
        assertNotContains(dog, "sound$", "food$$");
        assertTrue(compilation.has(Diagnostic.Kind.WARNING, "Field hides an inherited field of the same type"));
    }

    @Test
    void shouldReportSuperclassesWithInaccessibleTypeArguments() {
        Compilation compilation = compile(source("p/Animal.java", "package p; import net.mokatech.testable.api.Testable; @Testable public class Animal<T> { private T food; }"),
                source("p/Box.java", "package p; public class Box<T> { private T content; }"),
                // Nested classes can use the private classes of their enclosing class, which their interface cannot
                source("p/Outer.java", """
                        package p;
                        import net.mokatech.testable.api.Testable;
                        public class Outer {
                            private static class Secret {}
                            @Testable
                            public static class Dog extends Animal<Secret> {}
                            @Testable
                            public static class Cat extends @Testable Box<Secret> {}
                        }
                        """));

        assertTrue(compilation.has(Diagnostic.Kind.WARNING, "The type arguments of the superclass are not accessible"));
        compilation.assertError("p.Outer", "The type arguments of the superclass are not accessible", 8);
        assertContains(generated("p.TestableOuter$Dog"), "public interface TestableOuter$Dog {");
    }

    @Test
    void shouldMakeAnnotatedSuperclassesTestable() {
        compile(source("p/Animal.java", "package p; public class Animal { private String type; }"),
                source("p/Mammal.java", "package p; import net.mokatech.testable.api.Testable; public class Mammal<F> extends @Testable Animal { private F food; }"),
                source("p/Dog.java", """
                        package p;
                        import net.mokatech.testable.api.Testable;
                        @Testable
                        public class Dog extends @Testable Mammal<String> {
                            private String name;
                        }
                        """)).assertNoErrors();

        // Opt-ins are followed from class to class, and generic superclasses are allowed
        assertContains(generated("p.TestableDog"), "public interface TestableDog extends p.TestableMammal<java.lang.String> {");
        assertContains(generated("p.TestableMammal"), "public interface TestableMammal<F> extends p.TestableAnimal {", "F food$$();");
        assertContains(generated("p.TestableAnimal"), "java.lang.String type$$();");
    }

    @Test
    void shouldRejectSuperclassesThatCannotBeMadeTestable() {
        Compilation compilation = compile(source("p/Foo.java", """
                package p;
                import net.mokatech.testable.api.Testable;
                import java.util.ArrayList;
                @Testable
                public class Foo extends @Testable ArrayList<String> {}
                """),
                source("p/Bar.java", """
                        package p;
                        import net.mokatech.testable.api.Testable;
                        @Testable
                        public class Bar extends Box<@Testable Foo> {}
                        """),
                source("p/Box.java", "package p; public class Box<T> {}"),
                source("p/Baz.java", """
                        package p;
                        import net.mokatech.testable.api.Testable;
                        @Testable
                        public class Baz extends Outer.@Testable Inner {}
                        """),
                source("p/Outer.java", "package p; public class Outer { public class Inner {} }"));

        compilation.assertError("p.Foo", "classes of the JDK cannot be made testable through an extends clause", 5);
        compilation.assertError("p.Bar", "only allowed on", 4);
        compilation.assertError("p.Baz", "inner (non-static nested) classes cannot be made testable through an extends clause", 4);
    }

    @Test
    void shouldWarnAboutAnnotatedSuperclassesOfClassesThatAreNotTestable() {
        Compilation compilation = compile(source("p/Base.java", "package p; public class Base {}"),
                                          source("p/Plain.java", "package p; import net.mokatech.testable.api.Testable; public class Plain extends @Testable Base {}"));
        compilation.assertNoErrors();

        assertTrue(compilation.has(Diagnostic.Kind.WARNING, "@Testable is ignored on the superclass of classes that are not testable"));
        assertFalse(exists("p.TestableBase"));
    }

    @Test
    void shouldNotExtendTheInterfacesOfSuperclassesThatAreNotTestable() {
        compile(source("p/Base.java", "package p; public class Base { private int id; }"),
                source("p/Child.java", "package p; import net.mokatech.testable.api.Testable; @Testable public class Child extends Base { private int age; }"),
                source("p/Animal.java", "package p; import net.mokatech.testable.api.Testable; @Testable public class Animal { private String type; }"),
                source("p/Mammal.java", "package p; public class Mammal extends Animal { private int legs; }"),
                source("p/Dog.java", "package p; import net.mokatech.testable.api.Testable; @Testable public class Dog extends Mammal { private String name; }"))
                .assertNoErrors();

        assertContains(generated("p.TestableChild"), "public interface TestableChild {");
        assertFalse(exists("p.TestableBase"));
        // Only the direct superclass counts: a superclass that is not testable breaks the chain
        assertContains(generated("p.TestableDog"), "public interface TestableDog {");
        assertFalse(exists("p.TestableMammal"));
    }

    @Test
    void shouldIgnoreMembersHidingInheritedMembersOfAnotherType() {
        Compilation compilation = compile(source("p/Base.java", """
                package p;
                import net.mokatech.testable.api.Testable;
                @Testable
                public class Base {
                    private int value;
                    private int compute(int x) { return x; }
                }
                """),
                source("p/Child.java", """
                        package p;
                        import net.mokatech.testable.api.Testable;
                        @Testable
                        public class Child extends Base {
                            private String value;
                            private String compute(int x) { return ""; }
                        }
                        """));
        compilation.assertNoErrors();

        assertNotContains(generated("p.TestableChild"), "value$$", "compute$");
        assertTrue(compilation.has(Diagnostic.Kind.WARNING, "Field hides an inherited field of another type"));
        assertTrue(compilation.has(Diagnostic.Kind.WARNING, "Method has the same signature as an inherited method of another return type"));
    }

    // ------------------------------------------------------------------------
    // Testable types through fields and methods
    // ------------------------------------------------------------------------

    @Test
    void shouldMakeTheTypesOfAnnotatedFieldsAndMethodsTestable() {
        compile(source("p/Order.java", """
                package p;
                import net.mokatech.testable.api.Testable;
                import java.util.List;
                import java.util.Map;
                @Testable
                public class Order {
                    @Testable private Customer customer;
                    private List<@Testable Line> lines;
                    @Testable private Tag[] tags;
                    private Map<String, List<@Testable Note>> notes;
                    @Testable Address address() { return null; }
                    void add(Line line) {}
                }
                """),
                source("p/Customer.java", "package p; public class Customer { private String name; }"),
                source("p/Line.java", "package p; public class Line { private int quantity; }"),
                source("p/Tag.java", "package p; public class Tag { private String label; }"),
                source("p/Note.java", "package p; public class Note { private String text; }"),
                source("p/Address.java", "package p; public abstract class Address { private String city; abstract void validate(); }"))
                .assertNoErrors();

        assertContains(generated("p.TestableOrder"),
                       "p.TestableCustomer customer$$();",
                       "java.util.List<p.TestableLine> lines$$();",
                       "p.TestableTag[] tags$$();",
                       "java.util.Map<java.lang.String, java.util.List<p.TestableNote>> notes$$();",
                       "p.TestableAddress address$();",
                       // Parameters keep their types: the agent finds the method by its erased parameter types
                       "void add$(p.Line line);");
        assertContains(generated("p.TestableCustomer"), "java.lang.String name$$();");
        assertContains(generated("p.TestableLine"), "int quantity$$();");
        assertContains(generated("p.TestableTag"), "java.lang.String label$$();");
        assertContains(generated("p.TestableNote"), "java.lang.String text$$();");
        assertContains(generated("p.TestableAddress"), "java.lang.String city$$();");
        assertNotContains(generated("p.TestableAddress"), "validate");
    }

    @Test
    void shouldReplaceTestableTypesByTheirInterfacesEvenWithoutAnnotation() {
        compile(source("p/A.java", """
                package p;
                import net.mokatech.testable.api.Testable;
                @Testable
                public class A {
                    private B b;
                }
                """),
                source("p/B.java", "package p; import net.mokatech.testable.api.Testable; @Testable public class B {}")).assertNoErrors();

        assertContains(generated("p.TestableA"), "p.TestableB b$$();");
    }

    @Test
    void shouldFollowAnnotatedFieldsTransitivelyWithoutWarnings() {
        Compilation compilation = compile(source("p/A.java", """
                package p;
                import net.mokatech.testable.api.Testable;
                @Testable
                public class A { @Testable private B b; }
                """),
                source("p/B.java", "package p; import net.mokatech.testable.api.Testable; public class B { @Testable private C c; }"),
                source("p/C.java", "package p; import net.mokatech.testable.api.Testable; public class C { @Testable private A a; }"));
        compilation.assertNoErrors();

        assertFalse(compilation.has(Diagnostic.Kind.WARNING, "@Testable"));
        assertContains(generated("p.TestableB"), "p.TestableC c$$();");
        assertContains(generated("p.TestableC"), "p.TestableA a$$();");
    }

    @Test
    void shouldWarnAboutAnnotatedMembersOfClassesThatAreNotTestable() {
        Compilation compilation = compile(source("p/Plain.java", """
                package p;
                import net.mokatech.testable.api.Testable;
                import java.util.List;
                public class Plain {
                    @Testable private Other other;
                    private List<@Testable Other> others;
                    @Testable Other get() { return null; }
                }
                """),
                source("p/Other.java", "package p; public class Other {}"));
        compilation.assertNoErrors();

        assertEquals(3, compilation.count(Diagnostic.Kind.WARNING, "@Testable is ignored on the members of classes that are not testable"));
        assertFalse(exists("p.TestablePlain"));
        assertFalse(exists("p.TestableOther"));
    }

    @Test
    void shouldRejectTypesThatCannotBeMadeTestable() {
        Compilation compilation = compile(source("p/Foo.java", """
                package p;
                import net.mokatech.testable.api.Testable;
                import java.util.List;
                @Testable
                public class Foo<T> {
                    @Testable private int primitive;
                    @Testable private Api anInterface;
                    @Testable private Box<String> generic;
                    @Testable private String jdk;
                    @Testable private List<String> collection;
                    @Testable private Inner inner;
                    @Testable private T typeVariable;
                    @Testable void voidMethod() {}
                    class Inner {}
                }
                """),
                source("p/Box.java", "package p; public class Box<V> {}"),
                source("p/Api.java", "package p; public interface Api {}"));

        compilation.assertError("p.Foo", "primitive types and void cannot be testable", 6);
        compilation.assertError("p.Foo", "interfaces cannot be made testable", 7);
        compilation.assertError("p.Foo", "generic classes cannot be made testable", 8);
        compilation.assertError("p.Foo", "classes of the JDK cannot be made testable", 9);
        compilation.assertError("p.Foo", "classes of the JDK cannot be made testable", 10);
        compilation.assertError("p.Foo", "inner (non-static nested) classes cannot be made testable", 11);
        compilation.assertError("p.Foo", "type variables cannot be testable", 12);
        compilation.assertError("p.Foo", "primitive types and void cannot be testable", 13);
    }

    // ------------------------------------------------------------------------
    // Misplaced annotations
    // ------------------------------------------------------------------------

    @Test
    void shouldRejectMisplacedAnnotations() {
        Compilation compilation = compile(source("p/Foo.java", """
                package p;
                import net.mokatech.testable.api.Testable;
                import java.util.List;
                @Testable
                public class Foo extends Base implements @Testable Runnable {
                    @Testable private static int counter;
                    @Testable static Foo create() { return null; }
                    void take(@Testable Base base, List<@Testable Base> bases) {}
                    <@Testable X> void generic() throws @Testable Exception {}
                    @Testable class Inner {}
                }
                """),
                source("p/Base.java", "package p; public class Base {}"));

        compilation.assertError("p.Foo", "only allowed on", 5);
        compilation.assertError("p.Foo", "not allowed on static fields", 6);
        compilation.assertError("p.Foo", "not allowed on static methods", 7);
        assertEquals(2, compilation.count(Diagnostic.Kind.ERROR, "not allowed on parameters and local variables"));
        assertEquals(2, compilation.countErrorsAt(8));
        // On the type parameter and on the throws clause
        assertEquals(2, compilation.countErrorsAt(9));
        compilation.assertError("p.Foo", "not supported on inner (non-static nested) classes", 10);
    }

    @Test
    void shouldIgnoreAnnotationsOutOfReachOfTheLanguageModel() {
        // Constructors and method bodies: these annotations have no effect
        compile(source("p/Foo.java", """
                package p;
                import net.mokatech.testable.api.Testable;
                @Testable
                public class Foo {
                    @Testable public Foo() {}
                    void run(Object o) {
                        @Testable Object local = (@Testable Object) o;
                        Runnable r = () -> { @Testable Object inLambda = null; };
                        @Testable class Local {}
                    }
                }
                """)).assertNoErrors();

        assertContains(generated("p.TestableFoo"), "void run$(java.lang.Object o);");
    }

    @Test
    void shouldRejectAnnotationsOnUnsupportedClassesAndTheirMembers() {
        Compilation compilation = compile(source("p/Api.java", """
                package p;
                import net.mokatech.testable.api.Testable;
                @Testable
                public interface Api {
                    @Testable String name();
                }
                """),
                source("p/Marker.java", "package p;\nimport net.mokatech.testable.api.Testable;\n@Testable\npublic @interface Marker {}"),
                source("p/Color.java", "package p;\nimport net.mokatech.testable.api.Testable;\n@Testable\npublic enum Color {\n@Testable RED\n}"),
                source("Root.java", "import net.mokatech.testable.api.Testable;\n@Testable\npublic class Root {}"));

        compilation.assertError("p.Api", "not supported on interfaces", 3);
        compilation.assertError("p.Api", "not supported on the members of interfaces", 5);
        compilation.assertError("p.Marker", "not supported on annotation types", 3);
        compilation.assertError("p.Color", "not allowed on enum constants", 5);
        compilation.assertError("Root", "not supported on classes of the default package", 2);
        assertFalse(exists("p.TestableApi"));
        assertFalse(exists("p.TestableMarker"));
    }

    // ------------------------------------------------------------------------
    // Other annotation processors
    // ------------------------------------------------------------------------

    @Test
    void shouldResolveTypesGeneratedByOtherProcessorsThroughTheCompiledClasses() throws IOException {
        // Like the Maven plugin: the main sources only, with the compiled classes on the classpath
        Path classes = compileApplication();
        compile(classes + File.pathSeparator + System.getProperty("java.class.path"), List.of(), applicationSources()).assertNoErrors();

        assertGeneratedTypesExposed();
    }

    @Test
    void shouldResolveTypesGeneratedByOtherProcessorsThroughTheirGeneratedSources() throws IOException {
        // In case the generated sources directory is among the main source roots too
        Path classes = compileApplication();
        List<JavaFileObject> sources = new ArrayList<>(applicationSources());
        for (String name : List.of("FooCompanion", "FooBase")) {
            sources.add(source("p/" + name + ".java", Files.readString(classes.resolveSibling("generated").resolve("p/" + name + ".java"))));
        }
        compile(classes + File.pathSeparator + System.getProperty("java.class.path"), List.of(), sources).assertNoErrors();

        assertGeneratedTypesExposed();
    }

    @Test
    void shouldReportItsOwnErrorsApartFromTheCompilers() throws IOException {
        Path report = application.resolve("report.txt");
        Compilation compilation = compile(List.of("-Atestable.report=" + report), source("p/Foo.java", """
                package p;
                import net.mokatech.testable.api.Testable;
                @Testable
                public class Foo {
                    @Testable private static int counter;
                    private Missing missing;
                }
                """));

        assertTrue(compilation.has(Diagnostic.Kind.ERROR, "cannot find symbol"));
        assertFalse(compilation.has(Diagnostic.Kind.WARNING, "not recognized"));
        assertEquals(new TestableReport(List.of("@Testable is not allowed on static fields"), 1), TestableReport.read(report));
    }

    @Test
    void shouldDropUnresolvedTypesInTheOnlyRound() {
        Compilation compilation = compile(source("p/Foo.java", """
                package p;
                import net.mokatech.testable.api.Testable;
                @Testable
                public class Foo {
                    private int a;
                    private Missing missing;
                    Missing get(int x) { return null; }
                }
                """));

        assertTrue(compilation.has(Diagnostic.Kind.WARNING, "Field type could not be resolved, field ignored"));
        assertTrue(compilation.has(Diagnostic.Kind.WARNING, "Method signature could not be resolved, method ignored"));
        assertFalse(compilation.has(Diagnostic.Kind.WARNING, "last round"));
        String foo = generated("p.TestableFoo");
        assertContains(foo, "int a$$();");
        assertNotContains(foo, "missing", "get$");
    }

    /** A testable class that uses, extends, and makes testable types generated by another processor. */
    private static List<JavaFileObject> applicationSources() {
        return List.of(source("p/Generate.java", "package p; public @interface Generate {}"),
                       source("p/Foo.java", """
                               package p;
                               import net.mokatech.testable.api.Testable;
                               @Testable
                               @Generate
                               public class Foo extends @Testable FooBase {
                                   @Testable private FooCompanion companion;
                                   @Testable FooCompanion companion() { return companion; }
                                   void take(FooCompanion other) {}
                               }
                               """));
    }

    private void assertGeneratedTypesExposed() {
        assertContains(generated("p.TestableFoo"), "extends p.TestableFooBase",
                       "p.TestableFooCompanion companion$$();", "p.TestableFooCompanion companion$();", "void take$(p.FooCompanion other);");
        assertContains(generated("p.TestableFooCompanion"), "java.lang.String label$$();");
        assertContains(generated("p.TestableFooBase"), "int base$$();");
    }

    /** The application's own compilation (compile phase), with a processor generating separate source files: returns the classes directory. */
    private Path compileApplication() throws IOException {
        Path classes = Files.createDirectories(application.resolve("classes"));
        Path generated = Files.createDirectories(classes.resolveSibling("generated"));
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
        try (StandardJavaFileManager fileManager = compiler.getStandardFileManager(diagnostics, Locale.ROOT, null)) {
            List<String> options = List.of("-d", classes.toString(), "-s", generated.toString(), "-classpath", System.getProperty("java.class.path"));
            JavaCompiler.CompilationTask task = compiler.getTask(null, fileManager, diagnostics, options, null, applicationSources());
            task.setProcessors(List.of(new GeneratingProcessor()));
            assertTrue(task.call(), () -> "Application compilation failed: " + diagnostics.getDiagnostics());
        }
        assertTrue(Files.exists(classes.resolve("p/FooCompanion.class")));
        return classes;
    }

    /** Stands for MapStruct and the like: generates separate classes for each @Generate class. */
    @SupportedAnnotationTypes("p.Generate")
    private static final class GeneratingProcessor extends AbstractProcessor {

        @Override
        public SourceVersion getSupportedSourceVersion() {
            return SourceVersion.latestSupported();
        }

        @Override
        public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment roundEnv) {
            for (TypeElement annotation : annotations) {
                for (Element element : roundEnv.getElementsAnnotatedWith(annotation)) {
                    String name = element.getSimpleName().toString();
                    write("p." + name + "Companion", "package p; public class " + name + "Companion { private String label; }");
                    write("p." + name + "Base", "package p; public class " + name + "Base { private int base; }");
                }
            }
            return true;
        }

        private void write(String name, String content) {
            try (Writer out = processingEnv.getFiler().createSourceFile(name).openWriter()) {
                out.write(content);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
    }

    // ------------------------------------------------------------------------
    // Harness
    // ------------------------------------------------------------------------

    private static JavaFileObject source(String path, String content) {
        return new SimpleJavaFileObject(URI.create("string:///" + path), JavaFileObject.Kind.SOURCE) {
            @Override
            public CharSequence getCharContent(boolean ignoreEncodingErrors) {
                return content;
            }
        };
    }

    private Compilation compile(JavaFileObject... sources) {
        return compile(List.of(), sources);
    }

    private Compilation compile(List<String> processorOptions, JavaFileObject... sources) {
        return compile(System.getProperty("java.class.path"), processorOptions, List.of(sources));
    }

    /** Same as the Maven plugin: annotation processing only, with the Testable processor alone. */
    private Compilation compile(String classpath, List<String> processorOptions, List<JavaFileObject> sources) {
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
        try (StandardJavaFileManager fileManager = compiler.getStandardFileManager(diagnostics, Locale.ROOT, null)) {
            List<String> options = new ArrayList<>(List.of("-proc:only", "-s", output.toString(), "-classpath", classpath));
            options.addAll(processorOptions);
            JavaCompiler.CompilationTask task = compiler.getTask(null, fileManager, diagnostics, options, null, sources);
            task.setProcessors(List.of(new TestableAnnotationProcessor()));
            task.call();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        return new Compilation(diagnostics.getDiagnostics());
    }

    private boolean exists(String interfaceName) {
        return Files.exists(output.resolve(interfaceName.replace('.', '/') + ".java"));
    }

    private String generated(String interfaceName) {
        try {
            return Files.readString(output.resolve(interfaceName.replace('.', '/') + ".java"));
        } catch (IOException e) {
            throw new AssertionError(interfaceName + " was not generated", e);
        }
    }

    private static void assertContains(String source, String... fragments) {
        for (String fragment : fragments) {
            assertTrue(source.contains(fragment), () -> "Missing \"" + fragment + "\" in:\n" + source);
        }
    }

    private static void assertNotContains(String source, String... fragments) {
        for (String fragment : fragments) {
            assertFalse(source.contains(fragment), () -> "Unexpected \"" + fragment + "\" in:\n" + source);
        }
    }

    private record Compilation(List<Diagnostic<? extends JavaFileObject>> diagnostics) {

        boolean has(Diagnostic.Kind kind, String message) {
            return count(kind, message) > 0;
        }

        long count(Diagnostic.Kind kind, String message) {
            return diagnostics.stream().filter(d -> d.getKind() == kind && d.getMessage(Locale.ROOT).contains(message)).count();
        }

        long countErrorsAt(long line) {
            return diagnostics.stream().filter(d -> d.getKind() == Diagnostic.Kind.ERROR && d.getLineNumber() == line).count();
        }

        void assertNoErrors() {
            List<String> errors = diagnostics.stream()
                                             .filter(d -> d.getKind() == Diagnostic.Kind.ERROR)
                                             .map(Object::toString)
                                             .collect(Collectors.toList());
            assertTrue(errors.isEmpty(), () -> "Unexpected errors:\n" + String.join("\n", errors));
        }

        void assertError(String className, String message, long line) {
            String file = "/" + className.replace('.', '/') + ".java";
            boolean found = diagnostics.stream().anyMatch(d -> d.getKind() == Diagnostic.Kind.ERROR
                                                               && d.getSource() != null && d.getSource().toUri().toString().endsWith(file)
                                                               && d.getLineNumber() == line
                                                               && d.getMessage(Locale.ROOT).contains(message));
            assertTrue(found, () -> "No error \"" + message + "\" at " + className + ":" + line + " in:\n" + describe());
        }

        private String describe() {
            List<String> lines = new ArrayList<>();
            diagnostics.forEach(d -> lines.add(d.getKind() + " " + (d.getSource() == null ? "" : d.getSource().getName()) + ":" + d.getLineNumber() + " " + d.getMessage(Locale.ROOT)));
            return String.join("\n", lines);
        }
    }
}
