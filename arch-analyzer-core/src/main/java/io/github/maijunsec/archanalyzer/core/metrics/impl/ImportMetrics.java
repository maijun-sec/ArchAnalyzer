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
import io.github.maijunsec.archanalyzer.core.model.TypeNode;

/**
 * The imports of a file that nothing in the file uses.
 *
 * <p>An import that binds a name the file never mentions is dead weight: it
 * says a dependency that does not exist, it hides where a type comes from, and
 * it breaks when somebody moves the type.
 *
 * <p>Only the frontend can tell, because only it reads the imports of a file
 * and the names the file mentions. The model keeps the fact; this is the
 * measure on top of it.
 */
public final class ImportMetrics {

    private ImportMetrics() {
    }

    /**
     * The number of imports of the file of the type that nothing in the file
     * uses.
     */
    public static final class UnusedImports implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "UNUSED_IMPORTS"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Integer compute(TypeNode type, MetricContext ctx) {
            return type.unusedImports().size();
        }
    }
}
