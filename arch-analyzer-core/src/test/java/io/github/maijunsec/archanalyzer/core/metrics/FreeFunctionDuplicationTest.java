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

import io.github.maijunsec.archanalyzer.core.metrics.impl.RelationShapeMetrics;
import io.github.maijunsec.archanalyzer.core.metrics.impl.SystemShapeMetrics;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.SystemEntity;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeKind;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The free functions are a part of the code of the system, and the code they
 * write twice is a part of the duplication of the system.
 *
 * <p>The share of the code of a system that is written more than once is a
 * measure of the system as a whole, and the free functions of the packages
 * are code of that system. The index of the system therefore counts them as
 * well: the owner of a free function is its package, and a block that is
 * written in two owners is a copy between them, the way a block that is
 * written in two types is a copy between the types.
 *
 * <p>The model below holds the three cases at once:
 *
 * <pre>
 *   package p   class Worker { void m() { a }  void m2() { d } }
 *               class Other  { void m2() { d } }
 *   package q   free function f() { a }
 *   package r   free function g() { a }  free function h() { b }  free function i() { b }
 * </pre>
 *
 * <p>The block a is written by a member of a type and by the free functions
 * of two packages: it is a copy of the system, and it is fifteen lines. The
 * block b is written by two free functions of one package: it is the copy
 * inside one owner, and it is left to the measures of the owner. The block d
 * is written by two types: it is the copy across types, and the ten lines
 * of it are the ones the type level measures count as well.
 */
class FreeFunctionDuplicationTest {

    /** The block that a type and two packages write. */
    private static final String[] SHARED = {"a1", "a2", "a3", "a4", "a5"};
    /** The block that two free functions of one package write. */
    private static final String[] TWICE = {"b1", "b2", "b3", "b4", "b5"};
    /** The block that two types write. */
    private static final String[] ACROSS = {"d1", "d2", "d3", "d4", "d5"};

    private SystemModel model;
    private MetricContext context;

    private PackageNode p;
    private PackageNode q;
    private PackageNode r;

    private TypeNode worker;
    private TypeNode other;

    @BeforeEach
    void setUp() {
        model = new SystemModel("test");
        p = pkg("p");
        q = pkg("q");
        r = pkg("r");

        worker = type("p.Worker", "Worker", p);
        other = type("p.Other", "Other", p);

        // The member of a type that writes the block of the two packages.
        member("p.Worker.m", "m", worker, p, SHARED);
        // The free function of the second package that writes it as well.
        freeFunction("q.f", "f", q, SHARED);
        // The free function of the third package that writes it as well.
        freeFunction("r.g", "g", r, SHARED);
        // The two free functions of one package that write the same block:
        // it is the copy inside one owner.
        freeFunction("r.h", "h", r, TWICE);
        freeFunction("r.i", "i", r, TWICE);
        // The two types that write the same block: it is the copy across
        // types.
        member("p.Worker.m2", "m2", worker, p, ACROSS);
        member("p.Other.m2", "m2", other, p, ACROSS);

        context = new MetricContext(model);
    }

    private PackageNode pkg(String fqn) {
        PackageNode node = new PackageNode(fqn, fqn, PackageNode.Kind.PACKAGE,
                null, null, -1, -1);
        model.addPackage(node);
        return node;
    }

    private TypeNode type(String fqn, String simpleName, PackageNode pkg) {
        TypeNode node = new TypeNode(fqn, simpleName, TypeKind.CLASS, false, pkg,
                fqn + ".java", 1, 10);
        model.addType(node);
        return node;
    }

    private BehaviouralNode member(String fqn, String simpleName, TypeNode owner,
                                  PackageNode pkg, String... hashes) {
        BehaviouralNode node = new BehaviouralNode(fqn, simpleName, owner, pkg,
                fqn + ".java", 1, 5, 1, 5, 5, false, false, true);
        owner.addMember(node);
        for (String hash : hashes) {
            node.addSourceLineHash(hash);
        }
        return node;
    }

    private BehaviouralNode freeFunction(String fqn, String simpleName,
                                         PackageNode pkg, String... hashes) {
        BehaviouralNode node = new BehaviouralNode(fqn, simpleName, null, pkg,
                fqn + ".java", 1, 5, 1, 5, 5, false, false, true);
        pkg.addMember(node);
        for (String hash : hashes) {
            node.addSourceLineHash(hash);
        }
        return node;
    }

    @Test
    @DisplayName("the block that a free function and a type write is a copy of the system")
    void theFreeFunctionsAreCounted() {
        // The five lines of the block a, three times over: once in the
        // member of the type and once in the free function of each of the
        // two packages. The five lines of the block d, twice over, in the
        // two types that write it.
        assertEquals(25, context.duplicatedLinesInSystem());
    }

    @Test
    @DisplayName("the share of the duplicated code of the system counts the free functions")
    void theShareCountsTheFreeFunctions() {
        SystemEntity system = new SystemEntity(model);
        // Seven members of five code lines each, and twenty-five of them
        // are the lines of a block that is written twice.
        assertEquals(25.0 / 35.0,
                context.value(new SystemShapeMetrics.Duplication(), system), 1e-9);
    }

    @Test
    @DisplayName("the copy inside one owner is left to the measures of the owner")
    void theCopyInsideOneOwnerIsNotCounted() {
        // The two free functions of the package r write the same block, and
        // it is the copy inside one owner: the system does not count it.
        assertEquals(25, context.duplicatedLinesInSystem());
        // The copy across types is the one the type level measures count:
        // the block that a type and a package write is not a copy across
        // types, so it is not counted here.
        assertEquals(5, context.value(new RelationShapeMetrics.DuplicatedLines(), worker));
        assertEquals(5, context.value(new RelationShapeMetrics.DuplicatedLines(), other));
        assertEquals(0, context.value(new RelationShapeMetrics.DuplicatedLinesLocal(), worker));
    }
}