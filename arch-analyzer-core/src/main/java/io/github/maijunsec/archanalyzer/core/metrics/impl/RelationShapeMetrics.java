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
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.TypeKind;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Metrics that describe how a type relates to the types around it.
 *
 * <p>They extend the classic coupling metrics with the ones that the
 * inheritance and the delegation criteria need: how much a type inherits, how
 * much of the inheritance it uses, how much it delegates and how much of its
 * code is copied from somewhere else.
 */
public final class RelationShapeMetrics {

    private RelationShapeMetrics() {
    }

    /**
     * The response for class: the number of distinct methods that the members
     * of a type call.
     */
    public static final class Rfc implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "RFC"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Integer compute(TypeNode type, MetricContext ctx) {
            Set<String> called = new HashSet<>();
            for (BehaviouralNode member : type.members()) {
                called.addAll(member.calledMethods());
            }
            return called.size();
        }
    }

    /**
     * The number of overridden operations: the members of a type that replace
     * a member of one of its supertypes.
     */
    public static final class Noo implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "NOO"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Integer compute(TypeNode type, MetricContext ctx) {
            Set<String> inherited = memberNamesOf(ctx.allSuperTypes(type));
            int count = 0;
            for (BehaviouralNode member : type.members()) {
                if (member.isConstructor()) {
                    continue;
                }
                if (inherited.contains(member.signature())) {
                    count++;
                }
            }
            return count;
        }
    }

    /**
     * The number of overridden operations that come from a superclass.
     *
     * <p>The classic count of overridden operations does not say where the
     * overridden operation comes from. A type that implements an interface
     * replaces the operations of that interface, so the classic count says
     * that it overrides three operations even though it inherits no
     * behaviour at all: an interface carries a contract and not an
     * implementation. This count therefore looks only at the supertypes that
     * are classes, and it is the count that the tradition breaker criterion
     * needs, because a tradition breaker is a type that inherits behaviour
     * from a class and adds nothing of its own.
     */
    public static final class NooSuperclass implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "NOO_SUPERCLASS"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Integer compute(TypeNode type, MetricContext ctx) {
            List<TypeNode> superClasses = new ArrayList<>();
            for (TypeNode superType : ctx.allSuperTypes(type)) {
                if (superType.kind() == TypeKind.INTERFACE
                        || superType.kind() == TypeKind.ANNOTATION) {
                    continue;
                }
                superClasses.add(superType);
            }
            Set<String> inherited = memberNamesOf(superClasses);
            int count = 0;
            for (BehaviouralNode member : type.members()) {
                if (member.isConstructor()) {
                    continue;
                }
                if (inherited.contains(member.signature())) {
                    count++;
                }
            }
            return count;
        }
    }

    /**
     * The number of the contracts the type declares it fulfils.
     *
     * <p>It is the count of the direct supertypes of the type that are
     * abstractions: an interface, an annotation, or an abstract type. The
     * name is the one of the measure of the FAMIX level that inFusion uses
     * for its criterion of the schizophrenic class, and the meaning is the
     * one that every language can hold:
     *
     * <ul>
     *   <li>Java, Kotlin, TypeScript and ArkTS count the interfaces of the
     *       implements clause and the abstract classes the type extends.</li>
     *   <li>Go counts the interfaces the type satisfies and Rust counts the
     *       traits it implements.</li>
     *   <li>C/C++ and Python have no interface, so they count the abstract
     *       base classes, which are the interfaces of those languages.</li>
     *   <li>JavaScript has neither an interface nor an abstract class, so
     *       the count is zero there; the rule set of the language says what
     *       it reads instead.</li>
     * </ul>
     */
    public static final class Nif implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "NIF"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Integer compute(TypeNode type, MetricContext ctx) {
            int count = 0;
            for (TypeNode superType : type.superTypes()) {
                if (superType.kind() == TypeKind.INTERFACE
                        || superType.kind() == TypeKind.ANNOTATION
                        || superType.isAbstract()) {
                    count++;
                }
            }
            return count;
        }
    }

    /** The number of inherited operations. */
    public static final class Noi implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "NOI"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Integer compute(TypeNode type, MetricContext ctx) {
            return memberNamesOf(ctx.allSuperTypes(type)).size();
        }
    }

    /**
     * The number of new operations: the members of a type that do not exist in
     * any of its supertypes.
     */
    public static final class Nnew implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "NNEW"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Integer compute(TypeNode type, MetricContext ctx) {
            Set<String> inherited = memberNamesOf(ctx.allSuperTypes(type));
            int count = 0;
            for (BehaviouralNode member : type.members()) {
                if (member.isConstructor()) {
                    continue;
                }
                if (!inherited.contains(member.signature())) {
                    count++;
                }
            }
            return count;
        }
    }

    /**
     * The number of inherited attributes that the members of a type use.
     *
     * <p>A type that inherits a lot and uses nothing of it refuses the
     * inheritance it asks for.
     */
    public static final class InheritedUsed implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "INHERITED_USED"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Integer compute(TypeNode type, MetricContext ctx) {
            Set<String> superTypes = new HashSet<>();
            for (TypeNode superType : ctx.hierarchyAncestors(type)) {
                superTypes.add(superType.fqn());
            }
            Set<String> used = new LinkedHashSet<>();
            for (BehaviouralNode member : type.members()) {
                for (String access : member.accessesOwnData()) {
                    String provider = access.substring(0, access.indexOf('#'));
                    if (superTypes.contains(provider)) {
                        used.add(access);
                    }
                }
            }
            return used.size();
        }
    }

    /**
     * The number of inherited operations that the type uses.
     *
     * <p>An operation of an ancestor is used when the type replaces it or
     * when it calls it. It is counted apart from the inherited attributes,
     * because the two answer different questions: a type that reads no
     * attribute of its parent refuses the state of the parent, while a type
     * that replaces an operation of its parent does use the contract of the
     * parent even when it touches none of its state.
     */
    public static final class InheritedOperationsUsed implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "INHERITED_OPS_USED"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Integer compute(TypeNode type, MetricContext ctx) {
            Set<String> inherited = memberNamesOf(ctx.allSuperTypes(type));
            Set<String> inheritedNames = new HashSet<>();
            for (String signature : inherited) {
                inheritedNames.add(signature.substring(0, signature.indexOf('(')));
            }
            Set<String> used = new LinkedHashSet<>();
            for (BehaviouralNode member : type.members()) {
                if (!member.isConstructor() && inherited.contains(member.signature())) {
                    used.add("override:" + member.signature());
                }
                for (String called : member.calledMethods()) {
                    String name = BehaviouralNode.memberNameOf(called);
                    if (inheritedNames.contains(name)) {
                        used.add("call:" + name);
                    }
                }
            }
            return used.size();
        }
    }

    /**
     * The number of attributes that the type could inherit.
     *
     * <p>It is the size of the state that the ancestors of the type carry.
     * A type that has an ancestor with state and uses none of it is the case
     * that the refused bequest criterion describes.
     */
    public static final class InheritedFields implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "INHERITED_FIELDS"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Integer compute(TypeNode type, MetricContext ctx) {
            return ctx.inheritedFields(type).size();
        }
    }


    /**
     * The number of the members that the type could inherit.
     *
     * <p>It is the state and the behaviour of the ancestors of the type: the
     * attributes and the operations of the parent classes. A contract is not
     * counted - an interface carries a promise and not an implementation, so
     * there is nothing in it to inherit (see the deviation 17 of the metric
     * definitions).
     */
    public static final class InheritedMembers implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "INHERITED_MEMBERS"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Integer compute(TypeNode type, MetricContext ctx) {
            List<TypeNode> ancestors = inheritingAncestors(type, ctx);
            return inheritingFieldCount(ancestors) + memberNamesOf(ancestors).size();
        }
    }

    /**
     * The number of the inherited members that the type neither uses nor overrides.
     *
     * <p>An inherited attribute is used when a member of the type reads it or
     * writes it, an inherited operation is used when the type replaces it or
     * calls it. What is left is what the child inherits and refuses - the
     * numerator of the share that the criterion of the refused bequest reads.
     */
    public static final class InheritedRefused implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "INHERITED_REFUSED"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Integer compute(TypeNode type, MetricContext ctx) {
            List<TypeNode> ancestors = inheritingAncestors(type, ctx);
            Set<String> inheritedOps = memberNamesOf(ancestors);
            Set<String> ancestorFqns = new HashSet<>();
            for (TypeNode ancestor : ancestors) {
                ancestorFqns.add(ancestor.fqn());
            }
            Set<String> usedFields = new LinkedHashSet<>();
            Set<String> overridden = new LinkedHashSet<>();
            Set<String> called = new LinkedHashSet<>();
            for (BehaviouralNode member : type.members()) {
                for (String access : member.accessesOwnData()) {
                    String provider = access.substring(0, access.indexOf('#'));
                    if (ancestorFqns.contains(provider)) {
                        usedFields.add(access);
                    }
                }
                if (!member.isConstructor() && inheritedOps.contains(member.signature())) {
                    overridden.add(member.signature());
                }
                for (String calledMethod : member.calledMethods()) {
                    called.add(BehaviouralNode.memberNameOf(calledMethod));
                }
            }
            int refusedOps = 0;
            for (String signature : inheritedOps) {
                String name = signature.substring(0, signature.indexOf('('));
                if (!overridden.contains(signature) && !called.contains(name)) {
                    refusedOps++;
                }
            }
            int refusedFields = Math.max(0, inheritingFieldCount(ancestors) - usedFields.size());
            return refusedFields + refusedOps;
        }
    }

    /** The number of distinct attributes that the members of a type access. */
    public static final class Attributes implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "ATTR"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Integer compute(TypeNode type, MetricContext ctx) {
            Set<String> attributes = new LinkedHashSet<>();
            for (BehaviouralNode member : type.members()) {
                attributes.addAll(member.accessesOwnData());
                attributes.addAll(member.accessesForeignData());
            }
            return attributes.size();
        }
    }

    /** The number of distinct types that the members of a type access. */
    public static final class AccessedTypes implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "ACCESSED_TYPES"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Integer compute(TypeNode type, MetricContext ctx) {
            Set<String> types = new LinkedHashSet<>();
            for (BehaviouralNode member : type.members()) {
                types.addAll(member.foreignDataProviders());
                for (String access : member.accessesOwnData()) {
                    types.add(access.substring(0, access.indexOf('#')));
                }
            }
            types.remove(type.fqn());
            return types.size();
        }
    }

    /**
     * The number of unrelated types the members of a type get data from.
     *
     * <p>The mechanism analysis gives the measure of the inFusion form of
     * the God Class criterion: "Capsules Providing Foreign Data", a class
     * that obtains data from several unrelated classes. "Unrelated" is read
     * as "in another package and not an ancestor", so that the measure
     * counts the data that reaches the class from outside its own module.
     *
     * <p>The number of the capsules is the measure; the number of them that
     * makes a class a God Class is a threshold of its own, and it lives in
     * the baseline file next to the other thresholds.
     */
    public static final class CapsulesProvidingForeignData
            implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "CPFD"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Integer compute(TypeNode type, MetricContext ctx) {
            Set<String> ancestors = new HashSet<>();
            for (TypeNode ancestor : ctx.allSuperTypes(type)) {
                ancestors.add(ancestor.fqn());
            }
            String ownPackage = packageOf(type);
            Set<String> capsules = new LinkedHashSet<>();
            for (BehaviouralNode member : type.members()) {
                for (String provider : member.foreignDataProviders()) {
                    TypeNode other = ctx.model().typeByFqn(provider).orElse(null);
                    if (other == null || ancestors.contains(other.fqn())) {
                        continue;
                    }
                    if (packageOf(other).equals(ownPackage)) {
                        continue;
                    }
                    capsules.add(other.fqn());
                }
            }
            return capsules.size();
        }

        /** The package of a type, the empty string when it has none. */
        private static String packageOf(TypeNode type) {
            return type.owningPackage() == null ? "" : type.owningPackage().fqn();
        }
    }

    /**
     * The number of members that only pass their work on.
     *
     * <p>A member that calls exactly one method of another type and touches no
     * data is a pure delegation.
     */
    public static final class Delegations implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "DELEGATIONS"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Integer compute(TypeNode type, MetricContext ctx) {
            int count = 0;
            for (BehaviouralNode member : type.members()) {
                if (member.calledMethods().size() == 1
                        && member.accessesOwnData().isEmpty()
                        && member.accessesForeignData().isEmpty()) {
                    count++;
                }
            }
            return count;
        }
    }

    /**
     * The number of code lines of a type that belong to a duplicated block.
     *
     * <p>A block is a run of five consecutive lines whose normalized shapes are
     * the same. Judging the duplication on blocks and not on single lines is
     * what makes the number mean something: a line that says "}" or "else {"
     * is written everywhere and says nothing about the design, while five
     * lines that are written twice are a copy and paste.
     */
    public static final class DuplicatedLines implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "DUP_LINES"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Integer compute(TypeNode type, MetricContext ctx) {
            return ctx.duplicatedLinesOf(type);
        }
    }

    /**
     * The number of code lines of a type that are copied inside the type.
     *
     * <p>The duplicated code criterion of Lanza and Marinescu judges the code
     * that two classes share. A copy inside one class is the same smell, and
     * it is counted apart so that a report can tell the two cases apart.
     */
    public static final class DuplicatedLinesLocal implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "DUP_LINES_LOCAL"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Integer compute(TypeNode type, MetricContext ctx) {
            return ctx.duplicatedLinesLocalOf(type);
        }
    }

    /**
     * The number of code lines of a type that are copied in one of its siblings.
     *
     * <p>The inFusion help documentation names three kinds of duplication:
     * inside one type, across types and between siblings. The third one is the
     * code that two types with a common parent write twice: it belongs in the
     * parent, and it is written below it twice. It is counted apart from the
     * other two, so that a report can tell which kind it found.
     */
    public static final class DuplicatedLinesSibling implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "DUP_LINES_SIBLING"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Integer compute(TypeNode type, MetricContext ctx) {
            return ctx.duplicatedLinesSiblingOf(type);
        }
    }

    /**
     * The share of the code lines of a type that belong to a duplicated block.
     *
     * <p>The denominator is the number of code lines of the type, so the
     * number reads as "how much of this class was written twice".
     */
    public static final class DuplicationRatio implements MetricCalculator<TypeNode, Double> {
        @Override public String id() { return "DUP_RATIO"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Double compute(TypeNode type, MetricContext ctx) {
            int lines = 0;
            for (BehaviouralNode member : type.members()) {
                lines += member.nloc();
            }
            if (lines == 0) {
                return 0.0;
            }
            return (double) ctx.duplicatedLinesOf(type) / lines;
        }
    }

    /**
     * The length of the longest chain of calls of a member.
     *
     * <p>A chain is a call on the result of another call, as in
     * {@code a.b().c()}. The longer the chain, the more of the structure of
     * the code the caller has to know.
     */
    public static final class ChainLength implements MetricCalculator<BehaviouralNode, Integer> {
        @Override public String id() { return "CHAIN_LENGTH"; }
        @Override public MetricScope scope() { return MetricScope.METHOD; }

        @Override
        public Integer compute(BehaviouralNode method, MetricContext ctx) {
            int max = 0;
            for (List<String> chain : method.callChains()) {
                max = Math.max(max, chain.size());
            }
            return max;
        }
    }

    /**
     * The ancestors of the type that it inherits members from.
     *
     * <p>A contract is left out: an interface carries a promise and not an
     * implementation, so a type that keeps it inherits nothing from it (see
     * the deviation 17 of the metric definitions). The language of Go has no
     * class inheritance at all, and the only tree it has is the tree of the
     * contracts, so there is nothing to inherit there either.
     */
    /**
     * The signatures of the members of a list of types.
     *
     * <p>The signature is the name and the number of parameters, so that two
     * members that only share a name are not mistaken for one that replaces
     * the other. The constructors are left out: a constructor is never
     * inherited.
     */
    private static List<TypeNode> inheritingAncestors(TypeNode type, MetricContext ctx) {
        List<TypeNode> out = new ArrayList<>();
        for (TypeNode ancestor : ctx.hierarchyAncestors(type)) {
            if (ancestor.kind() != TypeKind.INTERFACE && ancestor.kind() != TypeKind.ANNOTATION) {
                out.add(ancestor);
            }
        }
        return out;
    }

    /**
     * The attributes that the ancestors of the list carry.
     *
     * <p>The attributes of a contract are left out, for the same reason as its
     * operations are: a contract carries a promise and not an implementation.
     */
    private static int inheritingFieldCount(List<TypeNode> ancestors) {
        int count = 0;
        for (TypeNode ancestor : ancestors) {
            count += ancestor.fields().size();
        }
        return count;
    }

    private static Set<String> memberNamesOf(List<TypeNode> types) {
        Set<String> names = new HashSet<>();
        for (TypeNode type : types) {
            for (BehaviouralNode member : type.members()) {
                if (member.isConstructor()) {
                    continue;
                }
                names.add(member.signature());
            }
        }
        return names;
    }
}
