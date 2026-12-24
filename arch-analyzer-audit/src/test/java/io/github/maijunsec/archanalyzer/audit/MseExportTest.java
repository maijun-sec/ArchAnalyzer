/*
 * Copyright (c) 2026 maijun
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */

package io.github.maijunsec.archanalyzer.audit;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The export of a measured system in the MSE format.
 *
 * <p>MSE is the format of the FAMIX metamodel: the model of a system as a
 * list of nodes, and every node holding the measures of the entity it
 * stands for. It is the format inFamix writes and the format the
 * polymetric views read, so the file that is written here has to hold the
 * same system as the report of the run.
 */
class MseExportTest {

    /** The sample the test measures. */
    private static final Path SAMPLE = Path.of("src", "test", "resources", "facets", "java");

    @Test
    @DisplayName("the command line writes the model in the MSE format")
    void theCommandLineWritesTheModelInTheMseFormat(@TempDir Path dir)
            throws IOException, InterruptedException {
        Path mse = dir.resolve("model.mse");
        Path report = dir.resolve("report.json");
        run(report, mse);

        assertTrue(Files.exists(mse), "the command line wrote no file");
        String text = Files.readString(mse);
        assertTrue(text.startsWith("("), "the file holds a list of nodes");
        assertTrue(text.trim().endsWith(")"), "the file holds a list of nodes");

        List<Node> nodes = nodes(text);
        assertEquals(11, count(nodes, "Class"),
                "the file holds a class for every type of the sample");
        assertEquals(2, count(nodes, "Package"),
                "the file holds a package for every package of the sample");
        assertEquals(1, count(nodes, "Inheritance"),
                "the file holds the inheritance of the sample");
        assertEquals(2, count(nodes, "Namespace"),
                "the file holds a namespace for every package of the sample");
    }

    @Test
    @DisplayName("the lines of code of the file are the lines of code of the run")
    void theLinesOfCodeOfTheFileAreTheLinesOfCodeOfTheRun(@TempDir Path dir)
            throws IOException, InterruptedException {
        Path mse = dir.resolve("model.mse");
        Path report = dir.resolve("report.json");
        run(report, mse);

        JsonNode root = new ObjectMapper().readTree(report.toFile());
        long reported = root.get("pyramid").get("linesOfCode").asLong();

        double written = 0;
        for (Node node : nodes(Files.readString(mse))) {
            if (node.type().equals("Method")) {
                written += Double.parseDouble(node.attributes().get("LOC"));
            }
        }
        assertEquals(reported, (long) written,
                "the file holds the lines of code the report holds");
    }

    @Test
    @DisplayName("the measures of the file are the measures of the run")
    void theMeasuresOfTheFileAreTheMeasuresOfTheRun(@TempDir Path dir)
            throws IOException, InterruptedException {
        Path mse = dir.resolve("model.mse");
        Path report = dir.resolve("report.json");
        run(report, mse);

        JsonNode root = new ObjectMapper().readTree(report.toFile());
        JsonNode metrics = root.get("metrics");
        JsonNode derived = metrics.get("core.Derived");
        assertTrue(derived != null, "the report holds the measures of the type");

        for (Node node : nodes(Files.readString(mse))) {
            if (node.type().equals("Class") && name(node).equals("Derived")) {
                assertEquals(derived.get("DIT").asDouble(),
                        Double.parseDouble(node.attributes().get("DIT")),
                        "the file holds the depth of inheritance of the type");
                assertEquals(derived.get("NOM").asDouble(),
                        Double.parseDouble(node.attributes().get("NOM")),
                        "the file holds the number of methods of the type");
                return;
            }
        }
        throw new AssertionError("the file holds no class of the type");
    }

    /** Runs the command line over the sample. */
    private static void run(Path report, Path mse) throws IOException, InterruptedException {
        Path runtime = Path.of(System.getProperty("java.home"), "bin", "java");
        ProcessBuilder builder = new ProcessBuilder(runtime.toString(),
                "-cp", System.getProperty("java.class.path"),
                "io.github.maijunsec.archanalyzer.core.cli.Main", "analyze",
                "-s", SAMPLE.toAbsolutePath().toString(),
                "--lang", "java",
                "-o", report.toAbsolutePath().toString(),
                "--mse", mse.toAbsolutePath().toString());
        builder.redirectErrorStream(true);
        Process process = builder.start();
        String output = new String(process.getInputStream().readAllBytes(),
                StandardCharsets.UTF_8);
        int code = process.waitFor();
        assertEquals(0, code, "the run of the command line failed: " + output);
    }

    /** The nodes of a file of the format. */
    private static List<Node> nodes(String text) {
        List<Node> nodes = new ArrayList<>();
        for (String block : text.split("\n\n")) {
            String trimmed = block.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            int start = trimmed.indexOf("FAMIX.");
            if (start < 0) {
                continue;
            }
            int space = trimmed.indexOf(' ', start);
            int close = trimmed.indexOf(')', start);
            int stop = space < 0 ? close : (close < 0 ? space : Math.min(space, close));
            String type = trimmed.substring(start + 6, stop);

            Map<String, String> attributes = new LinkedHashMap<>();
            Matcher matcher = Pattern.compile("\\(([A-Za-z]+:?)([^()]*)\\)").matcher(trimmed);
            while (matcher.find()) {
                attributes.put(matcher.group(1).replace(":", ""), matcher.group(2).trim());
            }
            nodes.add(new Node(type, attributes));
        }
        return nodes;
    }

    /** The nodes of a kind. */
    private static int count(List<Node> nodes, String type) {
        int count = 0;
        for (Node node : nodes) {
            if (node.type().equals(type)) {
                count++;
            }
        }
        return count;
    }

    /** The name of a node, without the quotes the format puts around it. */
    private static String name(Node node) {
        String value = node.attributes().get("name");
        if (value == null) {
            return "";
        }
        return value.replace("'", "").trim();
    }

    /** A node of the file. */
    private record Node(String type, Map<String, String> attributes) {
    }
}
