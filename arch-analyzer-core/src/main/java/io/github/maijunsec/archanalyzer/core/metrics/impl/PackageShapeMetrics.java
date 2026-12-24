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
import io.github.maijunsec.archanalyzer.core.model.TypeNode;

/**
 * Metrics that describe a package as a whole.
 *
 * <p>They extend the classic package metrics with the ones that the
 * architecture criteria need: how far a package is from the main sequence,
 * how much it depends on the whole system and how much code it carries.
 */
public final class PackageShapeMetrics {

    private PackageShapeMetrics() {
    }

    /**
     * The distance from the main sequence of the package hierarchy.
     *
     * <p>The main sequence is the line where the abstractness and the
     * instability of a package add up to one. A package far from that line is
     * either too concrete or too dependent.
     */
    public static final class Distance implements MetricCalculator<PackageNode, Double> {
        @Override public String id() { return "D"; }
        @Override public MetricScope scope() { return MetricScope.PACKAGE; }

        @Override
        public Double compute(PackageNode pkg, MetricContext ctx) {
            double abstractness = ctx.value(new CouplingMetrics.Abstractness(), pkg);
            double instability = ctx.value(new CouplingMetrics.Instability(), pkg);
            return Math.abs(abstractness + instability - 1.0);
        }
    }

    /**
     * The modified instability factor: the share of the dependencies of a
     * package that reaches the packages outside of it.
     */
    public static final class ModifiedInstability implements MetricCalculator<PackageNode, Double> {
        @Override public String id() { return "MIF"; }
        @Override public MetricScope scope() { return MetricScope.PACKAGE; }

        @Override
        public Double compute(PackageNode pkg, MetricContext ctx) {
            int ce = pkg.outgoingTargets().size();
            int ca = pkg.incomingSources().size();
            int types = ctx.typesInPackage(pkg).size();
            int total = types + ce + ca;
            return total == 0 ? 0.0 : (double) (ce + ca) / total;
        }
    }

    /** The number of lines of code of a package. */
    public static final class PackageLoc implements MetricCalculator<PackageNode, Integer> {
        @Override public String id() { return "PACKAGE_LOC"; }
        @Override public MetricScope scope() { return MetricScope.PACKAGE; }

        @Override
        public Integer compute(PackageNode pkg, MetricContext ctx) {
            int total = 0;
            for (TypeNode type : ctx.typesInPackage(pkg)) {
                for (BehaviouralNode member : type.members()) {
                    total += member.loc();
                }
            }
            // The free functions of the package are part of its code too.
            for (BehaviouralNode member : ctx.freeFunctionsInPackage(pkg)) {
                total += member.loc();
            }
            return total;
        }
    }

    /** The total complexity of the members of a package. */
    public static final class PackageCyclo implements MetricCalculator<PackageNode, Integer> {
        @Override public String id() { return "PACKAGE_CYCLO"; }
        @Override public MetricScope scope() { return MetricScope.PACKAGE; }

        @Override
        public Integer compute(PackageNode pkg, MetricContext ctx) {
            int total = 0;
            for (TypeNode type : ctx.typesInPackage(pkg)) {
                for (BehaviouralNode member : type.members()) {
                    total += member.cyclomaticComplexity();
                }
            }
            // The free functions of the package are part of its code too.
            for (BehaviouralNode member : ctx.freeFunctionsInPackage(pkg)) {
                total += member.cyclomaticComplexity();
            }
            return total;
        }
    }


    /**
     * The data a package holds: the attributes of the types it declares and
     * the global variables it declares itself.
     *
     * <p>This is the measure the Data Module criterion rests on: a module
     * that hands out data and implements little carries this number high and
     * the number of its behaviour low.
     */
    public static final class PackageAttributes implements MetricCalculator<PackageNode, Integer> {
        @Override public String id() { return "PACKAGE_ATTRIBUTES"; }
        @Override public MetricScope scope() { return MetricScope.PACKAGE; }

        @Override
        public Integer compute(PackageNode pkg, MetricContext ctx) {
            int total = ctx.globalVariablesInPackage(pkg).size();
            for (TypeNode type : ctx.typesInPackage(pkg)) {
                total += type.fields().size();
            }
            return total;
        }
    }

    /**
     * The behaviour a package implements: the members of the types it
     * declares and the free functions it declares.
     */
    public static final class PackageMethods implements MetricCalculator<PackageNode, Integer> {
        @Override public String id() { return "PACKAGE_METHODS"; }
        @Override public MetricScope scope() { return MetricScope.PACKAGE; }

        @Override
        public Integer compute(PackageNode pkg, MetricContext ctx) {
            int total = ctx.freeFunctionsInPackage(pkg).size();
            for (TypeNode type : ctx.typesInPackage(pkg)) {
                total += type.members().size();
            }
            return total;
        }
    }
    /**
     * The number of parameters of a type that travel together.
     *
     * <p>Two parameters that always appear together in the signatures of
     * several types form a clump of data. A type that passes such a clump
     * around carries data that belongs together somewhere else.
     */
    public static final class ClumpParameters implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "CLUMP_PARAMS"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Integer compute(TypeNode type, MetricContext ctx) {
            // A clump counts when the type carries the whole group in one of
            // its signatures, not when it carries one of its parameters: a
            // type that passes a single string around is not a data clump.
            int count = 0;
            for (java.util.Set<String> group : ctx.parameterClumpGroups()) {
                for (BehaviouralNode member : type.members()) {
                    if (member.parameterTypes().containsAll(group)) {
                        count++;
                        break;
                    }
                }
            }
            return count;
        }
    }

    /**
     * The number of code lines of a package that are copied in another package.
     *
     * <p>The significant external duplication of the inFusion help documentation is
     * the code that two packages write twice: a fragment that belongs to one of
     * them and is written in both. The measure has the scope of the package, so
     * that a report can name the two packages that copy each other and not only
     * the types that hold the copy.
     *
     * <p>The reading of "external" is defined by this tool: the block has to be
     * written in two different packages. A copy inside one package is the
     * duplication of the types of that package and is counted there.
     */
    public static final class DuplicatedLinesPackage
            implements MetricCalculator<PackageNode, Integer> {
        @Override public String id() { return "DUP_LINES_PACKAGE"; }
        @Override public MetricScope scope() { return MetricScope.PACKAGE; }

        @Override
        public Integer compute(PackageNode pkg, MetricContext ctx) {
            return ctx.duplicatedLinesPackageOf(pkg);
        }
    }
}
