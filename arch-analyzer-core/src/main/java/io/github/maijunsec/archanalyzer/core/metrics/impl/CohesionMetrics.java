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

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Cohesion metrics.
 *
 * <p>TCC and LCC follow the Lanza and Marinescu definition: two methods are
 * directly related when they access at least one common instance variable.
 * TCC counts only shared-variable relations, LCC additionally counts method calls.
 */
public final class CohesionMetrics {

    private CohesionMetrics() {
    }

    /** Tight Class Cohesion: related method pairs divided by all possible pairs. */
    public static final class Tcc implements MetricCalculator<TypeNode, Double> {
        @Override public String id() { return "TCC"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Double compute(TypeNode type, MetricContext ctx) {
            List<BehaviouralNode> methods = ctx.instanceMethods(type);
            int n = methods.size();
            if (n < 2) {
                return 1.0;
            }
            int related = 0;
            for (int i = 0; i < n; i++) {
                for (int j = i + 1; j < n; j++) {
                    if (sharesField(methods.get(i), methods.get(j))) {
                        related++;
                    }
                }
            }
            return (double) related / (n * (n - 1) / 2.0);
        }
    }

    /** Loose Class Cohesion: as TCC but method calls also count as a relation. */
    public static final class Lcc implements MetricCalculator<TypeNode, Double> {
        @Override public String id() { return "LCC"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Double compute(TypeNode type, MetricContext ctx) {
            List<BehaviouralNode> methods = ctx.instanceMethods(type);
            int n = methods.size();
            if (n < 2) {
                return 1.0;
            }
            int related = 0;
            for (int i = 0; i < n; i++) {
                for (int j = i + 1; j < n; j++) {
                    BehaviouralNode a = methods.get(i);
                    BehaviouralNode b = methods.get(j);
                    if (sharesField(a, b) || callsEachOther(a, b)
                            || readsEachOtherData(a, b)) {
                        related++;
                    }
                }
            }
            return (double) related / (n * (n - 1) / 2.0);
        }
    }

    /**
     * The number of directly related pairs of members.
     *
     * <p>Two members are related when they access at least one common
     * attribute of their own type. The count is the numerator of the tight
     * class cohesion.
     */
    public static final class CohesivePairs implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "CM_PAIRS"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Integer compute(TypeNode type, MetricContext ctx) {
            List<BehaviouralNode> methods = ctx.instanceMethods(type);
            int related = 0;
            for (int i = 0; i < methods.size(); i++) {
                for (int j = i + 1; j < methods.size(); j++) {
                    if (sharesField(methods.get(i), methods.get(j))) {
                        related++;
                    }
                }
            }
            return related;
        }
    }

    /**
     * The number of cohesive members.
     *
     * <p>A member is cohesive when it is related to at least one other member
     * of the same type. This is the CM of Lanza and Marinescu.
     */
    public static final class CohesiveMembers implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "CM"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Integer compute(TypeNode type, MetricContext ctx) {
            List<BehaviouralNode> methods = ctx.instanceMethods(type);
            java.util.Set<BehaviouralNode> cohesive = new java.util.LinkedHashSet<>();
            for (int i = 0; i < methods.size(); i++) {
                for (int j = i + 1; j < methods.size(); j++) {
                    if (sharesField(methods.get(i), methods.get(j))) {
                        cohesive.add(methods.get(i));
                        cohesive.add(methods.get(j));
                    }
                }
            }
            return cohesive.size();
        }
    }

    /**
     * The number of non-cohesive members.
     *
     * <p>A member is non-cohesive when it is related to no other member of
     * the same type. This is the NCM of Lanza and Marinescu, and it is the
     * numerator of the lack of cohesion.
     */
    public static final class NonCohesiveMembers implements MetricCalculator<TypeNode, Integer> {
        @Override public String id() { return "NCM"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Integer compute(TypeNode type, MetricContext ctx) {
            List<BehaviouralNode> methods = ctx.instanceMethods(type);
            java.util.Set<BehaviouralNode> cohesive = new java.util.LinkedHashSet<>();
            for (int i = 0; i < methods.size(); i++) {
                for (int j = i + 1; j < methods.size(); j++) {
                    if (sharesField(methods.get(i), methods.get(j))) {
                        cohesive.add(methods.get(i));
                        cohesive.add(methods.get(j));
                    }
                }
            }
            return methods.size() - cohesive.size();
        }
    }

    /**
     * The lack of cohesion in methods, the version of Hitz and Montazeri.
     *
     * <p>It is the share of the members of a type that are related to no
     * other member. It is the metric that the classic criterion of the
     * "low cohesion" smell is built on, and it complements the LCOM, which
     * is derived from the loose class cohesion.
     */
    public static final class LackOfCohesionH implements MetricCalculator<TypeNode, Double> {
        @Override public String id() { return "LCOM_H"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Double compute(TypeNode type, MetricContext ctx) {
            List<BehaviouralNode> methods = ctx.instanceMethods(type);
            if (methods.isEmpty()) {
                return 0.0;
            }
            int nonCohesive = ctx.value(new NonCohesiveMembers(), type);
            return (double) nonCohesive / methods.size();
        }
    }

    /**
     * The lack of cohesion: one minus the loose class cohesion.
     *
     * <p>It reads as a number between zero and one; the closer to one, the
     * less the members of a type have to do with each other. This is the
     * variant that follows from the loose class cohesion; the variant of
     * Hitz and Montazeri is {@link LackOfCohesionH}.
     */
    public static final class LackOfCohesion implements MetricCalculator<TypeNode, Double> {
        @Override public String id() { return "LCOM"; }
        @Override public MetricScope scope() { return MetricScope.TYPE; }

        @Override
        public Double compute(TypeNode type, MetricContext ctx) {
            return 1.0 - ctx.value(new Lcc(), type);
        }
    }

    /**
     * True when both methods access at least one common attribute of their own class.
     *
     * <p>Own data covers direct field access and accessor calls alike, so a class
     * whose getters read the same fields is cohesive in exactly the way Lanza and
     * Marinescu mean it.
     */
    private static boolean sharesField(BehaviouralNode a, BehaviouralNode b) {
        Set<String> shared = new HashSet<>(a.accessesOwnData());
        shared.retainAll(b.accessesOwnData());
        return !shared.isEmpty();
    }

    /** True when one method calls the other. */
    private static boolean callsEachOther(BehaviouralNode a, BehaviouralNode b) {
        return a.calledMethods().contains(b.fqn()) || b.calledMethods().contains(a.fqn());
    }

    /**
     * True when one method reads the state of the class that declares the
     * other method.
     *
     * <p>Lanza and Marinescu count this as a use: a method that reaches into
     * the attributes of the class of another method is related to it, even
     * when neither of them calls the other.
     */
    private static boolean readsEachOtherData(BehaviouralNode a, BehaviouralNode b) {
        TypeNode ownerA = a.owner();
        TypeNode ownerB = b.owner();
        if (ownerA == null || ownerB == null) {
            return false;
        }
        return a.foreignDataProviders().contains(ownerB.fqn())
                || b.foreignDataProviders().contains(ownerA.fqn());
    }
}
