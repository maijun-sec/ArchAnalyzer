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

package io.github.maijunsec.archanalyzer.core.detection;

import io.github.maijunsec.archanalyzer.core.metrics.MetricCalculator;
import io.github.maijunsec.archanalyzer.core.metrics.MetricContext;
import io.github.maijunsec.archanalyzer.core.metrics.MetricRegistry;
import io.github.maijunsec.archanalyzer.core.metrics.MetricScope;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The project-adaptive baseline.
 *
 * <p>The mechanism analysis argues that fixed thresholds misfire across
 * projects: the same number that is right for one codebase is wrong for
 * another. The answer it gives is to take the threshold from the
 * distribution of the project under analysis instead of from the literature,
 * and to fall back to the academic baseline when there are too few values to
 * speak of a distribution.
 *
 * <p>Three thresholds are resolved this way, and only three, because they
 * are the ones the analysis names:
 *
 * <ul>
 *   <li>VERY_HIGH from the 90th percentile of WMC,</li>
 *   <li>FEW from the 90th percentile of the class-level ATFD,</li>
 *   <li>TIGHT_COHESION from the 10th percentile of TCC.</li>
 * </ul>
 *
 * <p>Every other threshold keeps its academic value. Those are the structural
 * ones - the size of a blob class, the depth of a hierarchy - and a structural
 * judgement does not depend on how the project happens to be shaped.
 */
public final class AdaptiveBaseline {

    /** The name this baseline reports itself under. */
    public static final String NAME = "project-adaptive";

    /**
     * How one constant is resolved from the distribution of the project.
     *
     * @param constant the name of the constant in the baseline
     * @param metric   the metric whose distribution is used
     * @param quantile the quantile of that distribution
     * @param scope    the kind of entity the distribution is taken over
     */
    private record Resolution(String constant,
                              String metric,
                              double quantile,
                              MetricScope scope) {
    }

    /** The resolutions the mechanism analysis prescribes. */
    private static final List<Resolution> RESOLUTIONS = List.of(
            new Resolution("VERY_HIGH", "WMC", 0.90, MetricScope.TYPE),
            new Resolution("FEW", "ATFD_MAX", 0.90, MetricScope.TYPE),
            new Resolution("TIGHT_COHESION", "TCC", 0.10, MetricScope.TYPE));

    private AdaptiveBaseline() {
    }

    /**
     * Builds the adaptive baseline of a project.
     *
     * @param model    the model of the project under analysis
     * @param context  the metric context of that model
     * @param registry the metrics that can be computed
     * @param academic the academic baseline, which supplies the fallbacks
     * @return a baseline whose constants are the quantiles of the project
     */
    public static Baseline from(SystemModel model,
                                MetricContext context,
                                MetricRegistry registry,
                                Baseline academic) {
        Map<String, Double> constants = new LinkedHashMap<>(academic.constants());
        Map<String, String> sources = new LinkedHashMap<>(academic.sources());

        for (Resolution resolution : RESOLUTIONS) {
            List<Double> values = values(model, context, registry, resolution);
            double fallback = academic.constant(resolution.constant());
            double computed = quantile(values, resolution.quantile(), fallback, academic.minSamples());
            // A zero bound is not a calibration. The thresholds of this layer
            // are compared with measures that are never negative, so a bound
            // of zero makes every criterion that uses it unsatisfiable: the
            // rule is not tuned, it is switched off. The academic value stays,
            // and the report says so.
            double value = computed <= 0 && fallback > 0 ? fallback : computed;
            constants.put(resolution.constant(), value);
            sources.put(resolution.constant(),
                    describe(resolution, values, computed, value, fallback, academic.minSamples()));
        }

        String description = "The thresholds of the academic baseline, "
                + "replaced by the quantiles of the project under analysis.";
        return new Baseline(NAME, description, constants, sources, academic.minSamples());
    }

    /**
     * The values of the metric over the entities of the project.
     */
    private static List<Double> values(SystemModel model,
                                        MetricContext context,
                                        MetricRegistry registry,
                                        Resolution resolution) {
        List<Double> values = new ArrayList<>();
        if (resolution.scope() == MetricScope.TYPE) {
            for (TypeNode type : model.types()) {
                addValue(values, context, registry, resolution.metric(), type);
            }
        } else {
            for (BehaviouralNode member : context.allMembers()) {
                addValue(values, context, registry, resolution.metric(), member);
            }
        }
        return values;
    }

    private static void addValue(List<Double> values,
                                  MetricContext context,
                                  MetricRegistry registry,
                                  String metricId,
                                  io.github.maijunsec.archanalyzer.core.model.ModelEntity entity) {
        MetricCalculator<?, ?> calculator = registry.find(metricId, entity);
        if (calculator == null) {
            return;
        }
        double value = context.computeUnchecked(calculator, entity);
        if (!Double.isNaN(value)) {
            values.add(value);
        }
    }

    /**
     * A quantile of a distribution, with the academic baseline as the fallback.
     *
     * <p>The index is the one the mechanism analysis gives: the quantile is
     * taken of the sorted values, rounded to the nearest index.
     *
     * @param values     the values of the distribution
     * @param q          the quantile
     * @param fallback   the value to use when there are too few values
     * @param minSamples how many values a distribution needs
     */
    public static double quantile(List<Double> values,
                                  double q,
                                  double fallback,
                                  int minSamples) {
        if (values.size() < minSamples || values.isEmpty()) {
            return fallback;
        }
        List<Double> sorted = new ArrayList<>(values);
        Collections.sort(sorted);
        int index = (int) Math.round(q * (sorted.size() - 1));
        return sorted.get(index);
    }

    /** What the report says about one resolved threshold. */
    private static String describe(Resolution resolution,
                                   List<Double> values,
                                   double computed,
                                   double value,
                                   double fallback,
                                   int minSamples) {
        String kind = resolution.scope() == MetricScope.TYPE ? " types" : " methods";
        StringBuilder text = new StringBuilder();
        if (values.size() < minSamples) {
            text.append("Adaptive: only ").append(values.size()).append(kind)
                .append(" in the sample (at least ").append(minSamples)
                .append(" needed), so the academic baseline ")
                .append(Baseline.format(fallback))
                .append(" is used");
            return text.toString();
        }
        text.append("Adaptive: the P")
            .append((int) Math.round(resolution.quantile() * 100))
            .append(" quantile of ").append(resolution.metric())
            .append(" (sample of ").append(values.size()).append(kind).append(") = ")
            .append(Baseline.format(computed));
        if (computed <= 0 && fallback > 0) {
            text.append(" -> a bound of zero makes every criterion that uses it ")
                .append("unsatisfiable (that switches the rule off instead of tuning it), ")
                .append("so the academic baseline ").append(Baseline.format(value)).append(" is used");
        } else if (Double.compare(value, fallback) != 0) {
            text.append(" (academic baseline ").append(Baseline.format(fallback)).append(")");
        }
        return text.toString();
    }
}
