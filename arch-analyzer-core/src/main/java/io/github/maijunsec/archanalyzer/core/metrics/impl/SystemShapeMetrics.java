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
import io.github.maijunsec.archanalyzer.core.model.SystemEntity;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;

import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The metrics that describe the analysed system as a whole.
 *
 * <p>They are the numbers that a manager reads first: how big the system is,
 * how complex it is on average, how much of it is duplicated and how tangled
 * its packages are. They are computed on the model as a whole, so they belong
 * to the system and not to any of its types.
 *
 * <p>A system without free functions is a system whose classes hold all of
 * its code. A C or C++ system is not: the free functions are counted here as
 * well, otherwise the size of such a system would be reported as a fraction
 * of its real size.
 */
public final class SystemShapeMetrics {

    private SystemShapeMetrics() {
    }

    /** The number of types of the system. */
    public static final class Types implements MetricCalculator<SystemEntity, Integer> {
        @Override public String id() { return "SYS_TYPES"; }
        @Override public MetricScope scope() { return MetricScope.SYSTEM; }

        @Override
        public Integer compute(SystemEntity system, MetricContext ctx) {
            return ctx.model().types().size();
        }
    }

    /** The number of packages of the system. */
    public static final class Packages implements MetricCalculator<SystemEntity, Integer> {
        @Override public String id() { return "SYS_PACKAGES"; }
        @Override public MetricScope scope() { return MetricScope.SYSTEM; }

        @Override
        public Integer compute(SystemEntity system, MetricContext ctx) {
            return ctx.model().packages().size();
        }
    }

    /** The number of behavioural entities: the members and the free functions. */
    public static final class Methods implements MetricCalculator<SystemEntity, Integer> {
        @Override public String id() { return "SYS_METHODS"; }
        @Override public MetricScope scope() { return MetricScope.SYSTEM; }

        @Override
        public Integer compute(SystemEntity system, MetricContext ctx) {
            return ctx.allMembers().size();
        }
    }

    /** The number of free functions, the ones that belong to no type. */
    public static final class FreeFunctions implements MetricCalculator<SystemEntity, Integer> {
        @Override public String id() { return "SYS_FREE_FUNCTIONS"; }
        @Override public MetricScope scope() { return MetricScope.SYSTEM; }

        @Override
        public Integer compute(SystemEntity system, MetricContext ctx) {
            int count = 0;
            for (PackageNode pkg : ctx.model().packages()) {
                count += pkg.members().size();
            }
            return count;
        }
    }

    /**
     * The number of global variables.
     *
     * <p>A variable that belongs to no type is a variable that every part of
     * the program may read and write. A project that holds many of them
     * holds state that nothing owns.
     */
    public static final class Globals implements MetricCalculator<SystemEntity, Integer> {
        @Override public String id() { return "SYS_GLOBALS"; }
        @Override public MetricScope scope() { return MetricScope.SYSTEM; }

        @Override
        public Integer compute(SystemEntity system, MetricContext ctx) {
            int count = 0;
            for (PackageNode pkg : ctx.model().packages()) {
                count += ctx.globalVariablesInPackage(pkg).size();
            }
            return count;
        }
    }

    /** The number of lines of code of the system. */
    public static final class Loc implements MetricCalculator<SystemEntity, Integer> {
        @Override public String id() { return "SYS_LOC"; }
        @Override public MetricScope scope() { return MetricScope.SYSTEM; }

        @Override
        public Integer compute(SystemEntity system, MetricContext ctx) {
            int total = 0;
            for (BehaviouralNode member : ctx.allMembers()) {
                total += member.loc();
            }
            return total;
        }
    }

    /** The number of lines of code that are not blank and not comments. */
    public static final class Nloc implements MetricCalculator<SystemEntity, Integer> {
        @Override public String id() { return "SYS_NLOC"; }
        @Override public MetricScope scope() { return MetricScope.SYSTEM; }

        @Override
        public Integer compute(SystemEntity system, MetricContext ctx) {
            int total = 0;
            for (BehaviouralNode member : ctx.allMembers()) {
                total += member.nloc();
            }
            return total;
        }
    }

    /** The total cyclomatic complexity of the system. */
    public static final class Complexity implements MetricCalculator<SystemEntity, Integer> {
        @Override public String id() { return "SYS_COMPLEXITY"; }
        @Override public MetricScope scope() { return MetricScope.SYSTEM; }

        @Override
        public Integer compute(SystemEntity system, MetricContext ctx) {
            int total = 0;
            for (BehaviouralNode member : ctx.allMembers()) {
                total += member.cyclomaticComplexity();
            }
            return total;
        }
    }

    /** The average complexity of a behavioural entity. */
    public static final class AverageComplexity implements MetricCalculator<SystemEntity, Double> {
        @Override public String id() { return "SYS_AVG_COMPLEXITY"; }
        @Override public MetricScope scope() { return MetricScope.SYSTEM; }

