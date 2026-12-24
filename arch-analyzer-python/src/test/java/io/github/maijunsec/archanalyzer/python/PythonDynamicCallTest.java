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
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The call of a member that a class answers at run time was counted as a
 * gap in the model.
 *
 * <p>A class that defines "__getattr__" answers every name that is asked of
 * it: the members it holds at run time are not written down in the source,
 * and the model holds none of them. The read of such a name was not counted
 * as a gap, and the call of such a name was: the two are the same thing, and
 * the model misses neither.
 */
class PythonDynamicCallTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "dynattr");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the call of a name the class answers is not a gap")
    void theCallOfANameTheClassAnswersIsNotAGap() {
        SystemModel model = model();

        // "distribution.has_metadata(...)" reaches the provider that the
        // class holds, and the model holds no member of it.
        assertEquals(0, model.referenceCounts(ReferenceKind.CALL).unresolved(),
                "unresolved calls: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the call is counted and resolved all the same")
    void theCallIsCountedAndResolvedAllTheSame() {
        SystemModel model = model();

        // The call is a call of the model: it is counted and resolved, and
        // the model does not miss it.
        assertEquals(1, model.referenceCounts(ReferenceKind.CALL).total(),
                "the calls of the model: " + model.referenceCounts(ReferenceKind.CALL));
    }
}
