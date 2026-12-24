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

package io.github.maijunsec.archanalyzer.core.metrics;

import io.github.maijunsec.archanalyzer.core.model.ModelEntity;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Holds the available metric calculators and resolves them by id and scope.
 *
 * <p>Ids are matched case-insensitively so that rule files can use lowercase names
 * such as {@code wmc} without caring about the canonical spelling.
 *
 * <p>The same id may exist at more than one scope. Cyclomatic complexity is the
 * obvious case: a method has its own complexity, and a class has the sum of its
 * methods' complexity. Both are called {@code cyclo}, and a rule picks the one
 * that matches the scope it is applied to.
 */
public final class MetricRegistry {

    private final List<MetricCalculator<?, ?>> calculators = new ArrayList<>();
    private final Map<String, List<MetricCalculator<?, ?>>> byId = new LinkedHashMap<>();

    public MetricRegistry register(MetricCalculator<?, ?> calculator) {
        calculators.add(calculator);
        byId.computeIfAbsent(key(calculator.id()), k -> new ArrayList<>()).add(calculator);
        return this;
    }

    public MetricRegistry registerAll(List<MetricCalculator<?, ?>> toRegister) {
        toRegister.forEach(this::register);
        return this;
    }

    public List<MetricCalculator<?, ?>> calculators() { return calculators; }

    /** The calculator registered under the given id, if any. */
    public Optional<MetricCalculator<?, ?>> find(String id) {
        List<MetricCalculator<?, ?>> found = byId.get(key(id));
        return found == null || found.isEmpty() ? Optional.empty() : Optional.of(found.get(0));
    }

    /**
     * The calculator for an id whose scope matches the entity's kind.
     */
    public MetricCalculator<?, ?> find(String id, ModelEntity entity) {
        List<MetricCalculator<?, ?>> candidates = byId.get(key(id));
        if (candidates == null) {
            return null;
        }
        for (MetricCalculator<?, ?> calculator : candidates) {
            if (isCompatible(calculator.scope(), entity)) {
                return calculator;
            }
        }
        return null;
    }

    /** Whether a metric of that scope can be computed for that entity. */
    private boolean isCompatible(MetricScope scope, ModelEntity entity) {
        return switch (entity) {
            case io.github.maijunsec.archanalyzer.core.model.TypeNode ignored -> scope == MetricScope.TYPE;
            case io.github.maijunsec.archanalyzer.core.model.BehaviouralNode ignored -> scope == MetricScope.METHOD;
            case io.github.maijunsec.archanalyzer.core.model.PackageNode ignored -> scope == MetricScope.PACKAGE;
            case io.github.maijunsec.archanalyzer.core.model.StructuralNode ignored -> scope == MetricScope.TYPE;
            case io.github.maijunsec.archanalyzer.core.model.SystemEntity ignored -> scope == MetricScope.SYSTEM;
        };
    }

    /** All calculators defined at one scope. */
    public List<MetricCalculator<?, ?>> byScope(MetricScope scope) {
        List<MetricCalculator<?, ?>> out = new ArrayList<>();
        for (MetricCalculator<?, ?> calculator : calculators) {
            if (calculator.scope() == scope) {
                out.add(calculator);
            }
        }
        return out;
    }

    private static String key(String id) {
        return id.toLowerCase(Locale.ROOT);
    }
}