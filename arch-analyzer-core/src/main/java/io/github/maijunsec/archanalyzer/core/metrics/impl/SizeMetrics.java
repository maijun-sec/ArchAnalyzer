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

/** Size and complexity metrics. */
public final class SizeMetrics {

    private SizeMetrics() {
    }

    /** Number of methods declared by a type. */
    public static final class Nom implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "NOM"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }
        @Override public Integer compute(TypeNode type, MetricContext ctx) {
            return type.members().size();
        }
    }

    /** Number of fields declared by a type. */
    public static final class Noa implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "NOA"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }
        @Override public Integer compute(TypeNode type, MetricContext ctx) {
            return type.fields().size();
        }
    }

    /**
     * Number of public methods declared by a type.
     *
     * <p>The name is the one the help documentation of inFusion uses, and
     * the literature calls the same measure NPM.
     */
    public static final class NoPubM implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "NOPUBM"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }
        @Override public Integer compute(TypeNode type, MetricContext ctx) {
            int count = 0;
            for (BehaviouralNode member : type.members()) {
                if (member.isPublic()) {
                    count++;
                }
            }
            return count;
        }
    }

    /**
     * Weighted Method Count: the sum of the cyclomatic complexity of all methods.
     * This is the "WOC" figure that inFusion reports for God Class detection.
     */
    public static final class Wmc implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "WMC"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }
        @Override public Integer compute(TypeNode type, MetricContext ctx) {
            int total = 0;
            for (BehaviouralNode member : type.members()) {
                total += member.cyclomaticComplexity();
            }
            return total;
        }
    }

    /**
     * The Weighted Operation Count: the sum of the complexity of the members.
     *
     * <p>It is the same number as the class level cyclomatic complexity, and
     * it carries the name that Lanza and Marinescu give it. The name WMC is
     * used by Chidamber and Kemerer for the plain number of methods, so both
     * names are offered and both mean what the literature says they mean.
     */
    public static final class Woc implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "WOC"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Integer compute(TypeNode type, MetricContext ctx) {
            int total = 0;
            for (BehaviouralNode member : type.members()) {
                total += member.cyclomaticComplexity();
            }
            return total;
        }
    }

    /** Total cyclomatic complexity of a type's methods. */
    public static final class Cyclo implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "CYCLO"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }
        @Override public Integer compute(TypeNode type, MetricContext ctx) {
            int total = 0;
            for (BehaviouralNode member : type.members()) {
                total += member.cyclomaticComplexity();
            }
            return total;
        }
    }

    /**
     * The cyclomatic complexity of one method.
     *
     * <p>Shares its id with the type-level sum on purpose: a rule picks the
     * variant that matches the scope it runs at, so a method rule can say
     * {@code cyclo > 20} and a class rule can say the same thing about the sum.
     */
    public static final class MethodCyclo implements MetricCalculator<BehaviouralNode, Integer> {
        @Override public String id() { return "CYCLO"; }
        @Override public MetricScope scope() { return MetricScope.METHOD; }

        @Override
        public Integer compute(BehaviouralNode method, MetricContext ctx) {
            return method.cyclomaticComplexity();
        }
    }

    /** Total lines of code of a type's methods. */
    public static final class Loc implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "LOC"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }
        @Override public Integer compute(TypeNode type, MetricContext ctx) {
            int total = 0;
            for (BehaviouralNode member : type.members()) {
                total += member.loc();
            }
            return total;
        }
    }

    /** Number of types declared in a package. */
    public static final class Noc implements MetricCalculator<PackageNode, Integer> {
        @Override public String id() { return "NOC"; }
        @Override public MetricScope scope() { return MetricScope.PACKAGE; }
        @Override public Integer compute(PackageNode pkg, MetricContext ctx) {
            return ctx.typesInPackage(pkg).size();
        }
    }

    /**
     * Number of accessor members, that is, members that only read or write one
     * attribute of their own class.
     */
    public static final class NomAccessor implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "NOM_ACC"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }
        @Override public Integer compute(TypeNode type, MetricContext ctx) {
            int count = 0;
            for (BehaviouralNode member : type.members()) {
                if (member.isAccessor()) {
                    count++;
                }
            }
            return count;
        }
    }

    /**
     * Number of members that carry real behaviour rather than attribute plumbing.
     */
    public static final class NomNonAccessor implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "NOM_NONACC"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }
        @Override public Integer compute(TypeNode type, MetricContext ctx) {
            int count = 0;
            for (BehaviouralNode member : type.members()) {
                if (!member.isAccessor()) {
                    count++;
                }
            }
            return count;
        }
    }

    /**
     * Weighted method count over the members that carry real behaviour.
     *
     * <p>Plain WMC counts a getter as a method with complexity one, which makes a
     * value object with many attributes look busy. This variant looks past the
     * accessors, which is what the Data Class criterion needs.
     */
    public static final class WmcNonAccessor implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "WMC_SUB"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }
        @Override public Integer compute(TypeNode type, MetricContext ctx) {
            int total = 0;
            for (BehaviouralNode member : type.members()) {
                if (!member.isAccessor()) {
                    total += member.cyclomaticComplexity();
                }
            }
            return total;
        }
    }

    /** Number of types in a package including nested packages. */
    public static final class NocTree implements MetricCalculator<PackageNode, Integer> {
        @Override public String id() { return "NOC_TREE"; }
        @Override public MetricScope scope() { return MetricScope.PACKAGE; }
        @Override public Integer compute(PackageNode pkg, MetricContext ctx) {
            return ctx.typesInPackageTree(pkg).size();
        }
    }
}
