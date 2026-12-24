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
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import io.github.maijunsec.archanalyzer.core.model.Visibility;

/**
 * The measures of how much of a type is visible from the outside.
 *
 * <p>A type that keeps its state private and offers accessors for it is
 * encapsulated; a type that hands its attributes out is not. The measure
 * here counts the side that is exposed, so that a rule can compare what a
 * type hands out with what it controls.
 *
 * <p>The visibility comes from the frontend, because only the frontend knows
 * the access rules of the language. A frontend that states nothing leaves
 * every attribute at the package level, which is the level that is visible
 * to the package but not to the world. A language that has no access rules at
 * all, such as JavaScript, states the attributes of a class as public,
 * because the language hides nothing; the number of the public attributes is
 * then the number of all of them, which is what the language says.
 *
 * <p>The count of the attributes that are <em>not</em> visible is not a
 * measure of its own: it is the number of the attributes minus the number
 * of the public ones, and both numbers are already in the model. A measure
 * that only restates two others is not added.
 */
public final class VisibilityMetrics {

    private VisibilityMetrics() {
    }

    /**
     * Number of the attributes of a type that everyone can see.
     *
     * <p>This is the measure the literature calls NPA, the number of public
     * attributes; it is the size metric of the defect prediction studies
     * that use it next to NOC, DIT and LCOM.
     */
    public static final class Npa implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "NPA"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }
        @Override public Integer compute(TypeNode type, MetricContext ctx) {
            int count = 0;
            for (StructuralNode field : type.fields()) {
                if (field.visibility() == Visibility.PUBLIC) {
                    count++;
                }
            }
            return count;
        }
    }

}
