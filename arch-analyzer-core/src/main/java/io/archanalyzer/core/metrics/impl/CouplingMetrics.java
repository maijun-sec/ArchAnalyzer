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

package io.archanalyzer.core.metrics.impl;

import io.archanalyzer.core.metrics.MetricCalculator;
import io.archanalyzer.core.metrics.MetricContext;
import io.archanalyzer.core.metrics.MetricScope;
import io.archanalyzer.core.model.BehaviouralNode;
import io.archanalyzer.core.model.ModelEntity;
import io.archanalyzer.core.model.PackageNode;
import io.archanalyzer.core.model.Relation;
import io.archanalyzer.core.model.RelationKind;
import io.archanalyzer.core.model.TypeNode;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Coupling metrics.
 *
 * <p>ATFD and FDP follow Lanza and Marinescu: ATFD counts the distinct foreign
 * attributes a method reads, FDP counts the distinct classes that provide them.
 * LAA (Locality of Attribute Accesses) is the share of the accessed attributes that
 * belong to the method's own class.
 *
 * <p>Attributes are counted the same way whatever the language: a direct field
 * read and a getter call are both "accessing an attribute of another class".
 * That is the whole point of the intermediate model - the metrics are defined
 * over the model, not over a language's syntax.
 */
public final class CouplingMetrics {

    private CouplingMetrics() {
    }

    /** Access To Foreign Data: number of distinct foreign attributes accessed. */
    public static final class Atfd implements MetricCalculator<BehaviouralNode, Integer> {
        @Override public String id() { return "ATFD"; }
        @Override public MetricScope scope() { return MetricScope.METHOD; }

        @Override
        public Integer compute(BehaviouralNode method, MetricContext ctx) {
            return method.accessesForeignData().size();
        }
    }

    /** Foreign Data Providers: number of distinct classes providing foreign data. */
    public static final class Fdp implements MetricCalculator<BehaviouralNode, Integer> {
        @Override public String id() { return "FDP"; }
        @Override public MetricScope scope() { return MetricScope.METHOD; }

        @Override
        public Integer compute(BehaviouralNode method, MetricContext ctx) {
            return method.foreignDataProviders().size();
        }
    }

    /**
     * Locality of Attribute Accesses: own attributes accessed divided by all
     * attributes accessed. Returns 1.0 when the method touches no attribute at all.
     */
    public static final class Laa implements MetricCalculator<BehaviouralNode, Double> {
        @Override public String id() { return "LAA"; }
        @Override public MetricScope scope() { return MetricScope.METHOD; }

        @Override
        public Double compute(BehaviouralNode method, MetricContext ctx) {
            int own = method.accessesOwnData().size();
            int total = own + method.accessesForeignData().size();
            return total == 0 ? 1.0 : (double) own / total;
        }
    }

    /**
     * Coupling Between Objects: number of distinct other types coupled to.
     *
     * <p>The count is bidirectional. A class that is only ever called - a value
     * object, a DTO - is coupled to its callers just as much as a class that
     * calls out is coupled to its callees. A one-directional count would make
     * every well-behaved data class look perfectly decoupled.
     */
    public static final class Cbo implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "CBO"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Integer compute(TypeNode type, MetricContext ctx) {
            Set<String> coupled = new HashSet<>();
            Set<String> memberFqns = new HashSet<>();
            for (BehaviouralNode member : type.members()) {
                coupled.addAll(member.calledTypes());
                coupled.addAll(member.referencedTypes());
                memberFqns.add(member.fqn());
                // The types that the signatures of the members name. A member
                // that takes a type as a parameter depends on it, even when
                // it never calls a method of it.
                for (Relation relation : ctx.outgoingRelations(member)) {
                    if (relation.kind() == RelationKind.REFER
                            && relation.target() instanceof TypeNode target) {
                        coupled.add(target.fqn());
                    }
                }
                // The types whose data the members read.
                coupled.addAll(member.foreignDataProviders());
            }
            // The type inherits from: an inheritance is a coupling as well.
            for (TypeNode superType : type.superTypes()) {
                coupled.add(superType.fqn());
            }
            coupled.remove(type.fqn());

