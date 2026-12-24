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
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The gate that decides the exit code of a run.
 *
 * <p>The gate is what a CI pipeline reads: the exit code says whether the
 * run may pass. The old switch, {@code --fail-on-high}, only knew one
 * severity; the gate knows every severity the tool has and a count of
 * findings as well.
 */
class FailGateTest {

    @Test
    @DisplayName("--fail-on HIGH fails on a HIGH flaw")
    void failOnHighFailsOnAHighFlaw(@TempDir Path dir) throws IOException {
        Path model = CliFixture.writeModel(CliFixture.cyclicModel(), dir, "model.json");
        Path rules = CliFixture.writeRules(dir, "HIGH");

        CliFixture.CliRun run = CliFixture.analyze("analyze",
                "--model", model.toString(),
                "--rules", rules.toString(),
                "--fail-on", "HIGH");

        assertEquals(1, run.exitCode(), "a HIGH flaw trips the gate");
    }

    @Test
    @DisplayName("--fail-on HIGH passes when there is no HIGH flaw")
    void failOnHighPassesWithoutAHighFlaw(@TempDir Path dir) throws IOException {
        Path model = CliFixture.writeModel(CliFixture.acyclicModel(), dir, "model.json");
        Path rules = CliFixture.writeRules(dir, "MEDIUM");

        CliFixture.CliRun run = CliFixture.analyze("analyze",
                "--model", model.toString(),
                "--rules", rules.toString(),
                "--fail-on", "HIGH");

        assertEquals(0, run.exitCode(),
                "a MEDIUM flaw is not a HIGH flaw: " + run.out());
    }

    @Test
    @DisplayName("--fail-on MEDIUM fails where --fail-on HIGH passes")
    void failOnMediumIsStricterThanFailOnHigh(@TempDir Path dir) throws IOException {
        Path model = CliFixture.writeModel(CliFixture.acyclicModel(), dir, "model.json");
        Path rules = CliFixture.writeRules(dir, "MEDIUM");

        CliFixture.CliRun onMedium = CliFixture.analyze("analyze",
                "--model", model.toString(),
                "--rules", rules.toString(),
                "--fail-on", "MEDIUM");
        CliFixture.CliRun onHigh = CliFixture.analyze("analyze",
                "--model", model.toString(),
                "--rules", rules.toString(),
                "--fail-on", "HIGH");

        assertEquals(1, onMedium.exitCode(), "a MEDIUM flaw trips the MEDIUM gate");
        assertEquals(0, onHigh.exitCode(), "a MEDIUM flaw does not trip the HIGH gate");
    }

    @Test
    @DisplayName("--fail-on CRITICAL is stricter than --fail-on HIGH")
    void failOnCriticalIsStricterThanFailOnHigh(@TempDir Path dir) throws IOException {
        Path model = CliFixture.writeModel(CliFixture.cyclicModel(), dir, "model.json");
        Path rules = CliFixture.writeRules(dir, "HIGH");

        CliFixture.CliRun onCritical = CliFixture.analyze("analyze",
                "--model", model.toString(),
                "--rules", rules.toString(),
                "--fail-on", "CRITICAL");
        CliFixture.CliRun onHigh = CliFixture.analyze("analyze",
                "--model", model.toString(),
                "--rules", rules.toString(),
                "--fail-on", "HIGH");

        assertEquals(1, onHigh.exitCode(), "a HIGH flaw trips the HIGH gate");
        assertEquals(0, onCritical.exitCode(), "a HIGH flaw is not a CRITICAL flaw");
    }

    @Test
    @DisplayName("--max-findings counts the findings of the run")
    void maxFindingsCountsTheFindings(@TempDir Path dir) throws IOException {
        // The run produces two findings: the flaw of the rule and the cycle
        // of the packages.
        Path model = CliFixture.writeModel(CliFixture.cyclicModel(), dir, "model.json");
        Path rules = CliFixture.writeRules(dir, "HIGH");

        assertEquals(1, CliFixture.analyze("analyze",
                "--model", model.toString(),
                "--rules", rules.toString(),
                "--max-findings", "0").exitCode(),
                "a limit of zero fails on every finding");

        assertEquals(0, CliFixture.analyze("analyze",
                "--model", model.toString(),
                "--rules", rules.toString(),
                "--max-findings", "2").exitCode(),
                "two findings are not more than two");

        assertEquals(1, CliFixture.analyze("analyze",
                "--model", model.toString(),
                "--rules", rules.toString(),
                "--max-findings", "1").exitCode(),
                "two findings are more than one");
    }

