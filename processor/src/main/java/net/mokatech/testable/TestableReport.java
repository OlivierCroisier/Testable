package net.mokatech.testable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * What the processor tells the build that runs it (the Maven plugin), whatever the compiler and wherever it runs (in-process or forked):
 * written at the end of the processing, so that a missing report means that the processor did not run to completion.
 *
 * @param errors     the errors reported by the processor itself: unlike the compiler's own errors, they mean that the interfaces could not be
 *                   generated as expected
 * @param unresolved how many members, types and signatures could not be resolved, and were ignored
 */
public record TestableReport(List<String> errors, int unresolved) {

    private static final String ERROR = "error=";
    private static final String UNRESOLVED = "unresolved=";

    public TestableReport {
        errors = List.copyOf(errors);
    }

    public void write(Path file) throws IOException {
        List<String> lines = new ArrayList<>();
        lines.add(UNRESOLVED + unresolved);
        errors.forEach(error -> lines.add(ERROR + error.replaceAll("\\R", " ")));
        Files.createDirectories(file.toAbsolutePath().getParent());
        Files.write(file, lines, StandardCharsets.UTF_8);
    }

    public static TestableReport read(Path file) throws IOException {
        List<String> errors = new ArrayList<>();
        int unresolved = 0;
        for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
            if (line.startsWith(ERROR)) {
                errors.add(line.substring(ERROR.length()));
            } else if (line.startsWith(UNRESOLVED)) {
                unresolved = Integer.parseInt(line.substring(UNRESOLVED.length()));
            }
        }
        return new TestableReport(errors, unresolved);
    }
}
