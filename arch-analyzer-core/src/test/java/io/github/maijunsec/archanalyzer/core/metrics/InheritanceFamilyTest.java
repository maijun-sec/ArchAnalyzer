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
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeKind;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The shape of the hierarchy at the level of a package.
 *
 * <p>Two things are counted the way the measure says. The descendants of a
 * type are taken transitive: a type that stands two steps down the tree is
 * a descendant as well, even when the type in between stands in another
 * package. And the promise that a type makes is not a descent: the class
 * that keeps to an interface is not a descendant of it.
 */
class InheritanceFamilyTest {

    private SystemModel model;
    private MetricContext context;

    /** The two ends of the tree, with the type in between in another package. */
    private PackageNode home;
    private PackageNode abroad;
    /** The package that holds nothing but a promise. */
    private PackageNode promises;

    @BeforeEach
    void setUp() {
        model = new SystemModel("test");
        home = new PackageNode("p", "p", PackageNode.Kind.PACKAGE, null, null, -1, -1);
        abroad = new PackageNode("q", "q", PackageNode.Kind.PACKAGE, null, null, -1, -1);
        promises = new PackageNode("r", "r", PackageNode.Kind.PACKAGE, null, null, -1, -1);
        model.addPackage(home);
        model.addPackage(abroad);
        model.addPackage(promises);

        // The tree of the classes runs p.Root -> q.Middle -> p.Leaf: the type
        // in between stands in another package.
        TypeNode root = type("p.Root", "Root", TypeKind.CLASS, home);
        TypeNode middle = type("q.Middle", "Middle", TypeKind.CLASS, abroad);
        TypeNode leaf = type("p.Leaf", "Leaf", TypeKind.CLASS, home);
        inherits(root, middle);
        inherits(middle, leaf);

        // The promise is not a descent.
        TypeNode contract = type("r.Contract", "Contract", TypeKind.INTERFACE, promises);
        TypeNode keeper = type("r.Keeper", "Keeper", TypeKind.CLASS, promises);
        inherits(keeper, contract);

        context = new MetricContext(model);
    }

    @Test
    @DisplayName("the descendants of a package are taken transitive")
    void theDescendantsAreTransitive() {
        // The descendants of the types of p are q.Middle and p.Leaf: the
        // leaf is two steps down, and the type in between stands elsewhere.
        // The direct ones are q.Middle alone, so the ratio would be a half.
        assertEquals(1.0, context.value(new InheritanceMetrics.DescendantRatio(), home));
    }

    @Test
    @DisplayName("the promise that a type makes is not a descent")
    void thePromiseIsNotADescent() {
        // r holds a contract and the class that keeps to it. The class is
        // not a descendant of the contract, so the package has none.
        assertEquals(0.0, context.value(new InheritanceMetrics.DescendantRatio(), promises));
    }

    @Test
    @DisplayName("the average width counts the direct subclasses only")
    void theAverageWidthCountsTheDirectOnes() {
        // Only p.Root has a direct subclass, and it stands in another
        // package: the width of the package is one over two types.
        assertEquals(0.5, context.value(new InheritanceMetrics.AvgNdd(), home));
    }

    // ---- helpers -------------------------------------------------------------

    private TypeNode type(String fqn, String name, TypeKind kind, PackageNode pkg) {
        TypeNode node = new TypeNode(fqn, name, kind, kind == TypeKind.INTERFACE, pkg,
                name + ".java", 1, 20);
        model.addType(node);
        return node;
    }

    /** The edge that says that the type keeps to the contract or the class of the other one. */
    private void inherits(TypeNode subType, TypeNode superType) {
        subType.addSuperType(superType);
        superType.addSubType(subType);
        model.addRelation(new Relation(RelationKind.INHERIT, subType, superType));
    }
}
