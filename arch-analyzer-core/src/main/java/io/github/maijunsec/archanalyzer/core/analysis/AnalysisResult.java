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

package io.github.maijunsec.archanalyzer.core.analysis;

import io.github.maijunsec.archanalyzer.core.detection.Baseline;
import io.github.maijunsec.archanalyzer.core.detection.FlawInstance;
import io.github.maijunsec.archanalyzer.core.quality.QdiCalculator;
import io.github.maijunsec.archanalyzer.core.quality.QualityModel;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.trend.SnapshotComparison;

import java.util.List;
import java.util.Map;

/**
 * Everything one analysis run produced.
 *
 * @param model     the intermediate model that was built
 * @param flaws     the design flaws that were detected
 * @param qdi       the aggregated quality deficit
 * @param metrics   the metric value of every entity, keyed by entity FQN
 * @param pyramid   the metrics pyramid ratios
 * @param baseline  the thresholds that were in effect, and where they come from
 * @param qualityModel the quality model the quality index was aggregated with,
 *                     and where it came from
 * @param snapshotComparison how the run compares with the snapshot of an
 *                     earlier run, when one was compared with
 */
public record AnalysisResult(SystemModel model,
                              List<FlawInstance> flaws,
                              QdiCalculator.QdiResult qdi,
                              Map<String, Map<String, Double>> metrics,
                              PyramidMetrics pyramid,
                              Baseline baseline,
                              QualityModel qualityModel,
                              SnapshotComparison snapshotComparison) {

    public AnalysisResult {
        flaws = List.copyOf(flaws);
        baseline = baseline == null ? Baseline.empty() : baseline;
        qualityModel = qualityModel == null ? QualityModel.empty() : qualityModel;
        snapshotComparison = snapshotComparison == null
                ? SnapshotComparison.none()
                : snapshotComparison;
    }

    /**
     * The result of a run that did not compare itself with a snapshot.
     *
     * <p>The quality model was still there; what is missing is the record of
     * the weights it was aggregated with.
     */
    public AnalysisResult(SystemModel model,
                          List<FlawInstance> flaws,
                          QdiCalculator.QdiResult qdi,
                          Map<String, Map<String, Double>> metrics,
                          PyramidMetrics pyramid,
                          Baseline baseline,
                          QualityModel qualityModel) {
        this(model, flaws, qdi, metrics, pyramid, baseline, qualityModel,
                SnapshotComparison.none());
    }

    /**
     * The result of a run that did not name a quality model.
     *
     * <p>The quality index was still aggregated; what is missing is the
     * record of the weights it was aggregated with.
     */
    public AnalysisResult(SystemModel model,
                          List<FlawInstance> flaws,
                          QdiCalculator.QdiResult qdi,
                          Map<String, Map<String, Double>> metrics,
                          PyramidMetrics pyramid,
                          Baseline baseline) {
        this(model, flaws, qdi, metrics, pyramid, baseline, QualityModel.empty());
    }

    /**
     * The result of a run that did not name a baseline.
     *
     * <p>The thresholds are still in the rules; what is missing is the record
     * of where they came from, which the report shows.
     */
    public AnalysisResult(SystemModel model,
                          List<FlawInstance> flaws,
                          QdiCalculator.QdiResult qdi,
                          Map<String, Map<String, Double>> metrics,
                          PyramidMetrics pyramid) {
        this(model, flaws, qdi, metrics, pyramid, Baseline.empty());
    }

    /**
     * The same run, with another set of findings.
     *
     * <p>The command line uses this to report only what is new since the
     * last snapshot. The rest of the run stays what it was: the quality
     * deficit of the project does not change because the report shows less.
     */
    public AnalysisResult withFlaws(List<FlawInstance> newFlaws) {
        return new AnalysisResult(model, newFlaws, qdi, metrics, pyramid,
                baseline, qualityModel, snapshotComparison);
    }

    /** The same run, with a comparison against a snapshot. */
    public AnalysisResult withSnapshotComparison(SnapshotComparison comparison) {
        return new AnalysisResult(model, flaws, qdi, metrics, pyramid,
                baseline, qualityModel, comparison);
    }

    /**
     * The pyramid ratios, which summarise the system the way inFusion does.
     *
     * <p>The methods are the behavioural entities of the system: the members of
     * the types and the free functions. The free functions are counted on
     * their own, because a system that holds much of its code outside of its
     * classes would otherwise look as if it had far more methods per class
     * than it really has.
     */
    public record PyramidMetrics(long packages,
                                 long classes,
                                 long methods,
                                 long freeFunctions,
                                 long linesOfCode,
                                 long cyclomaticComplexity,
                                 long calls,
                                 long fanOut,
                                 double classesPerPackage,
                                 double methodsPerClass,
                                 double linesPerMethod,
                                 double complexityDensity,
                                 double couplingIntensity,
                                 double couplingDispersion,
                                 double averageInheritanceWidth,
                                 double averageInheritanceHeight) {
    }
}
