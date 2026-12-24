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
 * The exception that a clause caught.
 *
 * <p>The name of an "except" clause holds the exception that was caught,
 * and the source says what it is: "except ValueError as error" binds the
 * name "error" to an exception of that type. The frontend looked the
 * name up and found nothing, and the type of the name was the type of
 * the value it was given afterwards.
 *
 * <p>The attributes that the language writes on an exception - the
 * traceback of it - belong to the language and not to the project, and
 * their absence from the model is not a gap in it.
 */
class PythonExceptionBindingTest {

    private SystemModel model(String sample) {
        return new PythonFrontend().parse(ParseRequest.ofSources(
                List.of(Path.of("src", "test", "resources", sample))));
    }
    @Test
    @DisplayName("the exception of the clause is the exception of the name")
    void theExceptionOfTheClauseIsTheExceptionOfTheName() {
        SystemModel model = model("r80exceptvar");

        assertNoGap(model, "__traceback__", 17);
    }

    @Test
    @DisplayName("the traceback of an exception belongs to the language")
    void theTracebackOfAnExceptionBelongsToTheLanguage() {
        SystemModel model = model("r80exceptvar");

        assertNoGap(model, "__traceback__", 27);
    }

    @Test
    @DisplayName("the sample of r80exceptvar holds no gap at all")
    void theSampleOfR80exceptvarHoldsNoGapAtAll() {
        SystemModel model = model("r80exceptvar");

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
