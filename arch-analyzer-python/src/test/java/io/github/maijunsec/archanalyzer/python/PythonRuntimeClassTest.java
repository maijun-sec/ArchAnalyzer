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
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 * THE SOFTWARE.
 */

package io.github.maijunsec.archanalyzer.python;

import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.ReferenceKind;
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
 * The classes that a body puts together at run time.
 *
 * <p>A body may build a class at run time: "type(name, bases, ns)" and
 * "types.new_class(name, bases)" build one. The bases of that class are put
 * together at run time, and every one of them has, at run time, the
 * members of the other ones. A test is often written as a mixin - a class
 * that holds the tests and names no base class at all - and the mixin is
 * put together with the class of the tests at run time. The frontend read
 * the receiver of the call as the class that was written all the same, so
 * the call of the member the other class holds was a gap of the model.
 */
class PythonRuntimeClassTest {

    /** The sample: the tests of the orders of the shop. */
    private static final Path SAMPLE = Path.of("src", "test", "resources",
            "runtimeclass");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    private static TypeNode type(SystemModel model, String fqn) {
        return model.typeByFqn(fqn).orElseThrow(
                () -> new AssertionError("the model holds no type " + fqn));
    }

    private static long edgesBetween(SystemModel model, RelationKind kind,
                                      String sourceFqn, String targetFqn) {
        return model.relations().stream()
                .filter(relation -> relation.kind() == kind)
                .filter(relation -> relation.source().fqn().equals(sourceFqn))
                .filter(relation -> relation.target().fqn().equals(targetFqn))
                .count();
    }

    private static BehaviouralNode member(SystemModel model, String typeFqn,
                                          String name) {
        TypeNode type = type(model, typeFqn);
        return type.members().stream()
                .filter(member -> member.simpleName().equals(name))
                .findFirst()
                .orElseThrow(() -> new AssertionError(
                        "the member " + name + " of " + typeFqn));
    }

    @Test
    @DisplayName("the mixin is a class of the model")
    void theMixinIsAClassOfTheModel() {
        SystemModel model = model();

        // The class "OrderTests" holds the tests and names no base class:
        // the helper puts it together with the class of the checks at run
        // time.
        TypeNode tests = type(model, "shop.OrderTests");
        assertEquals("OrderTests", tests.simpleName());
    }

    @Test
    @DisplayName("the call of the mixin reaches the class it is put together with")
    void theCallOfTheMixinReachesTheClassItIsPutTogetherWith() {
        SystemModel model = model();

        // The method "test_order" calls "self.assertEqual()", and the
        // method is the one of the class that the helper builds at run
        // time. The check it calls is the one of the class of the checks.
        BehaviouralNode test = member(model, "shop.OrderTests", "test_order");
        BehaviouralNode assertEqual = member(model, "shop.Checks",
                "assertEqual");
        assertEquals(1, edgesBetween(model, RelationKind.CALL,
                test.fqn(), assertEqual.fqn()));
    }

    @Test
    @DisplayName("the call of the ancestor of a mixin reaches the class it is put together with")
    void theCallOfTheAncestorOfAMixinReachesTheClassItIsPutTogetherWith() {
        SystemModel model = model();

        // The class "InvoiceChecks" derives from the mixin "InvoiceTests",
        // and the helper puts "InvoiceChecks" together with the class of
        // the checks at run time. The class that is built at run time has
        // the mixin in its method resolution order, so the body of the
        // mixin reaches the members of the class of the checks.
        BehaviouralNode test = member(model, "shop.InvoiceTests",
                "test_invoice");
        BehaviouralNode assertEqual = member(model, "shop.Checks",
                "assertEqual");
        assertEquals(1, edgesBetween(model, RelationKind.CALL,
                test.fqn(), assertEqual.fqn()));
    }

    @Test
    @DisplayName("the call of the mixin is no gap of the model")
    void theCallOfTheMixinIsNoGap() {
        SystemModel model = model();

        // Every call of the sample reaches a member of the model.
        assertEquals(List.of(), model.unresolvedSamples().stream()
                .filter(gap -> gap.kind() == ReferenceKind.CALL
                        || gap.kind() == ReferenceKind.FIELD)
                .map(gap -> gap.symbol())
                .toList());
    }

    @Test
    @DisplayName("the sample holds no gap of the model")
    void theSampleHoldsNoGap() {
        SystemModel model = model();

        // Every reference of the sample reaches the model.
        assertTrue(model.unresolvedSamples().isEmpty(),
                "the sample holds gaps: " + model.unresolvedSamples());
    }
}