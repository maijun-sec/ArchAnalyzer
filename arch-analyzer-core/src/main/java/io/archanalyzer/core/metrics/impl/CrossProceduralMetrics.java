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
import io.archanalyzer.core.model.TypeNode;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * The metrics that look across the boundaries of a single entity.
 *
 * <p>Most metrics of this tool look at one type or at one method and stop
 * there. The metrics of this family look at the system instead: at who calls
 * whom, at what a type depends on besides its own members, and at what no
 * one uses.
 *
 * <p>They are the ones that answer the questions a reviewer asks about the
 * system rather than about a class: how many places would break if this type
 * changed, how entangled is this type with the rest of the program, and does
 * this type carry something nobody ever asked for.
 */
public final class CrossProceduralMetrics {

    private CrossProceduralMetrics() {
    }

    /**
     * The weighted Access To Foreign Data.
     *
     * <p>The plain ATFD counts the foreign attributes a method reads. The
     * weighted variant counts them by how the data was reached, by the
     * convention of this tool: touching the field of another object directly
     * is worth two, and reaching it through its accessor is worth one,
     * because the accessor keeps the access inside the class that owns the
     * data. The plain ATFD is the measure of Lanza and Marinescu (2006); the
     * weights of the weighted variant have no source that could be checked,
     * so they are declared as defined by this tool.
     *
     * <p>A method that reaches into the fields of another class therefore
     * scores twice as high as one that plays by the rules of encapsulation,
     * which is exactly the difference the feature envy criterion is about.
     */
    public static final class AtfdWeighted implements MetricCalculator<BehaviouralNode, Integer> {
        @Override public String id() { return "ATFD_W"; }
        @Override public MetricScope scope() { return MetricScope.METHOD; }

        @Override
        public Integer compute(BehaviouralNode method, MetricContext ctx) {
            int total = 0;
            for (String attribute : method.accessesForeignData()) {
                if (method.foreignDataDirect().contains(attribute)) {
                    total += 2;
                } else {
                    total += 1;
                }
            }
            return total;
        }
    }

