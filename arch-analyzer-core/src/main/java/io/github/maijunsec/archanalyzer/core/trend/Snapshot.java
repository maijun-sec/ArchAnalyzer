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

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The state of a project at one point in time, as a team accumulates it.
 *
 * <p>The mechanism analysis asks for a third layer of thresholds - the
 * historical baseline a team builds up - and for the command line to compare
 * a run with the last snapshot and to report only what is new. A snapshot is
 * what that comparison reads: the findings of the run, the thresholds that
 * produced them, and the shape of the project.
 *
 * <p>The thresholds travel with the snapshot on purpose: two runs that were
 * compared against different thresholds do not say the same thing, and the
 * comparison has to be able to say so.
 *
 * @param system       the name of the project that was analysed
 * @param language     the language of that project
 * @param timestamp    when the snapshot was taken
 * @param baselineName the name of the threshold baseline that was in effect
 * @param thresholds   the constants of that baseline
 * @param qdiTotal     the quality deficit of the run
 * @param qdiNormalized the quality deficit per thousand lines
 * @param flawCounts   how many findings of each kind the run produced
 * @param findings     the findings, reduced to what identifies them
 * @param shape        the size of the project at that point in time
 */
public record Snapshot(String system,
                       String language,
                       String timestamp,
                       String baselineName,
                       Map<String, Double> thresholds,
                       double qdiTotal,
                       double qdiNormalized,
                       Map<String, Integer> flawCounts,
                       List<Finding> findings,
                       Shape shape) {

    public Snapshot {
        thresholds = Collections.unmodifiableMap(
                new LinkedHashMap<>(thresholds == null ? Map.of() : thresholds));
        flawCounts = Collections.unmodifiableMap(
                new LinkedHashMap<>(flawCounts == null ? Map.of() : flawCounts));
        findings = List.copyOf(findings == null ? List.of() : findings);
        system = system == null ? "" : system;
        language = language == null ? "" : language;
        timestamp = timestamp == null ? "" : timestamp;
        baselineName = baselineName == null ? "" : baselineName;
    }

    /**
     * The snapshot of one run.
     *
     * <p>The finding is reduced to the kind of the flaw and the entity it was
     * found in: those two say the same thing across two runs, while the
     * location and the score move as soon as the code moves.
     */
    public static Snapshot of(AnalysisResult result) {
        List<Finding> findings = new ArrayList<>();
        for (FlawInstance flaw : result.flaws()) {
            findings.add(new Finding(flaw.flawId(), flaw.entityFqn(),
                    flaw.severity() == null ? "" : flaw.severity().name()));
        }
        var pyramid = result.pyramid();
        return new Snapshot(
                result.model().name(),
                result.model().language(),
                LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME),
                result.baseline().name(),
                result.baseline().constants(),
                result.qdi().total(),
                result.qdi().normalized(),
                result.qdi().flawCounts(),
                findings,
                new Shape(pyramid.packages(), pyramid.classes(), pyramid.methods(),
                        pyramid.linesOfCode()));
    }

    /** The findings, as the set of keys that identify them. */
    public java.util.Set<String> keys() {
        java.util.Set<String> keys = new java.util.LinkedHashSet<>();
        for (Finding finding : findings) {
            keys.add(finding.key());
        }
        return keys;
    }

    /**
     * The size of the project at that point in time.
     *
     * @param packages     the number of packages
     * @param types        the number of types
     * @param methods      the number of behavioural entities
     * @param linesOfCode  the number of lines
     */
    public record Shape(long packages, long types, long methods, long linesOfCode) {
    }

    /**
     * One finding, reduced to what identifies it.
     *
     * @param flawId   the kind of the flaw
     * @param entity   the entity it was found in
     * @param severity the severity band it fell into
     */
    public record Finding(String flawId, String entity, String severity) {

        public Finding {
            flawId = flawId == null ? "" : flawId;
            entity = entity == null ? "" : entity;
            severity = severity == null ? "" : severity;
        }

        /** The key that identifies the finding across two runs. */
        public String key() {
            return flawId + "@" + entity;
        }
    }
}
