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

import io.github.maijunsec.archanalyzer.core.metrics.impl.InheritanceMetrics;
import io.github.maijunsec.archanalyzer.core.metrics.impl.RelationShapeMetrics;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeKind;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * An interface is a promise and not an ancestor.
 *
 * <p>A class that implements an interface has to provide the operations of
 * the interface, but it inherits nothing from it: the state of the
 * interface is not its state and the interface is not one of its
 * ancestors. The tree of the classes and the tree of the contracts are
 * therefore two trees, and the measures of the inheritance family count
 * the one the type belongs to.
 *
 * <p>The operations are counted apart from that: a class that implements
 * an interface does replace the operations of the interface, and the
 * measures of the overridden operations keep saying so.
 */
class HierarchyMetricsTest {

    private SystemModel model;
    private MetricContext context;

    private TypeNode handler;
    private TypeNode controller;
    private TypeNode base;
    private TypeNode service;

    @BeforeEach
    void setUp() {
        model = new SystemModel("test");
        PackageNode pkg = new PackageNode("p", "p", PackageNode.Kind.PACKAGE,
                null, null, -1, -1);
        model.addPackage(pkg);

        handler = type("p.Handler", "Handler", TypeKind.INTERFACE, pkg);
        controller = type("p.Controller", "Controller", TypeKind.INTERFACE, pkg);
        base = type("p.Base", "Base", TypeKind.CLASS, pkg);
        service = type("p.Service", "Service", TypeKind.CLASS, pkg);

        field("p.Handler.id", "id", handler, pkg);
        field("p.Base.shared", "shared", base, pkg);

        method("p.Handler.handle", "handle", handler, pkg);
        method("p.Controller.handle", "handle", controller, pkg);
        method("p.Base.shared", "shared", base, pkg);
        method("p.Service.handle", "handle", service, pkg);

        // The contract hierarchy and the class hierarchy are two trees.
        inherits(controller, handler);
        inherits(service, base);
        // The class keeps to the contract of the interface, but it does not
        // extend it.
        inherits(service, controller);

        context = new MetricContext(model);
    }

    @Test
    @DisplayName("the interface a class implements is not one of its ancestors")
    void theInterfaceIsNotAnAncestor() {
        assertEquals(1, context.value(new InheritanceMetrics.Ancestors(), service));
        assertEquals(2, context.value(new InheritanceMetrics.Dit(), service));
    }

    @Test
    @DisplayName("a class that implements an interface is not a subclass of it")
    void theImplementerIsNotASubclass() {
        assertEquals(0, context.value(new InheritanceMetrics.Ndd(), controller));
        assertEquals(1, context.value(new InheritanceMetrics.Ndd(), handler));
        assertEquals(1, context.value(new InheritanceMetrics.Ndd(), base));
    }

    @Test
    @DisplayName("the tree of the contracts is a tree of its own")
    void theContractTreeIsItsOwn() {
        assertEquals(1, context.value(new InheritanceMetrics.Ancestors(), controller));
        assertEquals(2, context.value(new InheritanceMetrics.Dit(), controller));
        assertEquals(1, context.value(new InheritanceMetrics.Hit(), handler));
    }

    @Test
    @DisplayName("the state of an interface is not inherited state")
    void theStateOfAnInterfaceIsNotInherited() {
        // The class inherits the field of the base class and not the one of
        // the interface.
        assertEquals(1, context.value(new RelationShapeMetrics.InheritedFields(), service));
    }

    @Test
    @DisplayName("the operations of the interface are still counted as replaced")
    void theOperationsOfTheInterfaceAreCounted() {
        // The class replaces the operation of the interface, so the measures
        // of the overridden operations say so.
        assertEquals(2, context.value(new RelationShapeMetrics.Noi(), service));
        assertEquals(1, context.value(new RelationShapeMetrics.Noo(), service));
    }

    // ---- helpers -------------------------------------------------------------

    private TypeNode type(String fqn, String name, TypeKind kind, PackageNode pkg) {
        TypeNode node = new TypeNode(fqn, name, kind, kind == TypeKind.INTERFACE, pkg,
                name + ".java", 1, 20);
        model.addType(node);
        return node;
    }

    private StructuralNode field(String fqn, String name, TypeNode owner, PackageNode pkg) {
        StructuralNode node = new StructuralNode(fqn, name, owner, pkg, "Test.java", 1, 1, false);
        owner.addField(node);
        return node;
    }

    private BehaviouralNode method(String fqn, String name, TypeNode owner, PackageNode pkg) {
        BehaviouralNode node = new BehaviouralNode(fqn, name, owner, pkg, "Test.java", 1, 5,
                1, 5, 3, false, false, false);
        owner.addMember(node);
        return node;
    }

    /** The edge that says that the type keeps to the contract of the other one. */
    private void inherits(TypeNode subType, TypeNode superType) {
        subType.addSuperType(superType);
        superType.addSubType(subType);
        model.addRelation(new Relation(RelationKind.INHERIT, subType, superType));
    }
}
