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
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * The measures of the accesses to global data.
 *
 * <p>A global variable is one that belongs to no type: it stands at file scope
 * in a package. The frontend records who reads it, and these measures are
 * computed from that record.
 *
 * <p>The edges of the accesses to global data are kept apart from the edges of
 * the accesses to the data of a type. The key of a data access is
 * "provider type # attribute", and the provider of a global is a package; a
 * package that was counted as if it were a type would pollute the coupling
 * measures.
 */
public final class GlobalDataMetrics {

    private GlobalDataMetrics() {
    }

    /** The global variables that a member reads or writes. */
    private static Set<StructuralNode> globalsOf(BehaviouralNode member, MetricContext ctx) {
        Set<StructuralNode> globals = new LinkedHashSet<>();
        for (Relation relation : ctx.outgoingRelations(member)) {
            if (relation.kind() == RelationKind.GLOBAL_ACCESS
                    && relation.target() instanceof StructuralNode field
                    && field.owner() == null) {
                globals.add(field);
            }
        }
        return globals;
    }

    /**
     * Global Access of Global Data: the number of distinct global variables
     * that the members of a type access.
     *
     * <p>The measure of the inFusion help documentation. It says how much of
     * the global state of the system a type depends on.
     */
    public static final class Gagd implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "GAGD"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Integer compute(TypeNode type, MetricContext ctx) {
            Set<StructuralNode> globals = new LinkedHashSet<>();
            for (BehaviouralNode member : type.members()) {
                globals.addAll(globalsOf(member, ctx));
            }
            return globals.size();
        }
    }

    /** The number of distinct global variables that a member accesses. */
    public static final class GlobalAccesses implements MetricCalculator<BehaviouralNode, Integer> {
        @Override public String id() { return "GLOBAL_ACCESSES"; }
        @Override public MetricScope scope() { return MetricScope.METHOD; }

        @Override
        public Integer compute(BehaviouralNode method, MetricContext ctx) {
            return globalsOf(method, ctx).size();
        }
    }

    /**
     * The number of distinct global variables of another package that the
     * members of a type access.
     *
     * <p>A type that reaches into the global state of another package has a
     * dependency that no interface states. The measure is the one the
     * criterion of the smell Global Data Access is written in.
     */
    public static final class CrossPackageGlobalAccesses
            implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "CROSS_PACKAGE_GLOBAL_ACCESSES"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Integer compute(TypeNode type, MetricContext ctx) {
            PackageNode own = type.owningPackage();
            Set<StructuralNode> globals = new LinkedHashSet<>();
            for (BehaviouralNode member : type.members()) {
                globals.addAll(globalsOf(member, ctx));
            }
            int count = 0;
            for (StructuralNode global : globals) {
                PackageNode provider = global.owningPackage();
                if (provider == null || own == null) {
                    continue;
                }
                if (!provider.fqn().equals(own.fqn())) {
                    count++;
                }
            }
            return count;
        }
    }
}
