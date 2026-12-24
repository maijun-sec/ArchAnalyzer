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

package io.github.maijunsec.archanalyzer.java;

import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The frontend has to read the whole of a type, not only its outer shell.
 *
 * <p>A nested type, the body of a constructor, the creation of an object and
 * a switch expression are all part of the design of a type. When the
 * frontend left them out, the edges of the project were thinner than the
 * code: an inner class contributed no call and no access at all, and the
 * arms of a switch expression were no decision points.
 */
class JavaModernSyntaxTest {

    private static final Path MODERN = Path.of("src", "test", "resources", "modern");

    private static SystemModel model() {
        return new JavaParserFrontend().parse(ParseRequest.ofSources(List.of(MODERN)));
    }

    @Test
    @DisplayName("the members of a nested type carry their own edges")
    void resolvesTheNestedType() {
        SystemModel model = model();
        TypeNode nested = model.typeByFqn("com.example.modern.Order.Nested").orElseThrow();
        assertEquals("Nested", nested.simpleName());

        BehaviouralNode bump = nested.memberByFqn("com.example.modern.Order.Nested.bump(int)");
        // The counter of the nested type is read and written by its own
        // method, and the edge is drawn.
        assertTrue(hasRelation(model, RelationKind.ACCESS,
                        "com.example.modern.Order.Nested.bump(int)",
                        "com.example.modern.Order.Nested.counter"),
                "the counter of the nested type is not read");
    }

    @Test
    @DisplayName("the body of a constructor is read")
    void resolvesTheConstructor() {
        SystemModel model = model();
        TypeNode order = model.typeByFqn("com.example.modern.Order").orElseThrow();
        BehaviouralNode constructor = order.memberByFqn("com.example.modern.Order.Order(com.example.modern.Customer,java.lang.String)");
        assertTrue(constructor.isConstructor());
        assertTrue(hasRelation(model, RelationKind.ACCESS,
                        "com.example.modern.Order.Order(com.example.modern.Customer,java.lang.String)",
                        "com.example.modern.Order.customer"),
                "the constructor does not read the customer it holds");
    }

    @Test
    @DisplayName("the creation of an object is a call and a dependency")
    void resolvesTheObjectCreation() {
        SystemModel model = model();
        assertTrue(hasRelation(model, RelationKind.CALL,
                        "com.example.modern.Order.fresh()",
                        "com.example.modern.Customer.Customer(java.lang.String)"),
                "the creation of the customer is not a call");
        assertTrue(hasRelation(model, RelationKind.REFER,
                        "com.example.modern.Order.fresh()",
                        "com.example.modern.Customer"),
                "the creation of the customer is not a dependency");
    }

    @Test
    @DisplayName("every arm of a switch expression is a decision")
    void countsTheSwitchExpression() {
        BehaviouralNode weight = model().typeByFqn("com.example.modern.Order").orElseThrow()
                .memberByFqn("com.example.modern.Order.weight(java.lang.String)");
        // One base and the three arms of the switch expression.
        assertEquals(4, weight.cyclomaticComplexity());
    }

    private static boolean hasRelation(SystemModel model, RelationKind kind,
                                       String source, String target) {
        for (Relation relation : model.relations()) {
            if (relation.kind() == kind
                    && relation.source().fqn().equals(source)
                    && relation.target().fqn().equals(target)) {
                return true;
            }
        }
        return false;
    }
}
