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

import io.github.maijunsec.archanalyzer.core.metrics.impl.CohesionMetrics;
import io.github.maijunsec.archanalyzer.core.metrics.impl.CouplingMetrics;
import io.github.maijunsec.archanalyzer.core.metrics.impl.SizeMetrics;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeKind;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Metric tests with hand-computed expectations.
 *
 * <p>The model below is small enough to be checked by hand:
 *
 * <pre>
 *   package p
 *     class A {
 *       int f1; int f2;
 *       void m1() { f1 = 1; b.g1(); b.g2(); }   // complexity 2
 *       int m2() { return f1 + f2; }             // complexity 1
 *     }
 *     class B {
 *       int g1; int g2;
 *       void n1() { a.m1(); }
 *     }
 * </pre>
 */
class MetricsTest {

    private SystemModel model;
    private MetricContext context;

    private TypeNode typeA;
    private TypeNode typeB;
    private BehaviouralNode m1;
    private BehaviouralNode m2;
    private BehaviouralNode n1;

    @BeforeEach
    void setUp() {
        model = new SystemModel("test");
        PackageNode pkg = new PackageNode("p", "p", PackageNode.Kind.PACKAGE,
                null, null, -1, -1);
        model.addPackage(pkg);

        typeA = new TypeNode("p.A", "A", TypeKind.CLASS, false, pkg, "A.java", 1, 20);
        typeB = new TypeNode("p.B", "B", TypeKind.CLASS, false, pkg, "B.java", 1, 20);
        model.addType(typeA);
        model.addType(typeB);

        field("p.A.f1", "f1", typeA, pkg);
        field("p.A.f2", "f2", typeA, pkg);
        field("p.B.g1", "g1", typeB, pkg);
        field("p.B.g2", "g2", typeB, pkg);

        m1 = method("p.A.m1", "m1", typeA, pkg, 2);
        m2 = method("p.A.m2", "m2", typeA, pkg, 1);
        n1 = method("p.B.n1", "n1", typeB, pkg, 1);

        // m1 reads one of its own attributes and two attributes of B.
        m1.addDataAccess("p.A", "f1", true);
        m1.addDataAccess("p.B", "g1", false);
        m1.addDataAccess("p.B", "g2", false);
        // m2 reads two attributes of its own class.
        m2.addDataAccess("p.A", "f1", true);
        m2.addDataAccess("p.A", "f2", true);

        // m1 calls B, B calls A.
        m1.addCall("p.B.n1", "p.B");
        m1.addReferencedType("p.B");
        n1.addCall("p.A.m1", "p.A");
        n1.addReferencedType("p.A");

        // m2 is a pure accessor of its own state.
        m2.markAccessor();

        context = new MetricContext(model);
    }

    private StructuralNode field(String fqn, String name, TypeNode owner, PackageNode pkg) {
        StructuralNode node = new StructuralNode(fqn, name, owner, pkg, "Test.java", 1, 1, false);
        owner.addField(node);
        return node;
    }

    private BehaviouralNode method(String fqn, String name, TypeNode owner,
                                  PackageNode pkg, int complexity) {
        BehaviouralNode node = new BehaviouralNode(fqn, name, owner, pkg, "Test.java", 1, 5,
                complexity, 5, 3, false, false, true);
        owner.addMember(node);
        return node;
    }

    @Test
    @DisplayName("ATFD counts the distinct foreign attributes a method reads")
    void atfdCountsDistinctForeignAttributes() {
        Integer atfd = context.value(new CouplingMetrics.Atfd(), m1);
        Integer atfdOfM2 = context.value(new CouplingMetrics.Atfd(), m2);
        assertEquals(2, atfd);
        assertEquals(0, atfdOfM2);
    }

    @Test
    @DisplayName("FDP counts the distinct providers of the foreign data")
    void fdpCountsDistinctProviders() {
        Integer fdp = context.value(new CouplingMetrics.Fdp(), m1);
        Integer fdpOfM2 = context.value(new CouplingMetrics.Fdp(), m2);
        assertEquals(1, fdp);
        assertEquals(0, fdpOfM2);
    }

    @Test
    @DisplayName("LAA is the share of the accessed attributes that belong to the own class")
    void laaIsLocalityOfAttributeAccess() {
        Double laa = context.value(new CouplingMetrics.Laa(), m1);
        Double laaOfM2 = context.value(new CouplingMetrics.Laa(), m2);
        assertEquals(1.0 / 3.0, laa, 1e-9);
        assertEquals(1.0, laaOfM2, 1e-9);
    }

    @Test
    @DisplayName("AFD is the average number of foreign attributes per method")
    void afdAveragesOverTheMethods() {
        Double afd = context.value(new CouplingMetrics.Afd(), typeA);
        Integer atfdMax = context.value(new CouplingMetrics.AtfdMax(), typeA);
        Double laaMin = context.value(new CouplingMetrics.LaaMin(), typeA);
        assertEquals(1.0, afd, 1e-9);
        assertEquals(2, atfdMax);
        assertEquals(1.0 / 3.0, laaMin, 1e-9);
    }

    @Test
    @DisplayName("TCC and LCC relate the methods that share an own attribute")
    void cohesionCountsSharedAttributes() {
        Double tcc = context.value(new CohesionMetrics.Tcc(), typeA);
        Double lcc = context.value(new CohesionMetrics.Lcc(), typeA);
        assertEquals(1.0, tcc, 1e-9);
        assertEquals(1.0, lcc, 1e-9);
    }

    @Test
    @DisplayName("CBO counts the coupling in both directions")
    void cboIsBidirectional() {
        Integer cboOfA = context.value(new CouplingMetrics.Cbo(), typeA);
        Integer cboOfB = context.value(new CouplingMetrics.Cbo(), typeB);
        assertEquals(1, cboOfA);
        assertEquals(1, cboOfB);
    }

    @Test
    @DisplayName("fan-out and fan-in follow the call graph")
    void fanInAndFanOutFollowCalls() {
        Integer fanOut = context.value(new CouplingMetrics.FanOut(), typeA);
        Integer fanInOfA = context.value(new CouplingMetrics.FanIn(), typeA);
        Integer fanInOfB = context.value(new CouplingMetrics.FanIn(), typeB);
        assertEquals(1, fanOut);
        assertEquals(1, fanInOfA);
        assertEquals(1, fanInOfB);
    }

    @Test
    @DisplayName("the size metrics count members, fields and complexity")
    void sizeMetricsCountTheMembers() {
        Integer nom = context.value(new SizeMetrics.Nom(), typeA);
        Integer noa = context.value(new SizeMetrics.Noa(), typeA);
        Integer wmc = context.value(new SizeMetrics.Wmc(), typeA);
        Integer nomAccessor = context.value(new SizeMetrics.NomAccessor(), typeA);
        Integer nomNonAccessor = context.value(new SizeMetrics.NomNonAccessor(), typeA);
        Integer wmcSub = context.value(new SizeMetrics.WmcNonAccessor(), typeA);
        assertEquals(2, nom);
        assertEquals(2, noa);
        assertEquals(3, wmc);
        assertEquals(1, nomAccessor);
        assertEquals(1, nomNonAccessor);
        assertEquals(2, wmcSub);
    }
}