            for (TypeNode candidate : ctx.model().types()) {
                if (candidate == type) {
                    continue;
                }
                for (BehaviouralNode member : candidate.members()) {
                    for (String called : member.calledMethods()) {
                        if (memberFqns.contains(called)) {
                            coupled.add(candidate.fqn());
                            break;
                        }
                    }
                }
            }
            coupled.remove(type.fqn());
            return coupled.size();
        }
    }

    /**
     * The number of distinct methods that call this method.
     *
     * <p>A method that is called from many places is a bottleneck: changing it
     * ripples through the system, which is what the Shotgun Surgery criterion
     * looks for.
     */
    public static final class Callers implements MetricCalculator<BehaviouralNode, Integer> {
        @Override public String id() { return "CALLERS"; }
        @Override public MetricScope scope() { return MetricScope.METHOD; }

        @Override
        public Integer compute(BehaviouralNode method, MetricContext ctx) {
            Set<String> callers = new HashSet<>();
            // The free functions are behavioural entities as well, and a
            // free function that calls a member is one of its callers.
            for (BehaviouralNode member : ctx.allMembers()) {
                if (member.calledMethods().contains(method.fqn())) {
                    callers.add(member.fqn());
                }
            }
            return callers.size();
        }
    }

    /** Fan-out: number of distinct types whose methods this type calls. */
    public static final class FanOut implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "FANOUT"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Integer compute(TypeNode type, MetricContext ctx) {
            Set<String> called = new HashSet<>();
            for (BehaviouralNode member : type.members()) {
                called.addAll(member.calledTypes());
                // A type that is named in a signature is a dependency too.
                for (Relation relation : ctx.outgoingRelations(member)) {
                    if (relation.kind() == RelationKind.REFER
                            && relation.target() instanceof TypeNode target) {
                        called.add(target.fqn());
                    }
                }
            }
            called.remove(type.fqn());
            return called.size();
        }
    }

    /**
     * Fan-in: number of distinct types that call this type's methods.
     *
     * <p>Computed from the call graph rather than from a reverse index, because the
     * number of types in a project is far smaller than the number of methods and
     * this keeps the metric linear in the model size.
     */
    public static final class FanIn implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "FANIN"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Integer compute(TypeNode type, MetricContext ctx) {
            Set<String> memberFqns = new HashSet<>();
            for (BehaviouralNode member : type.members()) {
                memberFqns.add(member.fqn());
            }
            Set<String> callers = new HashSet<>();
            for (TypeNode candidate : ctx.model().types()) {
                for (BehaviouralNode member : candidate.members()) {
                    if (member.calledMethods().stream().anyMatch(memberFqns::contains)) {
                        callers.add(candidate.fqn());
                    }
                }
            }
            // The types that name this one in their signatures depend on it
            // just as much as the ones that call it, and a type that extends
            // it depends on it as well. Without them an interface that only
            // appears in the signatures of its users looks unused.
            for (Relation relation : ctx.incomingRelations(type)) {
                if (relation.kind() != RelationKind.REFER
                        && relation.kind() != RelationKind.INHERIT) {
                    continue;
                }
                ModelEntity source = relation.source();
                if (source instanceof BehaviouralNode member && member.owner() != null) {
                    callers.add(member.owner().fqn());
                } else if (source instanceof TypeNode sourceType) {
                    callers.add(sourceType.fqn());
                }
            }
            for (TypeNode subType : ctx.allSubTypes(type)) {
                callers.add(subType.fqn());
            }
            callers.remove(type.fqn());
            return callers.size();
        }
    }

    /**
     * Average number of foreign attributes accessed per method.
     *
     * <p>This is the class-level form of ATFD that the God Class criterion uses:
     * a God Class reaches into foreign data from method after method, not only
     * from one unlucky method.
     */
    public static final class Afd implements MetricCalculator<TypeNode, Double> {
        @Override public String id() { return "AFD"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Double compute(TypeNode type, MetricContext ctx) {
            // The denominator is the number of methods that take part in the
            // analysis, the same set the cohesion metrics use. Counting the
            // accessors and the constructors would dilute the average of the
            // methods that really reach into foreign data.
            List<BehaviouralNode> methods = ctx.instanceMethods(type);
            if (methods.isEmpty()) {
                return 0.0;
            }
            long total = 0;
            for (BehaviouralNode member : methods) {
                total += member.accessesForeignData().size();
            }
            return (double) total / methods.size();
        }
    }

    /** The largest ATFD among the type's methods. */
    public static final class AtfdMax implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "ATFD_MAX"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Integer compute(TypeNode type, MetricContext ctx) {
            int max = 0;
            for (BehaviouralNode member : type.members()) {
                max = Math.max(max, member.accessesForeignData().size());
            }
            return max;
        }
    }

    /** The largest FDP among the type's methods. */
    public static final class FdpMax implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "FDP_MAX"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Integer compute(TypeNode type, MetricContext ctx) {
            int max = 0;
            for (BehaviouralNode member : type.members()) {
                max = Math.max(max, member.foreignDataProviders().size());
            }
            return max;
        }
    }

    /**
     * The lowest LAA among the methods that touch at least one attribute.
     *
     * <p>Methods that touch no attribute are ignored: they cannot make a class
     * less cohesive, and including them would drag the minimum towards one.
     */
    public static final class LaaMin implements MetricCalculator<TypeNode, Double> {
        @Override public String id() { return "LAA_MIN"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Double compute(TypeNode type, MetricContext ctx) {
            double min = 1.0;
            boolean seen = false;
            for (BehaviouralNode member : type.members()) {
                int own = member.accessesOwnData().size();
                int foreign = member.accessesForeignData().size();
                int total = own + foreign;
                if (total == 0) {
                    continue;
                }
                seen = true;
                min = Math.min(min, (double) own / total);
            }
            return seen ? min : 1.0;
        }
    }

    /** Instability Factor: Ce / (Ca + Ce) at package level. */
    public static final class Instability implements MetricCalculator<PackageNode, Double> {
        @Override public String id() { return "IF"; }
        @Override public MetricScope scope() { return MetricScope.PACKAGE; }

        @Override
        public Double compute(PackageNode pkg, MetricContext ctx) {
            int ce = pkg.outgoingTargets().size();
            int ca = pkg.incomingSources().size();
            int total = ce + ca;
            return total == 0 ? 0.0 : (double) ce / total;
        }
    }

    /** Efferent coupling: the number of packages this package depends on. */
    public static final class EfferentCoupling implements MetricCalculator<PackageNode, Integer> {
        @Override public String id() { return "CE"; }
        @Override public MetricScope scope() { return MetricScope.PACKAGE; }

        @Override
        public Integer compute(PackageNode pkg, MetricContext ctx) {
            return pkg.outgoingTargets().size();
        }
    }

    /** Afferent coupling: the number of packages that depend on this package. */
    public static final class AfferentCoupling implements MetricCalculator<PackageNode, Integer> {
        @Override public String id() { return "CA"; }
        @Override public MetricScope scope() { return MetricScope.PACKAGE; }

        @Override
        public Integer compute(PackageNode pkg, MetricContext ctx) {
            return pkg.incomingSources().size();
        }
    }

    /**
     * The highest instability among the packages this package depends on.
     *
     * <p>Returns -1 when the package has no dependencies at all, so that a rule
     * such as "if &lt;= max_dep_if" does not fire on an isolated package.
     */
    public static final class MaxDependencyInstability implements MetricCalculator<PackageNode, Double> {
        @Override public String id() { return "MAX_DEP_IF"; }
        @Override public MetricScope scope() { return MetricScope.PACKAGE; }

        @Override
        public Double compute(PackageNode pkg, MetricContext ctx) {
            double max = -1.0;
            for (String target : pkg.outgoingTargets()) {
                PackageNode dependency = ctx.model().packageByFqn(target).orElse(null);
                if (dependency == null) {
                    continue;
                }
                int ce = dependency.outgoingTargets().size();
                int ca = dependency.incomingSources().size();
                double instability = (ce + ca) == 0 ? 0.0 : (double) ce / (ce + ca);
                max = Math.max(max, instability);
            }
            return max;
        }
    }

    /** Abstractness: the share of abstract types in a package. */
    public static final class Abstractness implements MetricCalculator<PackageNode, Double> {
        @Override public String id() { return "A"; }
        @Override public MetricScope scope() { return MetricScope.PACKAGE; }

        @Override
        public Double compute(PackageNode pkg, MetricContext ctx) {
            List<TypeNode> types = ctx.typesInPackage(pkg);
            if (types.isEmpty()) {
                return 0.0;
            }
            long abstractCount = types.stream().filter(TypeNode::isAbstract).count();
            return (double) abstractCount / types.size();
        }
    }
}
