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
import io.github.maijunsec.archanalyzer.core.model.TypeNode;

import java.util.List;

/**
 * Metrics that describe the shape of the members of a type.
 *
 * <p>They answer the questions that the size criteria ask: how long is the
 * longest member, how deeply is the code nested, how many members does a type
 * carry and how much of it is static.
 */
public final class MethodShapeMetrics {

    private MethodShapeMetrics() {
    }

    /** The number of parameters of a member. */
    public static final class Nparam implements MetricCalculator<BehaviouralNode, Integer> {
        @Override public String id() { return "NPARAM"; }
        @Override public MetricScope scope() { return MetricScope.METHOD; }

        @Override
        public Integer compute(BehaviouralNode method, MetricContext ctx) {
            return method.parameterTypes().size();
        }
    }

    /** The number of lines of one member. */
    public static final class Loc implements MetricCalculator<BehaviouralNode, Integer> {
        @Override public String id() { return "LOC"; }
        @Override public MetricScope scope() { return MetricScope.METHOD; }

        @Override
        public Integer compute(BehaviouralNode method, MetricContext ctx) {
            return method.loc();
        }
    }

    /**
     * The number of code lines of one member.
     *
     * <p>The blanks and the comments do not count, and the count is the same
     * in every language, because every frontend counts the code lines of a
     * member in the same way.
     */
    public static final class Nloc implements MetricCalculator<BehaviouralNode, Integer> {
        @Override public String id() { return "NLOC"; }
        @Override public MetricScope scope() { return MetricScope.METHOD; }

        @Override
        public Integer compute(BehaviouralNode method, MetricContext ctx) {
            return method.nloc();
        }
    }

    /** The number of code lines of all the members of a type. */
    public static final class TypeNloc implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "NLOC"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Integer compute(TypeNode type, MetricContext ctx) {
            int total = 0;
            for (BehaviouralNode member : type.members()) {
                total += member.nloc();
            }
            return total;
        }
    }

    /** The number of lines of the longest member of a type. */
    public static final class MaxLoc implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "MAX_LOC"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Integer compute(TypeNode type, MetricContext ctx) {
            int max = 0;
            for (BehaviouralNode member : type.members()) {
                max = Math.max(max, member.loc());
            }
            return max;
        }
    }

    /** The average number of lines of the members of a type. */
    public static final class AvgLoc implements MetricCalculator<TypeNode, Double> {
        @Override public String id() { return "AVG_LOC"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Double compute(TypeNode type, MetricContext ctx) {
            List<BehaviouralNode> members = type.members();
            if (members.isEmpty()) {
                return 0.0;
            }
            long total = 0;
            for (BehaviouralNode member : members) {
                total += member.loc();
            }
            return (double) total / members.size();
        }
    }

    /** The complexity of the most complex member of a type. */
    public static final class MaxCyclo implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "MAX_CYCLO"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Integer compute(TypeNode type, MetricContext ctx) {
            int max = 0;
            for (BehaviouralNode member : type.members()) {
                max = Math.max(max, member.cyclomaticComplexity());
            }
            return max;
        }
    }

    /** The average complexity of the members of a type. */
    public static final class AvgCyclo implements MetricCalculator<TypeNode, Double> {
        @Override public String id() { return "AVG_CYCLO"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Double compute(TypeNode type, MetricContext ctx) {
            List<BehaviouralNode> members = type.members();
            if (members.isEmpty()) {
                return 0.0;
            }
            long total = 0;
            for (BehaviouralNode member : members) {
                total += member.cyclomaticComplexity();
            }
            return (double) total / members.size();
        }
    }

    /** The deepest nesting of the members of a type. */
    public static final class MaxNesting implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "MAX_NESTING"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Integer compute(TypeNode type, MetricContext ctx) {
            int max = 0;
            for (BehaviouralNode member : type.members()) {
                max = Math.max(max, member.maxNestingDepth());
            }
            return max;
        }
    }

    /** The deepest nesting of one member. */
    public static final class MethodNesting implements MetricCalculator<BehaviouralNode, Integer> {
        @Override public String id() { return "MAX_NESTING"; }
        @Override public MetricScope scope() { return MetricScope.METHOD; }

        @Override
        public Integer compute(BehaviouralNode method, MetricContext ctx) {
            return method.maxNestingDepth();
        }
    }

    /** The number of static members of a type. */
    public static final class StaticMembers implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "NSTATIC"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Integer compute(TypeNode type, MetricContext ctx) {
            int count = 0;
            for (BehaviouralNode member : type.members()) {
                if (member.isStatic()) {
                    count++;
                }
            }
            return count;
        }
    }

    /**
     * The number of static fields of a type.
     *
     * <p>The static fields are the state a type shares with everybody, and a
     * type that carries nothing else is a utility class rather than a class
     * with a responsibility.
     */
    public static final class StaticFields implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "NSTATIC_FIELDS"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Integer compute(TypeNode type, MetricContext ctx) {
            int count = 0;
            for (io.github.maijunsec.archanalyzer.core.model.StructuralNode field : type.fields()) {
                if (field.isStatic()) {
                    count++;
                }
            }
            return count;
        }
    }
}
