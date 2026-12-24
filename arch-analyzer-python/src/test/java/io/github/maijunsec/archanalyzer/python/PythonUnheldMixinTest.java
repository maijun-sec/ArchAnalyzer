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
 * The ancestor that the model does not hold.
 *
 * <p>A class may call a method of its ancestor: "super().init(...)" calls
 * the method of the base class. When the source names no base class at
 * all, the call reaches an ancestor that the model does not hold: the
 * class is a mixin that is put together with another class at run time,
 * and the members of that class are the ones the call reaches. Their
 * absence from the model is not a gap in it.
 */
class PythonUnheldMixinTest {

    private SystemModel model(String sample) {
        return new PythonFrontend().parse(ParseRequest.ofSources(
                List.of(Path.of("src", "test", "resources", sample))));
    }
    @Test
    @DisplayName("the attribute of the ancestor that the model does not hold")
    void theAttributeOfTheAncestorThatTheModelDoesNotHold() {
        SystemModel model = model("r80mixin");

        assertNoGap(model, "_parse_tree", 22);
    }

    @Test
    @DisplayName("the sample of r80mixin holds no gap at all")
    void theSampleOfR80mixinHoldsNoGapAtAll() {
        SystemModel model = model("r80mixin");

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
