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
import io.github.maijunsec.archanalyzer.core.metrics.impl.CrossProceduralMetrics;
import io.github.maijunsec.archanalyzer.core.metrics.impl.InheritanceMetrics;
import io.github.maijunsec.archanalyzer.core.metrics.impl.MethodShapeMetrics;
import io.github.maijunsec.archanalyzer.core.metrics.impl.PackageShapeMetrics;
import io.github.maijunsec.archanalyzer.core.metrics.impl.RelationShapeMetrics;
import io.github.maijunsec.archanalyzer.core.metrics.impl.TypeMetrics;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeKind;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Metric tests with hand-computed expectations for the measures that the
 * shape, relation and package families add.
 *
 * <p>The model below is small enough to be checked by hand:
 *
 * <pre>
 *   package p
 *     class Base {
 *       int b1;
 *       void bm() { }                      // complexity 1, loc 2, nloc 1
 *     }
 *     class A extends Base {
 *       int f1; int f2;
 *       void m1(int x, String y) {         // complexity 3, loc 12, nloc 4, nesting 2
 *         f1 = 1;
 *         if (x > 0) { f2 = 2; }
 *       }
 *       int m2() { return f1 + f2; }       // complexity 1, loc 3, nloc 1
 *       static void s1() { }               // static, calls B.n1
 *       void bm() { b1 = 1; }              // overrides Base.bm, uses the inherited state
 *     }
 *     class B {
 *       int g1;
 *       void n1(int a, String b) { }       // the same parameter pair as m1
 *     }
 *   package q
 *     enum E { A, B }
 *     struct S { int v; }
 * </pre>
 */
class ExtendedMetricsTest {

    private SystemModel model;
    private MetricContext context;

    private TypeNode typeA;
    private TypeNode typeBase;
    private TypeNode typeB;
    private TypeNode typeE;
    private TypeNode typeS;
    private TypeNode typeC;
    private PackageNode packageP;
    private PackageNode packageQ;

    private BehaviouralNode m1;
    private BehaviouralNode m2;
    private BehaviouralNode s1;
    private BehaviouralNode bm;
    private BehaviouralNode bmBase;
    private BehaviouralNode n1;
    private BehaviouralNode cm;

    @BeforeEach
    void setUp() {
        model = new SystemModel("test");
        packageP = new PackageNode("p", "p", PackageNode.Kind.PACKAGE, null, null, -1, -1);
        packageQ = new PackageNode("q", "q", PackageNode.Kind.PACKAGE, null, null, -1, -1);
        model.addPackage(packageP);
        model.addPackage(packageQ);

        typeBase = new TypeNode("p.Base", "Base", TypeKind.CLASS, false, packageP, "Base.java", 1, 4);
        typeA = new TypeNode("p.A", "A", TypeKind.CLASS, false, packageP, "A.java", 1, 30);
        typeB = new TypeNode("p.B", "B", TypeKind.CLASS, false, packageP, "B.java", 1, 10);
        typeE = new TypeNode("q.E", "E", TypeKind.ENUM, false, packageQ, "E.java", 1, 3);
        typeS = new TypeNode("q.S", "S", TypeKind.STRUCT, false, packageQ, "S.java", 1, 3);
        typeC = new TypeNode("q.C", "C", TypeKind.CLASS, false, packageQ, "C.java", 1, 3);
        model.addType(typeBase);
        model.addType(typeA);
        model.addType(typeB);
        model.addType(typeE);
        model.addType(typeS);
        model.addType(typeC);
        typeA.addSuperType(typeBase);
        typeBase.addSubType(typeA);

        field("p.Base.b1", "b1", typeBase, packageP);
        field("p.A.f1", "f1", typeA, packageP);
        field("p.A.f2", "f2", typeA, packageP);
        field("p.B.g1", "g1", typeB, packageP);
        field("q.S.v", "v", typeS, packageQ);

        bmBase = method("p.Base.bm", "bm", typeBase, packageP, 1, 2, 1);
        bm = method("p.A.bm", "bm", typeA, packageP, 1, 2, 1);
        m1 = method("p.A.m1", "m1", typeA, packageP, 3, 12, 4);
        m2 = method("p.A.m2", "m2", typeA, packageP, 1, 3, 1);
        s1 = method("p.A.s1", "s1", typeA, packageP, 1, 2, 1, true);
        n1 = method("p.B.n1", "n1", typeB, packageP, 1, 3, 1);
        cm = method("q.C.cm", "cm", typeC, packageQ, 1, 3, 1);

        // m1 reads two attributes of its own class and calls a method of B.
        m1.addDataAccess("p.A", "f1", true);
        m1.addDataAccess("p.A", "f2", true);
        m1.addCall("p.B.n1", "p.B");
        // m2 reads the same two attributes, so the two methods are cohesive.
        m2.addDataAccess("p.A", "f1", true);
        m2.addDataAccess("p.A", "f2", true);
        // bm overrides the member of the base class and uses its state.
        bm.addDataAccess("p.Base", "b1", true);
        // s1 only passes its work on.
        s1.addCall("p.B.n1", "p.B");

        // A pair of domain types that three different owners carry
        // together: that is what a data clump looks like.
        m1.addParameterType("p.Order");
        m1.addParameterType("p.Customer");
        n1.addParameterType("p.Order");
        n1.addParameterType("p.Customer");
        cm.addParameterType("p.Order");
        cm.addParameterType("p.Customer");

        m1.setMaxNestingDepth(2);

        // Every member carries the signatures of its code lines.
        m2.addSourceLineHash("h5");
        s1.addSourceLineHash("h6");
        bm.addSourceLineHash("h7");
        bmBase.addSourceLineHash("h8");
        n1.addSourceLineHash("h9");

        // A block of five lines that the member of A and the member of B
        // share: that is what duplicated code looks like.
        m1.addSourceLineHash("h1");
        m1.addSourceLineHash("h2");
        m1.addSourceLineHash("h3");
        m1.addSourceLineHash("h4");
        m1.addSourceLineHash("d1");
        m1.addSourceLineHash("d2");
        m1.addSourceLineHash("d3");
        m1.addSourceLineHash("d4");
        m1.addSourceLineHash("d5");
        n1.addSourceLineHash("h1");
        n1.addSourceLineHash("h2");
        n1.addSourceLineHash("d1");
        n1.addSourceLineHash("d2");
        n1.addSourceLineHash("d3");
        n1.addSourceLineHash("d4");
        n1.addSourceLineHash("d5");
        m1.addCallChain(List.of("p.A.m1", "p.B.n1", "p.C.c1"));

        context = new MetricContext(model);
    }

