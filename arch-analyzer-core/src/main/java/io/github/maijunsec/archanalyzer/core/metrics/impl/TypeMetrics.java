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

package io.github.maijunsec.archanalyzer.core.metrics.impl;

import io.github.maijunsec.archanalyzer.core.metrics.MetricCalculator;
import io.github.maijunsec.archanalyzer.core.metrics.MetricContext;
import io.github.maijunsec.archanalyzer.core.metrics.MetricScope;
import io.github.maijunsec.archanalyzer.core.model.TypeKind;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;

/**
 * Metrics that describe what kind of type a type is.
 *
 * <p>They exist because several detection strategies only make sense for one
 * kind of type. "Underutilized Interface" is meaningless for a concrete class,
 * so the rule needs a way to ask "is this an interface?" from inside a
 * condition.
 */
public final class TypeMetrics {

    private TypeMetrics() {
    }

    /** 1 when the type is an interface, 0 otherwise. */
    public static final class IsInterface implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "IS_INTERFACE"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Integer compute(TypeNode type, MetricContext ctx) {
            return type.kind() == TypeKind.INTERFACE ? 1 : 0;
        }
    }

    /** 1 when the type is an enumeration, 0 otherwise. */
    public static final class IsEnum implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "IS_ENUM"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Integer compute(TypeNode type, MetricContext ctx) {
            return type.kind() == TypeKind.ENUM ? 1 : 0;
        }
    }

    /**
     * 1 when the type is a structure or a union, 0 otherwise.
     *
     * <p>C and C++ code has no accessors by convention, so a structure with
     * only attributes is the counterpart of the Java data class.
     */
    public static final class IsStruct implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "IS_STRUCT"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Integer compute(TypeNode type, MetricContext ctx) {
            return type.kind() == TypeKind.STRUCT || type.kind() == TypeKind.UNION ? 1 : 0;
        }
    }

    /**
     * 1 when the type is exposed to the other modules, 0 otherwise.
     *
     * <p>The export statement of the language says it, and only the
     * frontend that reads the language knows it. The criterion of the
     * underutilised abstraction needs it: an abstraction that nobody
     * outside its own module may use cannot be underutilised.
     */
    public static final class IsExported implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "IS_EXPORTED"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Integer compute(TypeNode type, MetricContext ctx) {
            return type.isExported() ? 1 : 0;
        }
    }

    /** 1 when the type is abstract, 0 otherwise. */
    public static final class IsAbstract implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "IS_ABSTRACT"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Integer compute(TypeNode type, MetricContext ctx) {
            return type.isAbstract() ? 1 : 0;
        }
    }
}
