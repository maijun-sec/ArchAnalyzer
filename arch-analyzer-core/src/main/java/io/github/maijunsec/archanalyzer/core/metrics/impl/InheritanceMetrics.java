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

import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Inheritance metrics.
 *
 * <p>NDD and HIT drive inFusion's two inheritance indicators, whose industry
 * standard ranges are NDD 0.2-0.6 and HIT 0.1-0.3. Both are ratios, so the
 * package-level variants divide the average by the number of types.
 */
public final class InheritanceMetrics {

    private InheritanceMetrics() {
    }

    /**
     * Depth of Inheritance Tree: how deep the type sits in the inheritance tree.
     *
     * <p>The depth is the length of the longest path from the type to a root,
     * so a type without a parent has a depth of one. This is the measure
     * that the distorted hierarchy criterion is built on.
     */
    public static final class Dit implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "DIT"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Integer compute(TypeNode type, MetricContext ctx) {
            return depthOf(type, ctx, new LinkedHashSet<>());
        }

        /** The longest path from the type to a root of the inheritance tree. */
        private int depthOf(TypeNode type, MetricContext ctx, Set<TypeNode> path) {
            if (!path.add(type)) {
                return 0;
            }
            int deepest = 0;
            for (TypeNode superType : ctx.hierarchySuperTypes(type)) {
                deepest = Math.max(deepest, depthOf(superType, ctx, path));
            }
            path.remove(type);
            return deepest + 1;
        }
    }

    /** The number of ancestors of a type, on every path. */
    public static final class Ancestors implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "ANCESTORS"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Integer compute(TypeNode type, MetricContext ctx) {
            return ctx.hierarchyAncestors(type).size();
        }
    }

    /** Number of Direct Descendants: how many types directly extend this one. */
    public static final class Ndd implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "NDD"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override public Integer compute(TypeNode type, MetricContext ctx) {
            return ctx.hierarchySubTypes(type).size();
        }
    }

    /** Height of Inheritance Tree: the depth of the subtree rooted at this type. */
    public static final class Hit implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "HIT"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Integer compute(TypeNode type, MetricContext ctx) {
            int max = 0;
            for (TypeNode subType : ctx.hierarchySubTypes(type)) {
                max = Math.max(max, 1 + ctx.value(new Hit(), subType));
            }
            return max;
        }
    }

    /**
     * Average inheritance width: the average number of direct descendants of
     * the types of a package.
     *
     * <p>This is the package level NDD that inFusion shows at the top of the
     * metrics pyramid: a package whose classes all have many children is a
     * wide hierarchy.
     */
    public static final class AvgNdd implements MetricCalculator<io.github.maijunsec.archanalyzer.core.model.PackageNode, Double> {
        @Override public String id() { return "AVG_NDD"; }
        @Override public MetricScope scope() { return MetricScope.PACKAGE; }

        @Override
        public Double compute(io.github.maijunsec.archanalyzer.core.model.PackageNode pkg, MetricContext ctx) {
            var types = ctx.typesInPackage(pkg);
            if (types.isEmpty()) {
                return 0.0;
            }
            int descendants = 0;
            for (TypeNode type : types) {
                descendants += ctx.hierarchySubTypes(type).size();
            }
            return (double) descendants / types.size();
        }
    }

    /**
     * The share of the transitive descendants of the types of a package in
     * the number of the types of the package.
     *
     * <p>The descendants are taken transitive: a type that stands two steps
     * down the tree is a descendant as well, even when the type in between
     * stands in another package.
     */
    public static final class DescendantRatio implements MetricCalculator<io.github.maijunsec.archanalyzer.core.model.PackageNode, Double> {
        @Override public String id() { return "DESCENDANT_RATIO"; }
        @Override public MetricScope scope() { return MetricScope.PACKAGE; }

        @Override
        public Double compute(io.github.maijunsec.archanalyzer.core.model.PackageNode pkg, MetricContext ctx) {
            var types = ctx.typesInPackage(pkg);
            if (types.isEmpty()) {
                return 0.0;
            }
            Set<String> descendants = new HashSet<>();
            for (TypeNode type : types) {
                for (TypeNode subType : ctx.hierarchyDescendants(type)) {
                    descendants.add(subType.fqn());
                }
            }
            return (double) descendants.size() / types.size();
        }
    }

    /**
     * Average inheritance height: the mean depth of the inheritance trees rooted in
     * the package.
     */
    public static final class AvgHit implements MetricCalculator<io.github.maijunsec.archanalyzer.core.model.PackageNode, Double> {
        @Override public String id() { return "AVG_HIT"; }
        @Override public MetricScope scope() { return MetricScope.PACKAGE; }

        @Override
        public Double compute(io.github.maijunsec.archanalyzer.core.model.PackageNode pkg, MetricContext ctx) {
            var types = ctx.typesInPackage(pkg);
            if (types.isEmpty()) {
                return 0.0;
            }
            Set<String> roots = new HashSet<>();
            for (TypeNode type : types) {
                if (ctx.hierarchySuperTypes(type).isEmpty()) {
                    roots.add(type.fqn());
                }
            }
            if (roots.isEmpty()) {
                // Every type of the package inherits from something outside of
                // it, so there is no forest to measure. The average height of
                // the types themselves is the honest answer.
                double total = 0;
                for (TypeNode type : types) {
                    total += ctx.value(new Hit(), type);
                }
                return total / types.size();
            }
            double total = 0;
            for (String rootFqn : roots) {
                var root = ctx.model().typeByFqn(rootFqn);
                if (root.isPresent()) {
                    total += ctx.value(new Hit(), root.get());
                }
            }
            return total / roots.size();
        }
    }
}