    @Test
    @DisplayName("--fail-on-high still behaves as it did")
    void failOnHighStillBehavesAsBefore(@TempDir Path dir) throws IOException {
        Path high = CliFixture.writeModel(CliFixture.cyclicModel(), dir, "high.json");
        Path highRules = CliFixture.writeRules(dir, "HIGH");
        Path medium = CliFixture.writeModel(CliFixture.acyclicModel(), dir, "medium.json");
        Path mediumRules = CliFixture.writeRules(dir, "MEDIUM");

        assertEquals(1, CliFixture.analyze("analyze",
                "--model", high.toString(),
                "--rules", highRules.toString(),
                "--fail-on-high").exitCode(),
                "a HIGH flaw trips the old gate");

        assertEquals(0, CliFixture.analyze("analyze",
                "--model", medium.toString(),
                "--rules", mediumRules.toString(),
                "--fail-on-high").exitCode(),
                "a MEDIUM flaw does not trip the old gate");
    }

    @Test
    @DisplayName("a run without a gate ends with the code it had before")
    void aRunWithoutAGatePasses(@TempDir Path dir) throws IOException {
        Path model = CliFixture.writeModel(CliFixture.cyclicModel(), dir, "model.json");
        Path rules = CliFixture.writeRules(dir, "HIGH");

        CliFixture.CliRun run = CliFixture.analyze("analyze",
                "--model", model.toString(),
                "--rules", rules.toString());

        assertEquals(0, run.exitCode(), "no gate was asked for, so the run passes");
    }

    @Test
    @DisplayName("the two conditions of the gate combine")
    void theTwoConditionsCombine(@TempDir Path dir) throws IOException {
        Path model = CliFixture.writeModel(CliFixture.acyclicModel(), dir, "model.json");
        Path rules = CliFixture.writeRules(dir, "MEDIUM");

        // The severity is not reached, but the count is.
        assertEquals(1, CliFixture.analyze("analyze",
                "--model", model.toString(),
                "--rules", rules.toString(),
                "--fail-on", "CRITICAL",
                "--max-findings", "0").exitCode(),
                "one of the two conditions is enough to fail the run");

        // Neither condition is reached.
        assertEquals(0, CliFixture.analyze("analyze",
                "--model", model.toString(),
                "--rules", rules.toString(),
                "--fail-on", "CRITICAL",
                "--max-findings", "5").exitCode(),
                "neither condition was reached");
    }

    @Test
    @DisplayName("the console says that a gate is active")
    void theConsoleSaysThatAGateIsActive(@TempDir Path dir) throws IOException {
        Path model = CliFixture.writeModel(CliFixture.acyclicModel(), dir, "model.json");
        Path rules = CliFixture.writeRules(dir, "MEDIUM");

        CliFixture.CliRun run = CliFixture.analyze("analyze",
                "--model", model.toString(),
                "--rules", rules.toString(),
                "--fail-on", "MEDIUM");

        assertTrue(run.out().contains("Gate: exit 1 when"),
                "the console announces the gate: " + run.out());
        assertTrue(run.out().contains("Gate: FAILED"),
                "the console says that the gate stopped the run: " + run.out());
        for (String line : run.out().split("\\R")) {
            if (line.startsWith("Gate:")) {
                assertTrue(line.chars().allMatch(c -> c < 128),
                        "the lines the command adds stay ASCII: " + line);
            }
        }
    }

    @Test
    @DisplayName("a severity nobody knows is rejected")
    void anUnknownSeverityIsRejected(@TempDir Path dir) throws IOException {
        Path model = CliFixture.writeModel(CliFixture.cyclicModel(), dir, "model.json");

        CliFixture.CliRun run = CliFixture.analyze("analyze",
                "--model", model.toString(),
                "--fail-on", "SEVERE");

        assertNotEquals(0, run.exitCode(), "an unknown severity is a usage error");
        assertTrue(run.err().contains("SEVERE"),
                "the message names the severity that was not understood: " + run.err());
        assertTrue(run.err().toLowerCase().contains("unknown severity"),
                "the message says what is wrong: " + run.err());
    }

    @Test
    @DisplayName("a negative count of findings is rejected")
    void aNegativeCountIsRejected(@TempDir Path dir) throws IOException {
        Path model = CliFixture.writeModel(CliFixture.cyclicModel(), dir, "model.json");

        CliFixture.CliRun run = CliFixture.analyze("analyze",
                "--model", model.toString(),
                "--max-findings", "-1");

        assertNotEquals(0, run.exitCode(), "a negative count is a usage error");
        assertTrue(run.err().contains("--max-findings"),
                "the message names the option: " + run.err());
    }
}
