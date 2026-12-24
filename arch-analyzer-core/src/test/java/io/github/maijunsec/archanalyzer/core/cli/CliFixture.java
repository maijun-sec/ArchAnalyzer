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

package io.github.maijunsec.archanalyzer.core.cli;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.maijunsec.archanalyzer.core.frontend.CommentStyle;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.ModelExporter;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeKind;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The models and the runs that the tests of the command line share.
 *
 * <p>The core has no language of its own, so the tests of the command line
 * work on a model that was written out in the language-neutral form - which
 * is exactly what the {@code --model} option of the command line reads.
 */
final class CliFixture {

    /** The id of the rule the test rule file holds. */
    static final String TEST_FLAW_ID = "CLI_TEST_FLAW";

    private CliFixture() {
    }

    /** A model of two packages that depend on each other, so a cycle. */
    static SystemModel cyclicModel() {
        return model(true);
    }

    /** A model of two packages where only one depends on the other. */
    static SystemModel acyclicModel() {
        return model(false);
    }

    private static SystemModel model(boolean cyclic) {
        SystemModel model = new SystemModel("cli-fixture", "java", CommentStyle.C_LIKE);

        PackageNode alpha = new PackageNode("com.example.alpha", "alpha",
                PackageNode.Kind.PACKAGE, null, "alpha/Alpha.java", 1, 40);
        PackageNode beta = new PackageNode("com.example.beta", "beta",
                PackageNode.Kind.PACKAGE, null, "beta/Beta.java", 1, 40);
        model.addPackage(alpha);
        model.addPackage(beta);

        TypeNode alphaType = new TypeNode("com.example.alpha.Alpha", "Alpha",
                TypeKind.CLASS, false, alpha, "alpha/Alpha.java", 1, 40);
        TypeNode betaType = new TypeNode("com.example.beta.Beta", "Beta",
                TypeKind.CLASS, false, beta, "beta/Beta.java", 1, 40);
        model.addType(alphaType);
        model.addType(betaType);
        alpha.addType(alphaType);
        beta.addType(betaType);

        // One method, so that the weight of the class is not zero and the
        // rule of the test file fires on exactly one type.
        alphaType.addMember(new BehaviouralNode("com.example.alpha.Alpha.run",
                "run", alphaType, alpha, "alpha/Alpha.java", 3, 5,
                1, 3, 3, false, false, true));

        model.addRelation(new Relation(RelationKind.REFER, alphaType, betaType));
        if (cyclic) {
            model.addRelation(new Relation(RelationKind.REFER, betaType, alphaType));
        }
        return model;
    }

    /** Writes a model out, the way a frontend of another language would. */
    static Path writeModel(SystemModel model, Path dir, String name) throws IOException {
        Path file = dir.resolve(name);
        ModelExporter.write(model, file);
        return file;
    }

    /**
     * Writes a rule file that holds one rule of the given severity.
     *
     * <p>The rule fires on the type that has a method, so the number of
     * findings of a run is known before the run starts. The file has no
     * architecture.yml next to it, so the architecture layer keeps the
     * thresholds that ship with the tool.
     */
    static Path writeRules(Path dir, String severity) throws IOException {
        Path file = dir.resolve("rules-" + severity.toLowerCase(Locale.ROOT) + ".yml");
        String yaml = """
                rules:
                  - id: %s
                    name: Test flaw
                    scope: TYPE
                    condition: "wmc >= 1"
                    severity: %s
                    weight: 1.0
                    designProperties: [SIZE_COMPLEXITY]
                    advice: none
                """.formatted(TEST_FLAW_ID, severity);
        Files.writeString(file, yaml, StandardCharsets.UTF_8);
        return file;
    }

    /** What one run of the command printed, and what it returned. */
    record CliRun(int exitCode, String out, String err) {

        /** The ids of the flaws a report holds. */
        List<String> flawIds(Path report) throws IOException {
            JsonNode root = new ObjectMapper().readTree(report.toFile());
            List<String> ids = new ArrayList<>();
            for (JsonNode flaw : root.withArray("flaws")) {
                ids.add(flaw.get("flawId").asText());
            }
            return ids;
        }
    }

    /** Runs the analyze command and takes down what it printed. */
    static CliRun analyze(String... args) {
        PrintStream originalOut = System.out;
        PrintStream originalErr = System.err;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        try {
            System.setOut(new PrintStream(out, true, StandardCharsets.UTF_8));
            System.setErr(new PrintStream(err, true, StandardCharsets.UTF_8));
            int code = Main.runAnalyze(args);
            return new CliRun(code,
                    out.toString(StandardCharsets.UTF_8),
                    err.toString(StandardCharsets.UTF_8));
        } finally {
            System.setOut(originalOut);
            System.setErr(originalErr);
        }
    }
}
