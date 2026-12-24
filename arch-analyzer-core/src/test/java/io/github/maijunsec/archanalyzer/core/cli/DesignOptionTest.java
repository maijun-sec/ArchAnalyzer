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

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The design of the project on the command line.
 *
 * <p>The design is declared in the architecture file that sits next to the
 * rule file, and the run reports what the code does against it. The tests
 * pin down that a dependency the design does not allow is a finding of the
 * run, and that the report of the run carries the design.
 */
class DesignOptionTest {

    @Test
    @DisplayName("the run reports the dependency the design does not allow")
    void theRunReportsTheViolation(@TempDir Path dir) throws IOException {
        Path model = CliFixture.writeModel(CliFixture.cyclicModel(), dir, "model.json");
        Path rules = CliFixture.writeRules(dir, "HIGH");
        writeArchitecture(dir);
        Path report = dir.resolve("report.json");

        CliFixture.CliRun run = CliFixture.analyze("analyze",
                "--model", model.toString(),
                "--rules", rules.toString(),
                "-o", report.toString());

        assertEquals(0, run.exitCode(), "the run itself did not fail: " + run.err());
        assertTrue(run.flawIds(report).contains("DESIGN_VIOLATION"),
                "the violation of the design is a finding of the run: "
                        + run.flawIds(report));
        assertTrue(run.out().contains("Design Violation"),
                "the console names the violation: " + run.out());
    }

    @Test
    @DisplayName("the report of the run carries the design")
    void theReportCarriesTheDesign(@TempDir Path dir) throws IOException {
        Path model = CliFixture.writeModel(CliFixture.cyclicModel(), dir, "model.json");
        Path rules = CliFixture.writeRules(dir, "HIGH");
        writeArchitecture(dir);
        Path html = dir.resolve("report.html");

        CliFixture.CliRun run = CliFixture.analyze("analyze",
                "--model", model.toString(),
                "--rules", rules.toString(),
                "--html", html.toString());

        assertEquals(0, run.exitCode(), "the run itself did not fail: " + run.err());
        String page = Files.readString(html);
        assertTrue(page.contains("<h2>Design</h2>"), "the report has the section");
        assertTrue(page.contains("alpha-layer"), "the declared layer is in the report");
        assertTrue(page.contains("Dependencies between the layers"),
                "the dependencies of the layers are in the report");
    }

    /**
     * Writes the architecture file that sits next to the rule file.
     *
     * <p>The two packages of the fixture are two layers, and the dependency
     * between them goes the wrong way: the layer on the top depends on the
     * one below it, which the order of the layers does not allow.
     */
    private static void writeArchitecture(Path dir) throws IOException {
        String yaml = """
                architecture:
                  design:
                    enabled: true
                    severity: HIGH
                    score: 3.0
                    layers:
                      - name: alpha-layer
                        packages:
                          - com.example.alpha
                      - name: beta-layer
                        packages:
                          - com.example.beta
                """;
        Files.writeString(dir.resolve("architecture.yml"), yaml, StandardCharsets.UTF_8);
    }
}