    private StructuralNode field(String fqn, String name, TypeNode owner, PackageNode pkg) {
        StructuralNode node = new StructuralNode(fqn, name, owner, pkg, "Test.java", 1, 1, false);
        owner.addField(node);
        return node;
    }

    private BehaviouralNode method(String fqn, String name, TypeNode owner,
                                  PackageNode pkg, int complexity, int loc, int nloc) {
        return method(fqn, name, owner, pkg, complexity, loc, nloc, false);
    }

    private BehaviouralNode method(String fqn, String name, TypeNode owner,
                                  PackageNode pkg, int complexity, int loc, int nloc,
                                  boolean isStatic) {
        BehaviouralNode node = new BehaviouralNode(fqn, name, owner, pkg, "Test.java", 1, loc,
                complexity, loc, nloc, false, isStatic, true);
        owner.addMember(node);
        return node;
    }

    @Test
    @DisplayName("the shape of a member is measured in parameters, lines and nesting")
    void memberShape() {
        assertEquals(2, context.value(new MethodShapeMetrics.Nparam(), m1));
        assertEquals(0, context.value(new MethodShapeMetrics.Nparam(), m2));
        assertEquals(12, context.value(new MethodShapeMetrics.Loc(), m1));
        assertEquals(4, context.value(new MethodShapeMetrics.Nloc(), m1));
        assertEquals(2, context.value(new MethodShapeMetrics.MethodNesting(), m1));
        assertEquals(0, context.value(new MethodShapeMetrics.MethodNesting(), m2));
    }

    @Test
    @DisplayName("the shape of a type is measured in the extreme and the average")
    void typeShape() {
        // The members of A: m1 (12 lines), m2 (3), s1 (2) and bm (2).
        assertEquals(7, context.value(new MethodShapeMetrics.TypeNloc(), typeA));
        assertEquals(12, context.value(new MethodShapeMetrics.MaxLoc(), typeA));
        assertEquals(19.0 / 4.0, context.value(new MethodShapeMetrics.AvgLoc(), typeA), 1e-9);
        assertEquals(3, context.value(new MethodShapeMetrics.MaxCyclo(), typeA));
        assertEquals(6.0 / 4.0, context.value(new MethodShapeMetrics.AvgCyclo(), typeA), 1e-9);
        assertEquals(2, context.value(new MethodShapeMetrics.MaxNesting(), typeA));
        assertEquals(1, context.value(new MethodShapeMetrics.StaticMembers(), typeA));
    }

    @Test
    @DisplayName("the relations of a type count what it overrides and what it uses")
    void typeRelations() {
        assertEquals(1, context.value(new RelationShapeMetrics.Rfc(), typeA));
        assertEquals(1, context.value(new RelationShapeMetrics.Noo(), typeA));
        assertEquals(1, context.value(new RelationShapeMetrics.Noi(), typeA));
        assertEquals(3, context.value(new RelationShapeMetrics.Nnew(), typeA));
        assertEquals(1, context.value(new RelationShapeMetrics.InheritedUsed(), typeA));
        assertEquals(3, context.value(new RelationShapeMetrics.Attributes(), typeA));
        assertEquals(1, context.value(new RelationShapeMetrics.AccessedTypes(), typeA));
        assertEquals(1, context.value(new RelationShapeMetrics.Delegations(), typeA));
        assertEquals(3, context.value(new RelationShapeMetrics.ChainLength(), m1));
    }