        @Override
        public Double compute(SystemEntity system, MetricContext ctx) {
            List<BehaviouralNode> members = ctx.allMembers();
            if (members.isEmpty()) {
                return 0.0;
            }
            int total = 0;
            for (BehaviouralNode member : members) {
                total += member.cyclomaticComplexity();
            }
            return (double) total / members.size();
        }
    }

    /**
     * The share of the types of the system that are abstract.
     *
     * <p>It is the abstractness of the system, the counterpart of the
     * instability of a package.
     */
    public static final class Abstractness implements MetricCalculator<SystemEntity, Double> {
        @Override public String id() { return "SYS_ABSTRACTNESS"; }
        @Override public MetricScope scope() { return MetricScope.SYSTEM; }

        @Override
        public Double compute(SystemEntity system, MetricContext ctx) {
            var types = ctx.model().types();
            if (types.isEmpty()) {
                return 0.0;
            }
            int abstractTypes = 0;
            for (TypeNode type : types) {
                if (type.isAbstract()) {
                    abstractTypes++;
                }
            }
            return (double) abstractTypes / types.size();
        }
    }

    /** The average number of types that a behavioural entity depends on. */
    public static final class AverageFanOut implements MetricCalculator<SystemEntity, Double> {
        @Override public String id() { return "SYS_AVG_FANOUT"; }
        @Override public MetricScope scope() { return MetricScope.SYSTEM; }

        @Override
        public Double compute(SystemEntity system, MetricContext ctx) {
            var members = ctx.allMembers();
            if (members.isEmpty()) {
                return 0.0;
            }
            int total = 0;
            for (BehaviouralNode member : members) {
                total += member.calledTypes().size();
            }
            return (double) total / members.size();
        }
    }

    /** The number of calls that the members of the system make. */
    public static final class Calls implements MetricCalculator<SystemEntity, Integer> {
        @Override public String id() { return "SYS_CALLS"; }
        @Override public MetricScope scope() { return MetricScope.SYSTEM; }

        @Override
        public Integer compute(SystemEntity system, MetricContext ctx) {
            int total = 0;
            for (BehaviouralNode member : ctx.allMembers()) {
                total += member.calledMethods().size();
            }
            return total;
        }
    }

    /**
     * The share of the code of the system that is written more than once.
     *
     * <p>The lines are compared by their normalised shape, so two copies of
     * the same code count as one duplicated line.
     */
    public static final class Duplication implements MetricCalculator<SystemEntity, Double> {
        @Override public String id() { return "SYS_DUPLICATION"; }
        @Override public MetricScope scope() { return MetricScope.SYSTEM; }

        @Override
        public Double compute(SystemEntity system, MetricContext ctx) {
            int lines = 0;
            for (BehaviouralNode member : ctx.allMembers()) {
                lines += member.nloc();
            }
            if (lines == 0) {
                return 0.0;
            }
            return (double) ctx.duplicatedLinesInSystem() / lines;
        }
    }

    /**
     * The number of pairs of types that depend on each other.
     *
     * <p>It is the size of the type graph of the system, and it is what tells
     * a system of many small independent types apart from a system of few
     * types that know each other all too well.
     */
    public static final class TypeDependencies implements MetricCalculator<SystemEntity, Integer> {
        @Override public String id() { return "SYS_TYPE_DEPS"; }
        @Override public MetricScope scope() { return MetricScope.SYSTEM; }

        @Override
        public Integer compute(SystemEntity system, MetricContext ctx) {
            // The type graph is read from the relations of the model, so that
            // it holds the four kinds of edge the model knows: the calls, the
            // types that a signature names, the inheritance and the data
            // that a member reads.
            Set<String> edges = new LinkedHashSet<>();
            for (io.github.maijunsec.archanalyzer.core.model.Relation relation : ctx.model().relations()) {
                String from = declaringType(relation.source());
                String to = declaringType(relation.target());
                if (from == null || to == null || from.equals(to)) {
                    continue;
                }
                edges.add(from + "->" + to);
            }
            return edges.size();
        }

        /** The type that declares an entity of a relation. */
        private String declaringType(io.github.maijunsec.archanalyzer.core.model.ModelEntity entity) {
            if (entity instanceof TypeNode type) {
                return type.fqn();
            }
            if (entity instanceof BehaviouralNode member) {
                TypeNode owner = member.owner();
                return owner == null ? null : owner.fqn();
            }
            if (entity instanceof io.github.maijunsec.archanalyzer.core.model.StructuralNode field) {
                TypeNode owner = field.owner();
                return owner == null ? null : owner.fqn();
            }
            return null;
        }
    }

    /** The number of dependencies between the packages of the system. */
    public static final class PackageDependencies implements MetricCalculator<SystemEntity, Integer> {
        @Override public String id() { return "SYS_PACKAGE_DEPS"; }
        @Override public MetricScope scope() { return MetricScope.SYSTEM; }

        @Override
        public Integer compute(SystemEntity system, MetricContext ctx) {
            int total = 0;
            for (PackageNode pkg : ctx.model().packages()) {
                total += pkg.outgoingTargets().size();
            }
            return total;
        }
    }
}