    /**
     * The number of types that call the members of a type.
     *
     * <p>It is the number of clients of a type, the measure Lanza and
     * Marinescu use for the divergent change criterion: a type that is used
     * by many different clients is a type that has to be changed for many
     * different reasons.
     */
    public static final class ClientClasses implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "CLIENT_CLASSES"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Integer compute(TypeNode type, MetricContext ctx) {
            Set<String> clients = new LinkedHashSet<>();
            for (BehaviouralNode member : ctx.allMembers()) {
                TypeNode owner = member.owner();
                if (owner == null || owner == type) {
                    continue;
                }
                for (String called : member.calledMethods()) {
                    TypeNode target = ctx.ownerOfMember(called);
                    if (target == type) {
                        clients.add(owner.fqn());
                        break;
                    }
                }
            }
            return clients.size();
        }
    }

    /**
     * The number of types that a type depends on besides its own members.
     *
     * <p>The dependencies are followed through the types they depend on, so
     * the count is the size of the part of the system that the type can
     * reach. A type with many direct dependencies that all lead to the same
     * core is less entangled than one whose dependencies lead everywhere.
     */
    public static final class IndirectDependencies implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "INDIRECT_DEPS"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Integer compute(TypeNode type, MetricContext ctx) {
            Set<String> reachable = new LinkedHashSet<>();
            Deque<String> pending = new ArrayDeque<>(directDependencies(type));
            while (!pending.isEmpty()) {
                String fqn = pending.poll();
                if (fqn.equals(type.fqn()) || !reachable.add(fqn)) {
                    continue;
                }
                TypeNode next = ctx.model().typeByFqn(fqn).orElse(null);
                if (next != null) {
                    pending.addAll(directDependencies(next));
                }
            }
            return reachable.size();
        }

        /** The types a type depends on directly. */
        private Set<String> directDependencies(TypeNode type) {
            Set<String> dependencies = new LinkedHashSet<>();
            for (BehaviouralNode member : type.members()) {
                dependencies.addAll(member.calledTypes());
                dependencies.addAll(member.referencedTypes());
            }
            for (io.archanalyzer.core.model.StructuralNode field : type.fields()) {
                if (field.typeFqn() != null) {
                    dependencies.add(field.typeFqn());
                }
            }
            for (TypeNode superType : type.superTypes()) {
                dependencies.add(superType.fqn());
            }
            dependencies.remove(type.fqn());
            return dependencies;
        }
    }

    /**
     * The number of members of a type that nobody calls.
     *
     * <p>A member that no other type calls is a promise the system makes and
     * nobody keeps. Several of them together are the speculative generality
     * criterion: the type carries more than its users asked for.
     *
     * <p>The members of a type are not counted against it when another type
     * calls them, so the methods of an interface are not counted when an
     * implementation calls them.
     */
    public static final class UnusedMembers implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "UNUSED_MEMBERS"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Integer compute(TypeNode type, MetricContext ctx) {
            Set<String> called = new HashSet<>();
            for (BehaviouralNode member : ctx.allMembers()) {
                called.addAll(member.calledMethods());
            }
            // A member that replaces a member of a supertype, or that
            // implements the method of an interface, is called through the
            // supertype. It looks unused when nobody calls it by name, and
            // counting it would report every implementation as dead code.
            Set<String> inherited = new HashSet<>();
            for (TypeNode superType : ctx.allSuperTypes(type)) {
                for (BehaviouralNode member : superType.members()) {
                    inherited.add(member.signature());
                }
            }
            int count = 0;
            for (BehaviouralNode member : type.members()) {
                if (member.isConstructor()) {
                    continue;
                }
                if (inherited.contains(member.signature())) {
                    continue;
                }
                // An accessor is the face of a type. Nobody calls it inside
                // the project, and that is exactly what it is for.
                if (member.isAccessor()) {
                    continue;
                }
                if (!called.contains(member.fqn())) {
                    count++;
                }
            }
            return count;
        }
    }

    /**
     * Whether a member calls itself.
     *
     * <p>A recursive member is not wrong by itself, but it is the place where
     * a cycle in the call graph starts, and a cycle that was meant to be
     * recursive is the place where an endless loop starts.
     */
    public static final class Recursive implements MetricCalculator<BehaviouralNode, Integer> {
        @Override public String id() { return "RECURSIVE"; }
        @Override public MetricScope scope() { return MetricScope.METHOD; }

        @Override
        public Integer compute(BehaviouralNode method, MetricContext ctx) {
            return method.calledMethods().contains(method.fqn()) ? 1 : 0;
        }
    }

    /**
     * The number of attributes of a type that are read by many other types.
     *
     * <p>An attribute that three different types reach into is a change
     * hotspot: changing it means changing all of them, which is exactly the
     * scattered change that the shotgun surgery criterion describes.
     */
    public static final class SharedAttributes implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "SHARED_ATTRIBUTES"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Integer compute(TypeNode type, MetricContext ctx) {
            int count = 0;
            for (io.archanalyzer.core.model.StructuralNode field : type.fields()) {
                String key = type.fqn() + "#" + field.simpleName();
                Set<String> owners = ctx.attributeOwners().get(key);
                if (owners == null) {
                    continue;
                }
                int others = 0;
                for (String owner : owners) {
                    if (!owner.equals(type.fqn())) {
                        others++;
                    }
                }
                if (others >= 3) {
                    count++;
                }
            }
            return count;
        }
    }

    /**
     * The number of members of the system that call a member.
     *
     * <p>It is the type level counterpart of the number of callers: how many
     * places in the system would have to be looked at when the member
     * changes.
     */
    public static final class AffectedCallers implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "AFFECTED_CALLERS"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Integer compute(TypeNode type, MetricContext ctx) {
            Set<String> ownMembers = new HashSet<>();
            for (BehaviouralNode member : type.members()) {
                ownMembers.add(member.fqn());
            }
            if (ownMembers.isEmpty()) {
                return 0;
            }
            Set<String> callers = new HashSet<>();
            for (BehaviouralNode member : ctx.allMembers()) {
                for (String called : member.calledMethods()) {
                    if (ownMembers.contains(called)) {
                        callers.add(member.fqn());
                        break;
                    }
                }
            }
            return callers.size();
        }
    }

    /**
     * The number of the operations of other types that the member calls.
     *
     * <p>An operation is external when the type that declares it is a type of
     * the project and not the type of the member itself: a call to a free
     * function of another package is not an operation of a type, and a call to
     * a sibling of its own type is not external either. A call that the
     * resolver did not resolve is not counted - the model does not know what
     * it points at.
     *
     * <p>It is the measure the Intensive Coupling criterion of the inFusion
     * help documentation v1.8.0 reads: a method that calls a large number of
     * external methods, and those calls concentrate in a few classes.
     */
    public static final class ExternalCalls implements MetricCalculator<BehaviouralNode, Integer> {
        @Override public String id() { return "EXTERNAL_CALLS"; }
        @Override public MetricScope scope() { return MetricScope.METHOD; }

        @Override
        public Integer compute(BehaviouralNode method, MetricContext ctx) {
            return externalCallsOf(method, ctx).size();
        }
    }

    /**
     * The number of the types whose operations the member calls.
     *
     * <p>It is the other side of the criterion of the Intensive Coupling: the
     * external calls are many, and they concentrate in a few classes, so the
     * number of the classes they concentrate in is the measure that says how
     * concentrated they are.
     */
    public static final class ExternalTypes implements MetricCalculator<BehaviouralNode, Integer> {
        @Override public String id() { return "EXTERNAL_TYPES"; }
        @Override public MetricScope scope() { return MetricScope.METHOD; }

        @Override
        public Integer compute(BehaviouralNode method, MetricContext ctx) {
            Set<String> types = new LinkedHashSet<>();
            for (String call : externalCallsOf(method, ctx)) {
                TypeNode owner = ctx.ownerOfMember(call);
                if (owner != null) {
                    types.add(owner.fqn());
                }
            }
            return types.size();
        }
    }

    /**
     * The operations of other types that the member calls.
     *
     * <p>The calls that the member makes to its own type are not external,
     * and a call to a free function is not the operation of a type at all.
     */
    private static Set<String> externalCallsOf(BehaviouralNode method, MetricContext ctx) {
        Set<String> external = new LinkedHashSet<>();
        String own = method.owner() == null ? null : method.owner().fqn();
        for (String call : method.calledMethods()) {
            TypeNode owner = ctx.ownerOfMember(call);
            if (owner == null) {
                continue;
            }
            if (own != null && own.equals(owner.fqn())) {
                continue;
            }
            external.add(call);
        }
        return external;
    }
}
