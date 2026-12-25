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
package io.github.maijunsec.archanalyzer.python;

import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The value that a body returns says what the call returns
 *
 * <p>The source does not always annotate what a member returns, and the value
 * that the body returns says it: "return self" returns an object of the class
 * that declares the member, "return Order()" returns an order, and
 * "return self.order" returns what the attribute holds.
 *
 * <p>The extractor did not keep the value that a body returns, so the model
 * held no type for such a member, and the reads on the result of the call were
 * looked up in the wrong type - and their absence was counted as a gap of the
 * model.
 *
 */
class PythonReturnValueTest {

    /** The sample: the members that return a value of their own. */
    private static final Path SAMPLE = Path.of("src", "test", "resources",
            "r82returnvalue");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    private String returnTypeOf(SystemModel model, String fqn) {
        for (var type : model.types()) {
            for (var member : type.members()) {
                if (member.fqn().equals(fqn)) {
                    return member.returnTypeFqn();
                }
            }
        }
        throw new AssertionError("the model holds no member " + fqn);
    }

    private boolean hasRelation(SystemModel model, RelationKind kind,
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

    private List<String> gaps(SystemModel model) {
        return model.unresolvedSamples().stream()
                .map(gap -> gap.kind() + ":" + gap.symbol())
                .toList();
    }

    @Test
    @DisplayName("the value that a body returns says what the member returns")
    void theValueThatABodyReturnsSaysWhatTheMemberReturns() {
        SystemModel model = model();

        // "return self" returns an order, and "return Order()" returns an
        // order as well.
        assertEquals("pkg.Order",
                returnTypeOf(model, "pkg.Order.copy(0)"),
                "the type that the body returns");
        assertEquals("pkg.Order",
                returnTypeOf(model, "pkg.Order.fresh(0)"),
                "the type that the body builds");

        // "return self.order" returns what the attribute holds.
        assertEquals("pkg.Order",
                returnTypeOf(model, "pkg.Basket.current(0)"),
                "the type of the attribute that the body returns");

        // A body that returns nothing says nothing about a type.
        assertNull(returnTypeOf(model, "pkg.Order.nothing(0)"),
                "the type of the member that returns nothing");
    }

    @Test
    @DisplayName("the call of a member returns what the body of the member returns")
    void theCallOfAMemberReturnsWhatTheBodyOfTheMemberReturns() {
        SystemModel model = model();

        // The body of "copied" returns a variable that holds the copy of an
        // order, and the copy of an order is an order.
        assertEquals("pkg.Order",
                returnTypeOf(model, "pkg.Service.copied(0)"),
                "the type of the variable that the body returns");

        // The body of "fresh" returns the call that builds an order.
        assertEquals("pkg.Order",
                returnTypeOf(model, "pkg.Service.fresh(0)"),
                "the type of the call that the body returns");

        // The body of "held" returns the call that hands back the order
        // the basket holds.
        assertEquals("pkg.Order",
                returnTypeOf(model, "pkg.Service.held(0)"),
                "the type of the call of another member");

        // The body of "total_of" returns the total of the order, and the
        // total is a number: the body says nothing about a type of the
        // project.
        assertNull(returnTypeOf(model, "pkg.Service.total_of(0)"),
                "the type of the member that returns a number");

        // The read of the total is made on the order that the call of the
        // body returns.
        assertTrue(hasRelation(model, RelationKind.ACCESS,
                        "pkg.Service.total_of(0)",
                        "pkg.Order.total"),
                "the read of the total of the order");

        assertEquals(List.of(), gaps(model), "gaps: " + model.unresolvedSamples());
    }
}
