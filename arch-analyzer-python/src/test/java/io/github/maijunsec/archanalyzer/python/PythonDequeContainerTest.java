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
 * The deque of the standard library is a container of the language.
 *
 * <p>The tool knew the list and the dictionary of the standard library, and
 * not the deque: "deque[Event]" named the class "Event" of the project, and
 * the calls on the deque - "self.events.popleft()" - were calls of a member
 * that the class does not have.
 */
class PythonDequeContainerTest {

    /** The sample: the queue of the shop. */
    private static final Path SAMPLE = Path.of("src", "test", "resources", "dequecontainer");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the call on a container of the standard library is not a call of the model")
    void theCallOnAContainerOfTheStandardLibraryIsNotACallOfTheModel() {
        SystemModel model = model();

        // The deque is not a class of the project, and the calls on it are
        // not calls of the model.
        assertEquals(0, model.referenceCounts(ReferenceKind.CALL).total(),
                "the calls on the container: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the model holds no gap for the container")
    void theModelHoldsNoGapForTheContainer() {
        SystemModel model = model();

        assertEquals(0, model.unresolvedReferences(),
                "unresolved: " + model.unresolvedSamples());
    }
}
