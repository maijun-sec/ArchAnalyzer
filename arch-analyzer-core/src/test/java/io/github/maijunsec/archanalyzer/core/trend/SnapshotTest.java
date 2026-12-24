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

package io.github.maijunsec.archanalyzer.core.trend;

import io.github.maijunsec.archanalyzer.core.analysis.AnalysisResult;
import io.github.maijunsec.archanalyzer.core.detection.FlawInstance;
import io.github.maijunsec.archanalyzer.core.detection.Severity;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeKind;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import io.github.maijunsec.archanalyzer.core.quality.QdiCalculator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for the historical baseline: the snapshot a team accumulates and the
 * comparison with it.
 *
 * <p>The mechanism analysis asks for a third layer of thresholds - the one a
 * team builds up itself - and for the command line to compare a run with the
 * last snapshot and to report only what is new. These tests are about that
 * comparison: what it counts as new, what it counts as fixed, and what it
 * says when the two runs were not compared against the same thresholds.
 */
class SnapshotTest {

    @Test
    @DisplayName("a snapshot keeps the findings, the thresholds and the shape")
    void aSnapshotKeepsWhatTheComparisonNeeds() {
        Snapshot snapshot = Snapshot.of(resultWith("GOD_CLASS", "p.A"));
        assertEquals(1, snapshot.findings().size());
        assertEquals("GOD_CLASS", snapshot.findings().get(0).flawId());
        assertEquals("p.A", snapshot.findings().get(0).entity());
        assertEquals("academic", snapshot.baselineName());
        assertEquals(1, snapshot.shape().types());
        assertEquals(100, snapshot.shape().linesOfCode());
        assertEquals(1, snapshot.flawCounts().get("GOD_CLASS"));
    }

    @Test
    @DisplayName("a snapshot file can be written and read back")
    void aSnapshotSurvivesTheFile(@TempDir Path dir) throws IOException {
        Snapshot snapshot = Snapshot.of(resultWith("GOD_CLASS", "p.A"));
        Path file = dir.resolve("snapshot.json");
        SnapshotIO.write(snapshot, file);

        Snapshot read = SnapshotIO.read(file);
        assertEquals(snapshot.system(), read.system());
        assertEquals(snapshot.language(), read.language());
        assertEquals(snapshot.baselineName(), read.baselineName());
        assertEquals(snapshot.thresholds(), read.thresholds());
        assertEquals(snapshot.qdiTotal(), read.qdiTotal(), 1e-9);
        assertEquals(snapshot.qdiNormalized(), read.qdiNormalized(), 1e-9);
        assertEquals(snapshot.flawCounts(), read.flawCounts());
        assertEquals(snapshot.findings(), read.findings());
        assertEquals(snapshot.shape(), read.shape());
    }

    @Test
    @DisplayName("a finding the snapshot does not know is new")
    void anUnknownFindingIsNew() {
        Snapshot snapshot = Snapshot.of(resultWith("GOD_CLASS", "p.A"));
        AnalysisResult today = resultWith("GOD_CLASS", "p.B");

        SnapshotComparison comparison = SnapshotComparison.of(snapshot, "s.json", today);
        assertEquals(1, comparison.newFindings().size());
        assertEquals("p.B", comparison.newFindings().get(0).entityFqn());
        // The finding of the snapshot is in another entity, so it is gone:
        // it was fixed, and a new one took its place.
        assertEquals(1, comparison.fixedFindings().size());
        assertEquals("p.A", comparison.fixedFindings().get(0).entity());
        assertEquals(1, comparison.totalFindings());
    }

    @Test
    @DisplayName("a finding the snapshot knows is not new")
    void aKnownFindingIsNotNew() {
        Snapshot snapshot = Snapshot.of(resultWith("GOD_CLASS", "p.A"));
        AnalysisResult today = resultWith("GOD_CLASS", "p.A");

        SnapshotComparison comparison = SnapshotComparison.of(snapshot, "s.json", today);
        assertTrue(comparison.newFindings().isEmpty(), "nothing is new");
        assertTrue(comparison.fixedFindings().isEmpty(), "nothing was fixed");
    }

    @Test
    @DisplayName("a finding the snapshot knew and the run does not have is fixed")
    void aVanishedFindingIsFixed() {
        Snapshot snapshot = Snapshot.of(resultWith("GOD_CLASS", "p.A"));
        AnalysisResult today = resultWith("OTHER_FLAW", "p.C");

        SnapshotComparison comparison = SnapshotComparison.of(snapshot, "s.json", today);
        assertEquals(1, comparison.fixedFindings().size());
        assertEquals("GOD_CLASS", comparison.fixedFindings().get(0).flawId());
        assertEquals("p.A", comparison.fixedFindings().get(0).entity());
    }

    @Test
    @DisplayName("the comparison says when the two runs used different thresholds")
    void differentThresholdsAreSaidOut() {
        Snapshot snapshot = Snapshot.of(resultWith("GOD_CLASS", "p.A"));
        AnalysisResult today = resultWith("GOD_CLASS", "p.A");
        AnalysisResult other = new AnalysisResult(today.model(), today.flaws(),
                today.qdi(), today.metrics(), today.pyramid(),
                new io.github.maijunsec.archanalyzer.core.detection.Baseline("adaptive", "",
                        Map.of("FEW", 3.0), Map.of(), 30),
                today.qualityModel(), today.snapshotComparison());

        assertTrue(SnapshotComparison.of(snapshot, "s.json", today).sameThresholds(),
                "the same thresholds are the same");
        assertFalse(SnapshotComparison.of(snapshot, "s.json", other).sameThresholds(),
                "other thresholds are not the same");
    }

    @Test
    @DisplayName("the comparison says how much the quality deficit moved")
    void theComparisonSaysHowMuchItMoved() {
        Snapshot snapshot = Snapshot.of(resultWith("GOD_CLASS", "p.A"));
        SnapshotComparison comparison =
                SnapshotComparison.of(snapshot, "s.json", resultWith("GOD_CLASS", "p.A"));
        assertEquals(0.0, comparison.qdiDelta(), 1e-9);
    }

    /** A run with one finding of the given kind in the given entity. */
    private AnalysisResult resultWith(String flawId, String entityFqn) {
        SystemModel model = new SystemModel("test");
        PackageNode pkg = new PackageNode("p", "p", PackageNode.Kind.PACKAGE,
                null, null, -1, -1);
        model.addPackage(pkg);
        TypeNode type = new TypeNode(entityFqn, "A", TypeKind.CLASS, false, pkg,
                "A.java", 1, 100);
        model.addType(type);

        FlawInstance flaw = new FlawInstance(flawId, "A flaw", type, "A.java:1",
                Severity.HIGH, 1.0, 0.0, Map.of(), List.of(), "fix it", "a rule", "academic");
        QdiCalculator.QdiResult qdi = new QdiCalculator.QdiResult(
                10.0, 2.0, 2.0, 100, 100, Map.of(flawId, 1), Map.of(flawId, 1.0),
                List.of(new QdiCalculator.QdiResult.FlawImpact(flawId, 1, 1.0, 1.0)),
                Map.of(), Map.of());
        AnalysisResult.PyramidMetrics pyramid = new AnalysisResult.PyramidMetrics(
                1, 1, 1, 0, 100, 5, 4, 1, 1.0, 1.0, 100.0, 0.05, 0.1, 0.2, 1.0, 1.0);
        return new AnalysisResult(model, List.of(flaw), qdi, Map.of(), pyramid,
                io.github.maijunsec.archanalyzer.core.detection.BaselineLoader.bundled());
    }
}
