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
 * The call that is made on an element of a container.
 *
 * <p>A subscript reaches into the data that an object holds, and the member
 * of the element it reaches is not a member of the object: "self['menu'].
 * delete(0, 'end')" calls "delete" on the element that the key "menu" holds,
 * and the model holds no type for that element. The frontend looked the
 * member up in the class the subscript stands in, and counted the absence as
 * a gap of the model.
 */
class PythonSubscriptCallTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "r84subscript");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the call on an element of a container is no gap")
    void theCallOnAnElementOfAContainerIsNoGap() {
        SystemModel model = model();

        // "self['entries'].clear()" calls a member of the element that
        // the key "entries" holds, and the model holds no type for that
        // element.
        assertNoGap(model, "clear", 12);
    }

    @Test
    @DisplayName("the sample of r84subscript holds no gap at all")
    void theSampleOfR84subscriptHoldsNoGapAtAll() {
        SystemModel model = model();

        assertEquals(0, model.unresolvedReferences(),
                "unresolved: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the class that holds the data is held")
    void theClassThatHoldsTheDataIsHeld() {
        SystemModel model = model();

        // The menu holds the data that the subscript reaches into, and the
        // model holds the class.
        assertEquals(1, model.types().stream()
                        .filter(type -> "Menu".equals(type.simpleName()))
                        .count(),
                "the classes of the model: " + model.types().size());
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
