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
import io.github.maijunsec.archanalyzer.core.model.ReferenceKind;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.UnresolvedReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A guard of the builtin isinstance narrows the type of the object it
 * tests.
 *
 * <p>Python says what an object is where it tests it: "if
 * isinstance(paper, Order)" says that the paper is an order, and the body
 * of the guard reads the attributes of an order. The frontend took the
 * first branch of the union that the annotation spells out, looked for the
 * member in that class, did not find it there, and counted the access as a
 * gap in the model - and the model does not miss it: the guard says what
 * the object is, and the model holds that class.
 *
 * <p>A guard that says the opposite - "not isinstance(paper, Order)" -
 * says the same about the "else" branch, and about the code that follows
 * the guard when the body of the guard leaves the function. The "else" of
 * a chain of guards works with the type that is left: the annotation says
 * what the variable holds, and the guards of the chain say what it is not.
 *
 * <p>A guard of the builtin hasattr says that the object has the attribute
 * at run time, whatever the type of the object is. The model holds no
 * field for an attribute that the source creates at run time, and its
 * absence is not a gap in the model.
 */
class PythonGuardNarrowingTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "guard");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the guard that says what the object is resolves the attribute")
    void theGuardThatSaysWhatTheObjectIsResolvesTheAttribute() {
        SystemModel model = model();

        // "paper.total" is read on the paper of the guard, and the guard
        // says that the paper is an order.
        assertNoGap(model, "total", 10);
    }

    @Test
    @DisplayName("the else of the guard works with the type that is left")
    void theElseOfTheGuardWorksWithTheTypeThatIsLeft() {
        SystemModel model = model();

        // The annotation says "Order | Invoice" and the guard says that
        // the paper is not an order: the else reads the number of an
        // invoice.
        assertNoGap(model, "number", 20);
    }

    @Test
    @DisplayName("the code after the guard that leaves the function is narrowed")
    void theCodeAfterTheGuardThatLeavesTheFunctionIsNarrowed() {
        SystemModel model = model();

        // The guard leaves the function when the paper is not an order, so
        // the code that follows works with an order.
        assertNoGap(model, "total", 28);
    }

    @Test
    @DisplayName("the guard of the builtin hasattr says that the attribute is there")
    void theGuardOfTheBuiltinHasattrSaysThatTheAttributeIsThere() {
        SystemModel model = model();

        // "hasattr(paper, 'total')" says that the paper has the attribute
        // at run time, and the model holds no field for it.
        assertNoGap(model, "total", 36);
    }

    @Test
    @DisplayName("the import that names the module by the name it is installed under reaches the class")
    void theImportThatNamesTheModuleByTheNameItIsInstalledUnderReachesTheClass() {
        SystemModel model = model();

        // "from guard.shop.models import Order as Purchase" names the module
        // "shop.models" of the project by the name the package is installed
        // under, and the read of the total of the order reaches the class
        // that the import binds.
        boolean access = false;
        for (var relation : model.relations()) {
            if (relation.kind() == RelationKind.ACCESS
                    && relation.source().fqn().equals("shop.orders::total_of(1)")
                    && relation.target().fqn().equals("shop.Order.total")) {
                access = true;
            }
        }
        assertTrue(access, "the read of the total of the order: "
                + model.relations());
    }

    @Test
    @DisplayName("the sample holds no gap at all")
    void theSampleHoldsNoGapAtAll() {
        SystemModel model = model();

        assertEquals(0, model.unresolvedReferences(),
                "unresolved: " + model.unresolvedSamples());
    }

    /** Whether the model has a gap for the name on the line. */
    private static void assertNoGap(SystemModel model, String symbol, int line) {
        for (UnresolvedReference unresolved : model.unresolvedSamples()) {
            assertTrue(!(unresolved.symbol().equals(symbol)
                            && unresolved.line() == line),
                    "the gap of " + symbol + " on line " + line + ": "
                            + model.unresolvedSamples());
        }
    }
}
