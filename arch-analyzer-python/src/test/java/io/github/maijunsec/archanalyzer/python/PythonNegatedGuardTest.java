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
 * The attribute that a guard of the opposite sense creates
 *
 * <p>A guard of the builtin hasattr may say that the object does not have
 * the attribute: "if not hasattr(settings, 'blink_off_time')". The body of
 * such a guard is the place where the attribute comes into being, and the
 * write in it gives the attribute to the class of the object. The model
 * holds the class, so it has to hold the attribute as well.
 */
class PythonNegatedGuardTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "r86negated");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the attribute that the guard of the opposite sense creates is no gap")
    void theAttributeThatTheGuardOfTheOppositeSenseCreatesIsNoGap() {
        SystemModel model = model();

        // "settings.blink_off_time" reads the attribute that the body of
        // the guard gave to the object.
        assertNoGap(model, "blink_off_time", 21);
    }

    @Test
    @DisplayName("the sample of r86negated holds no gap at all")
    void theSampleOfR86negatedHoldsNoGapAtAll() {
        SystemModel model = model();

        assertEquals(0, model.unresolvedReferences(),
                "unresolved: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the class that the guard gives the attribute to holds it")
    void theClassThatTheGuardGivesTheAttributeToHoldsIt() {
        SystemModel model = model();

        // The write in the body of the guard gives the attribute to the
        // class of the object, and the model holds it.
        assertEquals(1, model.types().stream()
                        .filter(type -> "Settings".equals(type.simpleName()))
                        .flatMap(type -> type.fields().stream())
                        .filter(field -> "blink_off_time".equals(field.simpleName()))
                        .count(),
                "the fields of the classes of the model");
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
