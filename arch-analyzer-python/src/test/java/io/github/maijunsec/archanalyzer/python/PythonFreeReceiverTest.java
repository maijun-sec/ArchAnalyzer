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
 * The receiver of a call is the class that declares the method, but only
 * when the method binds that name.
 *
 * <p>A method that binds no receiver - "def run(helper, value)" - leaves
 * the name "self" free: the name belongs to the body that holds the
 * method, and the object it stands for is the one of that body. The
 * frontend read the receiver as the class that declares the method all
 * the same, so the call of the free name was a gap of the model.
 */
class PythonFreeReceiverTest {

    /** The sample: the orders of the shop. */
    private static final Path SAMPLE = Path.of("src", "test", "resources", "freereceiver");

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
    @DisplayName("a class that a body declares is a type of the model")
    void aClassOfTheBodyIsAType() {
        SystemModel model = model();

        // The class "Helper" that the body of "test_order" declares is the
        // type "OrderTests.test_order.Helper" of the module.
        TypeNode helper = type(model, "shop.orders.OrderTests.test_order.Helper");
        assertEquals("OrderTests.test_order.Helper", helper.simpleName());
    }

    @Test
    @DisplayName("the free name of a body reaches the class that holds the body")
    void aFreeNameReachesTheClassThatHoldsTheBody() {
        SystemModel model = model();

        // The method "run" of the class "Helper" binds no receiver: the
        // name "self" belongs to the body of "test_order", and the object
        // it stands for is an order of the tests. The check of the tests is
        // the one of the class "Checks" they derive from.
        BehaviouralNode run = member(model,
                "shop.orders.OrderTests.test_order.Helper", "run");
        BehaviouralNode assertEqual = member(model, "shop.Checks", "assertEqual");
        assertEquals(1, edgesBetween(model, RelationKind.CALL,
                run.fqn(), assertEqual.fqn()));
    }

    @Test
    @DisplayName("the free name of a definition reaches the class that holds it")
    void aFreeNameOfADefinitionReachesTheClassThatHoldsIt() {
        SystemModel model = model();

        // The definition "check" of the body of "test_order" binds no
        // receiver either, and the name "self" belongs to the body of
        // "test_order" all the same.
        BehaviouralNode check = member(model, "shop.OrderTests", "test_order.check");
        BehaviouralNode assertEqual = member(model, "shop.Checks", "assertEqual");
        assertEquals(1, edgesBetween(model, RelationKind.CALL,
                check.fqn(), assertEqual.fqn()));
    }

    @Test
    @DisplayName("the call of the free name is no gap of the model")
    void theCallOfTheFreeNameIsNoGap() {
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
    void theSampleHoldsNoGapOfTheModel() {
        SystemModel model = model();

        // Every reference of the sample reaches the model.
        assertTrue(model.unresolvedSamples().isEmpty(),
                "the sample holds gaps: " + model.unresolvedSamples());
    }
}
