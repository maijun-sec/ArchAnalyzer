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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A run compared with the snapshot of an earlier run.
 *
 * <p>The comparison answers the question the mechanism analysis asks: what
 * is new since the last time, and what has been fixed. The findings that the
 * snapshot does not know are the new ones; the ones the snapshot knows and
 * the run does not have are the fixed ones.
 *
 * <p>The thresholds are compared as well. Two runs that were compared
 * against different thresholds do not say the same thing, so the comparison
 * says so instead of pretending that the difference is a change of the code.
 *
 * @param snapshot      where the snapshot came from
 * @param sameThresholds whether both runs used the same thresholds
 * @param newFindings   the findings the snapshot did not know
 * @param fixedFindings the findings the snapshot knew and the run does not have
 * @param qdiDelta      how much the quality deficit per thousand lines moved
 * @param totalFindings how many findings the run produced in all
 */
public record SnapshotComparison(String snapshot,
                                 boolean sameThresholds,
                                 List<FlawInstance> newFindings,
                                 List<Snapshot.Finding> fixedFindings,
                                 double qdiDelta,
                                 int totalFindings) {

    public SnapshotComparison {
        newFindings = List.copyOf(newFindings == null ? List.of() : newFindings);
        fixedFindings = List.copyOf(fixedFindings == null ? List.of() : fixedFindings);
        snapshot = snapshot == null ? "" : snapshot;
    }

    /** A comparison that was not made. */
    public static SnapshotComparison none() {
        return new SnapshotComparison("", true, List.of(), List.of(), 0.0, 0);
    }

    /**
     * Compares a run with a snapshot.
     *
     * @param snapshot  the snapshot of the earlier run
     * @param source    where the snapshot came from, for the report
     * @param result    the run of today
     */
    public static SnapshotComparison of(Snapshot snapshot, String source, AnalysisResult result) {
        Set<String> known = snapshot.keys();
        List<FlawInstance> fresh = new ArrayList<>();
        for (FlawInstance flaw : result.flaws()) {
            if (!known.contains(flaw.flawId() + "@" + flaw.entityFqn())) {
                fresh.add(flaw);
            }
        }

        Set<String> current = new java.util.LinkedHashSet<>();
        for (FlawInstance flaw : result.flaws()) {
            current.add(flaw.flawId() + "@" + flaw.entityFqn());
        }
        List<Snapshot.Finding> fixed = new ArrayList<>();
        for (Snapshot.Finding finding : snapshot.findings()) {
            if (!current.contains(finding.key())) {
                fixed.add(finding);
            }
        }

        boolean sameThresholds = snapshot.baselineName().equals(result.baseline().name())
                && snapshot.thresholds().equals(result.baseline().constants());
        double delta = result.qdi().normalized() - snapshot.qdiNormalized();
        return new SnapshotComparison(source, sameThresholds, fresh, fixed,
                delta, result.flaws().size());
    }

    /** The new findings of each kind. */
    public Map<String, Integer> newCountsByKind() {
        Map<String, Integer> counts = new java.util.LinkedHashMap<>();
        for (FlawInstance flaw : newFindings) {
            counts.merge(flaw.flawId(), 1, Integer::sum);
        }
        return counts;
    }
}
