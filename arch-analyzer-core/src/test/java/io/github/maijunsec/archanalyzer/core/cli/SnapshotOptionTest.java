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
import io.github.maijunsec.archanalyzer.core.detection.BaselineLoader;
import io.github.maijunsec.archanalyzer.core.trend.Snapshot;
import io.github.maijunsec.archanalyzer.core.trend.SnapshotIO;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The historical baseline on the command line.
 *
 * <p>The mechanism analysis asks for it: a team keeps the snapshot of every
 * run, and the question the command line has to answer is what is new since
 * the last one.
 */
class SnapshotOptionTest {

    @Test
    @DisplayName("a run can write the snapshot of itself")
    void aRunCanWriteItsSnapshot(@TempDir Path dir) throws IOException {
        Path model = CliFixture.writeModel(CliFixture.cyclicModel(), dir, "model.json");
        Path rules = CliFixture.writeRules(dir, "HIGH");
        Path snapshot = dir.resolve("snapshot.json");

        CliFixture.CliRun run = CliFixture.analyze("analyze",
                "--model", model.toString(),
                "--rules", rules.toString(),
                "--save-snapshot", snapshot.toString());

        assertEquals(0, run.exitCode(), "the run itself did not fail: " + run.err());
        assertTrue(Files.isRegularFile(snapshot), "the snapshot was written");

        Snapshot saved = SnapshotIO.read(snapshot);
        // The cyclic fixture produces the test flaw and the cycle of the
        // packages, so the snapshot holds two findings.
        assertEquals(2, saved.findings().size(), "the run produced two findings");
        assertTrue(saved.findings().stream()
                        .anyMatch(finding -> finding.flawId().equals(CliFixture.TEST_FLAW_ID)),
                "the snapshot holds the test flaw: " + saved.findings());
        assertEquals("academic", saved.baselineName());
    }

    @Test
    @DisplayName("a finding the snapshot knows is not reported as new")
    void aKnownFindingIsNotNew(@TempDir Path dir) throws IOException {
        Path model = CliFixture.writeModel(CliFixture.cyclicModel(), dir, "model.json");
        Path rules = CliFixture.writeRules(dir, "HIGH");
        Path snapshot = dir.resolve("snapshot.json");
        Path report = dir.resolve("report.json");

        CliFixture.analyze("analyze",
                "--model", model.toString(),
                "--rules", rules.toString(),
                "--save-snapshot", snapshot.toString());

        CliFixture.CliRun run = CliFixture.analyze("analyze",
                "--model", model.toString(),
                "--rules", rules.toString(),
                "--snapshot", snapshot.toString(),
                "--only-new",
                "-o", report.toString());

        assertEquals(0, run.exitCode(), "the run itself did not fail: " + run.err());
        assertTrue(run.out().contains("0 new"),
                "the console says that nothing is new: " + run.out());
        assertEquals(List.of(), run.flawIds(report),
                "the report holds no finding, because the snapshot knows it");
    }

    @Test
    @DisplayName("a finding the snapshot does not know is reported as new")
    void anUnknownFindingIsNew(@TempDir Path dir) throws IOException {
        Path model = CliFixture.writeModel(CliFixture.cyclicModel(), dir, "model.json");
        Path rules = CliFixture.writeRules(dir, "HIGH");
        Path snapshot = dir.resolve("old.json");
        Path report = dir.resolve("report.json");

        // A snapshot of a run that found nothing.
        SnapshotIO.write(new Snapshot("old", "java", "2026-01-01T00:00:00", "academic",
                Map.of(), 0.0, 0.0, Map.of(), List.of(),
                new Snapshot.Shape(0, 0, 0, 0)), snapshot);

        CliFixture.CliRun run = CliFixture.analyze("analyze",
                "--model", model.toString(),
                "--rules", rules.toString(),
                "--snapshot", snapshot.toString(),
                "--only-new",
                "-o", report.toString());

        assertEquals(0, run.exitCode(), "the run itself did not fail: " + run.err());
        assertTrue(run.out().contains("2 new"),
                "the console says that two findings are new: " + run.out());
        List<String> ids = run.flawIds(report);
        assertTrue(ids.contains(CliFixture.TEST_FLAW_ID),
                "the report holds the new finding: " + ids);
        JsonNode comparison = new ObjectMapper().readTree(report.toFile())
                .get("snapshotComparison");
        assertEquals(2, comparison.get("newFindings").asInt(),
                "the report says how many findings are new");
        assertEquals(2, comparison.get("totalFindings").asInt(),
                "the report says how many findings the run produced in all");
    }

    @Test
    @DisplayName("the report says how the run compares with the snapshot")
    void theReportSaysHowTheRunCompares(@TempDir Path dir) throws IOException {
        Path model = CliFixture.writeModel(CliFixture.cyclicModel(), dir, "model.json");
        Path rules = CliFixture.writeRules(dir, "HIGH");
        Path snapshot = dir.resolve("old.json");
        Path report = dir.resolve("report.json");

        // The snapshot of a run that used the same thresholds and found
        // nothing: the thresholds travel with the snapshot, so that a
        // comparison can say when the two runs are not comparable.
        SnapshotIO.write(new Snapshot("old", "java", "2026-01-01T00:00:00", "academic",
                BaselineLoader.bundled().constants(), 0.0, 0.0, Map.of(), List.of(),
                new Snapshot.Shape(0, 0, 0, 0)), snapshot);

        CliFixture.analyze("analyze",
                "--model", model.toString(),
                "--rules", rules.toString(),
                "--snapshot", snapshot.toString(),
                "-o", report.toString());

        JsonNode root = new ObjectMapper().readTree(report.toFile());
        JsonNode comparison = root.get("snapshotComparison");
        assertTrue(comparison != null, "the report holds the comparison");
        assertEquals(2, comparison.get("newFindings").asInt());
        assertEquals(2, comparison.get("totalFindings").asInt());
        assertTrue(comparison.get("sameThresholds").asBoolean(),
                "both runs used the academic baseline");
    }

    @Test
    @DisplayName("--only-new without a snapshot is a usage error")
    void onlyNewNeedsASnapshot(@TempDir Path dir) throws IOException {
        Path model = CliFixture.writeModel(CliFixture.cyclicModel(), dir, "model.json");

        CliFixture.CliRun run = CliFixture.analyze("analyze",
                "--model", model.toString(),
                "--only-new");

        assertEquals(2, run.exitCode(), "the command line refuses the run");
        assertTrue(run.err().contains("--only-new needs --snapshot"),
                "the error says what is missing: " + run.err());
    }
}
