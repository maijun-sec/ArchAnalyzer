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
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.UnresolvedReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * The class that holds a descriptor, and the elements of a container.
 *
 * <p>The "cls" of a descriptor is the class that holds the descriptor,
 * and not the class that declares it: the model does not know which
 * class holds it, and the absence of the member is not a gap in it.
 *
 * <p>The elements of a list or a tuple are written down, and the name
 * that takes one of them out of the container holds that element: "te, e =
 * queue.pop()" binds the name "te" to the first element of the tuple and
 * the name "e" to the second one.
 */
class PythonDescriptorHolderTest {

    private SystemModel model(String sample) {
        return new PythonFrontend().parse(ParseRequest.ofSources(
                List.of(Path.of("src", "test", "resources", sample))));
    }
    @Test
    @DisplayName("the class that holds the descriptor is not the class that declares it")
    void theClassThatHoldsTheDescriptorIsNotTheClassThatDeclaresIt() {
        SystemModel model = model("r80descriptor");

        assertNoGap(model, "compile", 7);
    }

    @Test
    @DisplayName("the sample of r80descriptor holds no gap at all")
    void theSampleOfR80descriptorHoldsNoGapAtAll() {
        SystemModel model = model("r80descriptor");

        assertEquals(0, model.unresolvedReferences(),
                "unresolved: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the element that the name takes out of the container")
    void theElementThatTheNameTakesOutOfTheContainer() {
        SystemModel model = model("r80tuple");

        assertNoGap(model, "count", 8);
    }

    @Test
    @DisplayName("the sample of r80tuple holds no gap at all")
    void theSampleOfR80tupleHoldsNoGapAtAll() {
        SystemModel model = model("r80tuple");

        assertEquals(0, model.unresolvedReferences(),
                "unresolved: " + model.unresolvedSamples());
    }

    /** Whether the model has a gap for the name on the line. */
    private static void assertNoGap(SystemModel model, String symbol, int line) {
        for (UnresolvedReference unresolved : model.unresolvedSamples()) {
            assertFalse(unresolved.symbol().equals(symbol)
                            && unresolved.line() == line,
                    "the gap of " + symbol + " on line " + line + ": "
                            + model.unresolvedSamples());
        }
    }
}
