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
 * A call on an attribute that holds a callable is not a gap in the model.
 *
 * <p>Python does not tell a method from an attribute that holds one:
 * {@code self.on_done()} calls whatever the attribute holds, and the source
 * looks the same as a call of a method. The frontend used to look for the
 * name among the methods of the class, fail, and report a gap of the model
 * - although the class holds the attribute all the same.
 *
 * <p>It is one of the commonest shapes of Python: a callback, a handler, a
 * hook. On the standard library of Python it was one gap in six.
 */
class PythonCallbackNameTest {

    private static final Path CALLABLES = Path.of("src", "test", "resources", "callables");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(CALLABLES)));
    }

    @Test
    @DisplayName("the call on an attribute that holds a callable is not a gap")
    void theCallOnAnAttributeThatHoldsACallableIsNotAGap() {
        SystemModel model = model();

        // "self.on_done()" calls the attribute the runner holds. The class
        // holds it, so the reference is resolved.
        assertEquals(0, model.referenceCounts(ReferenceKind.CALL).unresolved(),
                "unresolved: " + model.unresolvedSamples());
        assertEquals(1, model.referenceCounts(ReferenceKind.CALL).resolved());
    }
}
