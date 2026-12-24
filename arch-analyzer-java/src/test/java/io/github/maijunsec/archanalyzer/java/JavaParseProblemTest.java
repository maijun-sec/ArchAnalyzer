package io.github.maijunsec.archanalyzer.java;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A file that the parser cannot read is reported, not swallowed.
 *
 * <p>The parser of Java understands a file in part and reports the problems
 * it found. A frontend that keeps the problems to itself describes a
 * smaller program than the one that was analysed: the types of the broken
 * file are missing from the model, the numbers of the report are wrong, and
 * nothing in the report says so.
 */
class JavaParseProblemTest {

    private static final Path BROKEN = Path.of("src", "test", "resources", "broken");

    @Test
    @DisplayName("a file the parser cannot read is reported")
    void aFileTheParserCannotReadIsReported(@TempDir Path dir) throws Exception {
        Path report = dir.resolve("report.json");
        String runtime = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        String classpath = System.getProperty("java.class.path");
        ProcessBuilder builder = new ProcessBuilder(runtime, "-cp", classpath,
                "io.github.maijunsec.archanalyzer.core.cli.Main", "analyze",
                "-s", BROKEN.toAbsolutePath().toString(),
                "--lang", "java",
                "-o", report.toAbsolutePath().toString());
        builder.redirectErrorStream(true);
        Process process = builder.start();
        String output = new String(process.getInputStream().readAllBytes(),
                StandardCharsets.UTF_8);
        int code = process.waitFor();

        assertEquals(0, code, "the run of the command line failed: " + output);
        assertTrue(output.contains("[parse problem]"),
                "the problem of the parser was not reported: " + output);
        assertTrue(output.contains("Broken.java"),
                "the report does not name the file it could not read: " + output);
        assertTrue(Files.exists(report), "the command line wrote no report");

        // The run goes on: the file that could be read is still analyzed.
        JsonNode root = new ObjectMapper().readTree(report.toFile());
        assertTrue(root.get("metrics").has("broken.Good"),
                "the file that could be read is missing from the report");
    }
}
