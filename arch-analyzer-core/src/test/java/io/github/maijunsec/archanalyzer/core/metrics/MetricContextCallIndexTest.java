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

package io.github.maijunsec.archanalyzer.core.metrics;

import io.github.maijunsec.archanalyzer.core.metrics.impl.CouplingMetrics;
import io.github.maijunsec.archanalyzer.core.metrics.impl.CrossProceduralMetrics;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeKind;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The index of the callers of each member answers the search it replaced.
 *
 * <p>Five measures used to search the whole system for every member and for
 * every type of the system: how many members call a member of this type, how
 * many types call this type, how many members of this type nobody calls, how
 * many types this type is coupled to, and how many places call this member.
 * The index of the callers of each member is built once now, and the five
 * measures read it.
 *
 * <p>The index has to answer exactly the question the search answered, and
 * this test holds it to that: for every member of the model, the callers of
 * the index and the callers of the search are the same set.
 *
 * <pre>
 *   package p
 *     class A {
 *       void m1() { b.n1(); }
 *       int m2() { return 1; }
 *     }
 *     class B {
 *       void n1() { a.m1(); }
 *     }
 * </pre>
 */
class MetricContextCallIndexTest {

    private MetricContext context;
    private PackageNode pkg;
    private TypeNode typeA;
    private TypeNode typeB;
    private BehaviouralNode m1;
    private BehaviouralNode m2;
    private BehaviouralNode n1;

    @BeforeEach
    void setUp() {
        SystemModel model = new SystemModel("test");
        pkg = new PackageNode("p", "p", PackageNode.Kind.PACKAGE,
                null, null, -1, -1);
        model.addPackage(pkg);

        typeA = new TypeNode("p.A", "A", TypeKind.CLASS, false, pkg, "A.java", 1, 20);
        typeB = new TypeNode("p.B", "B", TypeKind.CLASS, false, pkg, "B.java", 1, 20);
        model.addType(typeA);
        model.addType(typeB);

        m1 = method("p.A.m1", "m1", typeA, pkg, 1);
        m2 = method("p.A.m2", "m2", typeA, pkg, 1);
        n1 = method("p.B.n1", "n1", typeB, pkg, 1);

        m1.addCall("p.B.n1", "p.B");
        m1.addReferencedType("p.B");
        n1.addCall("p.A.m1", "p.A");
        n1.addReferencedType("p.A");
        m2.markAccessor();

        context = new MetricContext(model);
    }

    private BehaviouralNode method(String fqn, String name, TypeNode owner,
                                  PackageNode pkg, int complexity) {
        BehaviouralNode node = new BehaviouralNode(fqn, name, owner, pkg, "Test.java", 1, 5,
                complexity, 5, 3, false, false, true);
        owner.addMember(node);
        return node;
    }

    /** The callers of a member, found by searching the whole system. */
    private Set<String> callersFoundBySearching(String memberFqn) {
        Set<String> callers = new HashSet<>();
        for (BehaviouralNode member : context.allMembers()) {
            if (member.calledMethods().contains(memberFqn)) {
                callers.add(member.fqn());
            }
        }
        return callers;
    }

    @Test
    @DisplayName("the index holds the callers of every member the search finds")
    void theIndexHoldsTheCallersTheSearchFinds() {
        Map<String, Set<String>> index = context.callersByCallee();
        for (BehaviouralNode member : context.allMembers()) {
            Set<String> found = index.get(member.fqn());
            Set<String> expected = callersFoundBySearching(member.fqn());
            if (expected.isEmpty()) {
                assertTrue(found == null || found.isEmpty(),
                        "the index holds callers of " + member.fqn() + ": " + found);
            } else {
                assertEquals(expected, found,
                        "the callers of " + member.fqn());
            }
        }
    }

    @Test
    @DisplayName("the index holds every name the members call")
    void theIndexHoldsEveryCalledName() {
        Set<String> called = new HashSet<>();
        for (BehaviouralNode member : context.allMembers()) {
            called.addAll(member.calledMethods());
        }
        assertTrue(context.callersByCallee().keySet().containsAll(called));
    }

    @Test
    @DisplayName("the members that call a member are the callers of the index")
    void theCallersOfTheIndexAreTheCallersOfTheMember() {
        assertEquals(Set.of("p.B.n1"), context.callersByCallee().get("p.A.m1"));
        assertEquals(Set.of("p.A.m1"), context.callersByCallee().get("p.B.n1"));
    }

    @Test
    @DisplayName("the measures that read the index keep their value")
    void theMeasuresThatReadTheIndexKeepTheirValue() {
        assertEquals(1, context.value(new CouplingMetrics.Cbo(), typeA));
        assertEquals(1, context.value(new CouplingMetrics.Cbo(), typeB));
        assertEquals(1, context.value(new CouplingMetrics.Callers(), m1));
        assertEquals(1, context.value(new CouplingMetrics.Callers(), n1));
        assertEquals(0, context.value(new CouplingMetrics.Callers(), m2));
        assertEquals(1, context.value(new CrossProceduralMetrics.AffectedCallers(), typeA));
        assertEquals(1, context.value(new CrossProceduralMetrics.AffectedCallers(), typeB));
        assertEquals(1, context.value(new CrossProceduralMetrics.ClientClasses(), typeA));
        assertEquals(1, context.value(new CrossProceduralMetrics.ClientClasses(), typeB));
        assertEquals(0, context.value(new CrossProceduralMetrics.UnusedMembers(), typeA));
        assertEquals(0, context.value(new CrossProceduralMetrics.UnusedMembers(), typeB));
    }

    @Test
    @DisplayName("a member of a package that calls nothing has no callers")
    void aMemberThatCallsNothingHasNoCallers() {
        assertEquals(0, context.value(new CouplingMetrics.Callers(), m2));
        assertEquals(Set.of(), context.callersByCallee()
                .getOrDefault("p.A.m2", Set.of()));
    }

    /** The fields of the model are not members of it. */
    @Test
    @DisplayName("the fields of a type are not in the index of the members")
    void theFieldsAreNotInTheIndex() {
        StructuralNode field = new StructuralNode("p.A.f1", "f1", typeA, pkg,
                "Test.java", 1, 1, false);
        typeA.addField(field);
        assertNull(context.callersByCallee().get("p.A.f1"));
    }
}
