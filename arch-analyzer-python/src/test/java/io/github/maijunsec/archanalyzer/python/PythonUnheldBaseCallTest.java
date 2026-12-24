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
 * A class that has an ancestor the model does not hold holds the member of
 * that ancestor.
 *
 * <p>The class "RawIOBase" of the module "io" derives from the type
 * "_io._RawIOBase" of the standard library, and the members it does not
 * declare are the members of that ancestor. The rule that says so was
 * applied to the calls that a body makes on its own class, and not to the
 * calls that it makes on the class of another module: the call
 * "io.RawIOBase.close(self)" was a call of a member that the model does
 * not hold.
 */
class PythonUnheldBaseCallTest {

    /** The sample: the socket of the shop. */
    private static final Path SAMPLE = Path.of("src", "test", "resources", "streambase");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the call on a class with an ancestor outside the project is not a call of the model")
    void theCallOnAClassWithAnAncestorOutsideTheProjectIsNotACallOfTheModel() {
        SystemModel model = model();

        // The member may be the one of the ancestor, and the model does not
        // miss it.
        assertEquals(0, model.referenceCounts(ReferenceKind.CALL).total(),
                "the calls on the class: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the model holds no gap for the class with the ancestor")
    void theModelHoldsNoGapForTheClassWithTheAncestor() {
        SystemModel model = model();

        assertEquals(0, model.unresolvedReferences(),
                "unresolved: " + model.unresolvedSamples());
    }
}
