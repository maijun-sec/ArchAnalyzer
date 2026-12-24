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
import io.github.maijunsec.archanalyzer.core.model.ModelEntity;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The values a rule can read while it is being evaluated.
 *
 * <p>Resolving names lazily means a rule only pays for the metrics it actually
 * mentions, and a typo raises an error instead of silently evaluating to zero.
 */
public final class EvaluationContext {

    private final ModelEntity entity;
    private final MetricContext metricContext;
    private final MetricRegistry registry;
    private final Map<String, Object> variables = new LinkedHashMap<>();
    private final Map<String, Object> resolved = new LinkedHashMap<>();

    public EvaluationContext(ModelEntity entity, MetricContext metricContext, MetricRegistry registry) {
        this.entity = entity;
        this.metricContext = metricContext;
        this.registry = registry;
    }

    public ModelEntity entity() { return entity; }

    /** Reads a metric value by id for the current entity. */
    public double metric(String metricId) {
        Object cached = resolved.get(metricId);
        if (cached instanceof Number number) {
            return number.doubleValue();
        }
        MetricCalculator<?, ?> calculator = registry.find(metricId, entity);
        if (calculator == null) {
            throw new IllegalArgumentException(
                    "unknown metric '" + metricId + "' for " + entity.getClass().getSimpleName());
        }
        double value = compute(calculator);
        resolved.put(metricId, value);
        return value;
    }

    /**
     * Resolves a name to a number: a registered metric first, then a rule constant.
     *
     * <p>Rules therefore write metric ids and threshold constants with the same
     * syntax, and the parser does not need to know which is which.
     */
    public double resolve(String name) {
        if (registry.find(name, entity) != null) {
            return metric(name);
        }
        if (variables.containsKey(name)) {
            Object value = variables.get(name);
            if (value instanceof Number number) {
                return number.doubleValue();
            }
            return Boolean.parseBoolean(String.valueOf(value)) ? 1.0 : 0.0;
        }
        throw new IllegalArgumentException(
                "unknown metric or constant '" + name + "' for " + entity.getClass().getSimpleName());
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private double compute(MetricCalculator calculator) {
        Object result = metricContext.value(calculator, entity);
        return result instanceof Number number ? number.doubleValue() : Double.NaN;
    }

    /** Declares a named constant that a rule may reference. */
    public EvaluationContext with(String name, Object value) {
        variables.put(name, value);
        return this;
    }

    /** Looks up a declared constant. */
    public Object variable(String name) {
        if (!variables.containsKey(name)) {
            throw new IllegalArgumentException("unknown variable '" + name + "'");
        }
        return variables.get(name);
    }

    /** All metric values read so far, for the finding's evidence map. */
    public Map<String, Object> evidence() {
        return Map.copyOf(resolved);
    }

    /** The metric registry in use. */
    public MetricRegistry registry() { return registry; }
}