    @Test
    @DisplayName("the duplicated lines of a type are the ones another type has as well")
    void duplicatedLines() {
        // The block of five lines that A and B share is the duplicated code.
        assertEquals(5, context.value(new RelationShapeMetrics.DuplicatedLines(), typeA));
        assertEquals(5, context.value(new RelationShapeMetrics.DuplicatedLines(), typeB));
        // A carries seven code lines, five of which are written twice.
        assertEquals(5.0 / 7.0, context.value(new RelationShapeMetrics.DuplicationRatio(), typeA), 1e-9);
        // Nothing is copied inside a single type here.
        assertEquals(0, context.value(new RelationShapeMetrics.DuplicatedLinesLocal(), typeA));
    }

    @Test
    @DisplayName("the cohesion of a type counts the members that share their data")
    void cohesion() {
        // The members that take part: m1, m2 and bm. Only m1 and m2 share data.
        assertEquals(1, context.value(new CohesionMetrics.CohesivePairs(), typeA));
        assertEquals(2, context.value(new CohesionMetrics.CohesiveMembers(), typeA));
        assertEquals(1.0 / 3.0, context.value(new CohesionMetrics.Tcc(), typeA), 1e-9);
        assertEquals(1.0 / 3.0, context.value(new CohesionMetrics.Lcc(), typeA), 1e-9);
        assertEquals(2.0 / 3.0, context.value(new CohesionMetrics.LackOfCohesion(), typeA), 1e-9);
        // The lack of cohesion of Hitz and Montazeri: one member of three is
        // related to no other member.
        assertEquals(1.0 / 3.0, context.value(new CohesionMetrics.LackOfCohesionH(), typeA), 1e-9);
    }

    @Test
    @DisplayName("the inheritance of a type is measured in depth and in use")
    void inheritance() {
        // A sits one level below Base, which is a root of its own.
        assertEquals(2, context.value(new InheritanceMetrics.Dit(), typeA));
        assertEquals(1, context.value(new InheritanceMetrics.Ancestors(), typeA));
        assertEquals(1, context.value(new InheritanceMetrics.Ndd(), typeBase));
        // A reads the state of its ancestor and replaces one of its operations.
        assertEquals(1, context.value(new RelationShapeMetrics.InheritedUsed(), typeA));
        assertEquals(1, context.value(new RelationShapeMetrics.InheritedOperationsUsed(), typeA));
        assertEquals(1, context.value(new RelationShapeMetrics.InheritedFields(), typeA));
    }

    @Test
    @DisplayName("the metrics that look across the types of the system")
    void crossProcedural() {
        // B is called by two members of A, and by no other type.
        assertEquals(1, context.value(new CrossProceduralMetrics.ClientClasses(), typeB));
        assertEquals(2, context.value(new CrossProceduralMetrics.AffectedCallers(), typeB));
        // None of the members of A is called by anybody, but the member
        // that replaces the member of Base is called through its supertype.
        assertEquals(3, context.value(new CrossProceduralMetrics.UnusedMembers(), typeA));
        // A depends on B and on its own ancestor.
        assertEquals(2, context.value(new CrossProceduralMetrics.IndirectDependencies(), typeA));
        // No member calls itself, and the members of A reach no foreign data.
        assertEquals(0, context.value(new CrossProceduralMetrics.Recursive(), m1));
        assertEquals(0, context.value(new CrossProceduralMetrics.AtfdWeighted(), m1));
    }

    @Test
    @DisplayName("a package carries the lines and the complexity of its types")
    void packageShape() {
        // A carries 19 lines, Base 2 and B 3.
        assertEquals(24, context.value(new PackageShapeMetrics.PackageLoc(), packageP));
        // A carries a complexity of 6, Base 1 and B 1.
        assertEquals(8, context.value(new PackageShapeMetrics.PackageCyclo(), packageP));
        assertEquals(1.0, context.value(new PackageShapeMetrics.Distance(), packageP), 1e-9);
        assertEquals(0.0, context.value(new PackageShapeMetrics.ModifiedInstability(), packageP), 1e-9);
    }

    @Test
    @DisplayName("the parameters that travel together are counted")
    void parameterClumps() {
        // The pair of domain types that three owners carry is one clump.
        assertEquals(1, context.value(new PackageShapeMetrics.ClumpParameters(), typeA));
        assertEquals(1, context.value(new PackageShapeMetrics.ClumpParameters(), typeB));
        // A type that carries no such pair carries no clump.
        assertEquals(0, context.value(new PackageShapeMetrics.ClumpParameters(), typeBase));
    }

    @Test
    @DisplayName("the kind of a type is visible to the rules")
    void typeKind() {
        assertEquals(1, context.value(new TypeMetrics.IsEnum(), typeE));
        assertEquals(0, context.value(new TypeMetrics.IsEnum(), typeA));
        assertEquals(1, context.value(new TypeMetrics.IsStruct(), typeS));
        assertEquals(0, context.value(new TypeMetrics.IsStruct(), typeA));
    }
}
