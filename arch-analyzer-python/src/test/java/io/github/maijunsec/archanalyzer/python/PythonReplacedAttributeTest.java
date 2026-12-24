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
 * The attribute that the classes that derive from a class replace.
 *
 * <p>A class may hold a class as one of its attributes, and the classes that
 * derive from it may put a class of their own there: "BaseNetwork._constants
 * = BaseConstants" gives the class the class of the constants, and
 * "IPv4Network._constants = IPv4Constants" replaces it with another one.
 * The member the base class reads belongs to the class that replaces it, and
 * the model does not miss it.
 */
class PythonReplacedAttributeTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "r85replacedattr");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the member of the class that replaces the attribute is no gap")
    void theMemberOfTheClassThatReplacesTheAttributeIsNoGap() {
        SystemModel model = model();

        // "self._constants.private_networks_exceptions" reads a member of
        // the class that the derived class puts in the attribute.
        assertNoGap(model, "private_networks_exceptions", 22);
    }

    @Test
    @DisplayName("the sample of r85replacedattr holds no gap at all")
    void theSampleOfR85replacedattrHoldsNoGapAtAll() {
        SystemModel model = model();

        assertEquals(0, model.unresolvedReferences(),
                "unresolved: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the class that derives from the base class is held")
    void theClassThatDerivesFromTheBaseClassIsHeld() {
        SystemModel model = model();

        // The class that derives from the base class replaces the
        // attribute, and the model holds it.
        assertEquals(1, model.types().stream()
                        .filter(type -> "IPv4Network".equals(type.simpleName()))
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
