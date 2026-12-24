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
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeKind;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * A free function that calls a member is one of its callers.
 *
 * <p>The number of the callers of a member is the measure of the fan in on
 * the level of the member, and a free function is a behavioural entity like
 * a member is. A program of C, of Python or of Rust puts a lot of its calls
 * in the free functions, and a count that looks at the members of the types
 * alone would miss them.
 *
 * <p>The model below holds both directions:
 *
 * <pre>
 *   package p   class Worker { void m() {} }
 *               class Caller { void go() {} }
 *   package q   free function f() {}
 * </pre>
 *
 * <p>The free function f calls the member m, and the member go calls the
 * free function f: the measure counts the two in both directions.
 */
class FreeFunctionCallersTest {

    private SystemModel model;
    private MetricContext context;

    private TypeNode worker;
    private TypeNode caller;
    private BehaviouralNode freeFunction;

    @BeforeEach
    void setUp() {
        model = new SystemModel("test");
        PackageNode p = pkg("p");
        PackageNode q = pkg("q");

        worker = type("p.Worker", "Worker", p);
        caller = type("p.Caller", "Caller", p);

        BehaviouralNode m = member("p.Worker.m", "m", worker, p);
        BehaviouralNode go = member("p.Caller.go", "go", caller, p);
        freeFunction = new BehaviouralNode("q.f", "f", null, q,
                "q.java", 1, 5, 1, 5, 5, false, false, true);
        q.addMember(freeFunction);

        // The free function calls the member of the type.
        freeFunction.addCall("p.Worker.m", "p.Worker");
        // The member of the other type calls the free function.
        go.addCall("q.f", null);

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
                                  PackageNode pkg) {
        BehaviouralNode node = new BehaviouralNode(fqn, simpleName, owner, pkg,
                fqn + ".java", 1, 5, 1, 5, 5, false, false, true);
        owner.addMember(node);
        return node;
    }

    @Test
    @DisplayName("the free function that calls a member is one of its callers")
    void theFreeFunctionIsACaller() {
        BehaviouralNode m = worker.members().get(0);
        assertEquals(1, context.value(new CouplingMetrics.Callers(), m),
                "the callers of the member of the type");
    }

    @Test
    @DisplayName("the member that calls a free function is one of its callers")
    void theMemberIsACallerOfTheFreeFunction() {
        assertEquals(1, context.value(new CouplingMetrics.Callers(), freeFunction),
                "the callers of the free function");
    }
}