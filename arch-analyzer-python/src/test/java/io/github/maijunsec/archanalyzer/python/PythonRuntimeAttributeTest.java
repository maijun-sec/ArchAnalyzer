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
 * The attributes that the source creates at run time.
 *
 * <p>A guard of the builtin hasattr that says the opposite - "not
 * hasattr(order, 'total')" - is often the way an attribute comes into
 * being: the body of the guard writes it, and the code that follows the
 * guard finds it there. The model holds no field for such an attribute,
 * and its absence from the model is not a gap in it.
 *
 * <p>A decorator may give the object attributes whose names the source
 * does not write down: "setattr(self, name, value)" writes an attribute
 * whose name is computed. The class that the decorator decorates holds
 * them at run time, and the model holds no field for them.
 */
class PythonRuntimeAttributeTest {

    private SystemModel model(String sample) {
        return new PythonFrontend().parse(ParseRequest.ofSources(
                List.of(Path.of("src", "test", "resources", sample))));
    }
    @Test
    @DisplayName("the attribute that the guard creates is there after the guard")
    void theAttributeThatTheGuardCreatesIsThereAfterTheGuard() {
        SystemModel model = model("r80guard");

        assertNoGap(model, "indent", 26);
    }

    @Test
    @DisplayName("the attribute that the guard creates is there in the branch that follows")
    void theAttributeThatTheGuardCreatesIsThereInTheBranchThatFollows() {
        SystemModel model = model("r80guard");

        assertNoGap(model, "indent", 28);
    }

    @Test
    @DisplayName("the sample of r80guard holds no gap at all")
    void theSampleOfR80guardHoldsNoGapAtAll() {
        SystemModel model = model("r80guard");

        assertEquals(0, model.unresolvedReferences(),
                "unresolved: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the attribute that the decorator creates is not a gap")
    void theAttributeThatTheDecoratorCreatesIsNotAGap() {
        SystemModel model = model("r80decorator");

        assertNoGap(model, "_saved___init__", 12);
    }

    @Test
    @DisplayName("the sample of r80decorator holds no gap at all")
    void theSampleOfR80decoratorHoldsNoGapAtAll() {
        SystemModel model = model("r80decorator");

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
