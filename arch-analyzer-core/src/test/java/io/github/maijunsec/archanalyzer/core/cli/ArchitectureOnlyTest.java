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
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The mode that runs the architecture layer and nothing else.
 *
 * <p>The architecture layer reads the shape of the dependency graph, the
 * design flaws read the code of the entities. A team that only cares about
 * the shape of its packages asks for the first one.
 */
class ArchitectureOnlyTest {

    @Test
    @DisplayName("the architecture-only mode reports the architecture flaws and no design flaw")
    void theArchitectureOnlyModeLeavesTheDesignFlawsOut(@TempDir Path dir) throws IOException {
        Path model = CliFixture.writeModel(CliFixture.cyclicModel(), dir, "model.json");
        Path rules = CliFixture.writeRules(dir, "HIGH");
        Path report = dir.resolve("report.json");
        Path html = dir.resolve("report.html");

        CliFixture.CliRun run = CliFixture.analyze("analyze",
                "--model", model.toString(),
                "--rules", rules.toString(),
                "-o", report.toString(),
                "--html", html.toString(),
                "--architecture-only");

        assertEquals(0, run.exitCode(), "the run itself did not fail: " + run.err());

        List<String> ids = run.flawIds(report);
        assertTrue(ids.contains("CYCLIC_DEPENDENCIES"),
                "the cycle of the packages is an architecture flaw and is reported: " + ids);
        assertFalse(ids.contains(CliFixture.TEST_FLAW_ID),
                "the design flaws are not part of this mode: " + ids);

        String htmlText = Files.readString(html);
        assertTrue(htmlText.contains("CYCLIC_DEPENDENCIES"),
                "the HTML report holds the architecture flaw as well");
        assertFalse(htmlText.contains(CliFixture.TEST_FLAW_ID),
                "the HTML report holds no design flaw: " + ids);
    }

    @Test
    @DisplayName("without the switch the design flaws are in the report")
    void theNormalModeReportsTheDesignFlawsToo(@TempDir Path dir) throws IOException {
        Path model = CliFixture.writeModel(CliFixture.cyclicModel(), dir, "model.json");
        Path rules = CliFixture.writeRules(dir, "HIGH");
        Path report = dir.resolve("report.json");

        CliFixture.CliRun run = CliFixture.analyze("analyze",
                "--model", model.toString(),
                "--rules", rules.toString(),
                "-o", report.toString());

        assertEquals(0, run.exitCode(), "the run itself did not fail: " + run.err());
        List<String> ids = run.flawIds(report);
        assertTrue(ids.contains(CliFixture.TEST_FLAW_ID),
                "the design flaw is reported when the mode is not asked for: " + ids);
        assertTrue(ids.contains("CYCLIC_DEPENDENCIES"),
                "the architecture flaw is reported as well: " + ids);
    }

    @Test
    @DisplayName("the console says which mode ran")
    void theConsoleSaysWhichModeRan(@TempDir Path dir) throws IOException {
        Path model = CliFixture.writeModel(CliFixture.cyclicModel(), dir, "model.json");

        CliFixture.CliRun run = CliFixture.analyze("analyze",
                "--model", model.toString(),
                "--architecture-only");

        assertTrue(run.out().contains("Mode: architecture only"),
                "the console names the mode: " + run.out());
        for (String line : run.out().split("\\R")) {
            if (line.startsWith("Mode:") || line.startsWith("Gate:")) {
                assertTrue(line.chars().allMatch(c -> c < 128),
                        "the lines the command adds stay ASCII: " + line);
            }
        }
    }

    @Test
    @DisplayName("the gate of the architecture-only mode counts the architecture flaws")
    void theGateCountsTheArchitectureFlaws(@TempDir Path dir) throws IOException {
        Path model = CliFixture.writeModel(CliFixture.cyclicModel(), dir, "model.json");
        Path rules = CliFixture.writeRules(dir, "HIGH");

        // The cycle is a HIGH flaw, so the gate on HIGH trips on it.
        CliFixture.CliRun onHigh = CliFixture.analyze("analyze",
                "--model", model.toString(),
                "--rules", rules.toString(),
                "--architecture-only",
                "--fail-on", "HIGH");
        assertEquals(1, onHigh.exitCode(),
                "the architecture flaw alone is enough to fail the gate");

        // The gate counts what the run produced: one flaw, not two.
        CliFixture.CliRun onCount = CliFixture.analyze("analyze",
                "--model", model.toString(),
                "--rules", rules.toString(),
                "--architecture-only",
                "--max-findings", "1");
        assertEquals(0, onCount.exitCode(),
                "the architecture-only run produced one flaw, which the gate allows");

        CliFixture.CliRun overCount = CliFixture.analyze("analyze",
                "--model", model.toString(),
                "--rules", rules.toString(),
                "--architecture-only",
                "--max-findings", "0");
        assertEquals(1, overCount.exitCode(),
                "a limit of zero fails on every finding");
    }
}
