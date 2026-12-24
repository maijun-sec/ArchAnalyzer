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
 * A star import hands the name on to the star imports of the module it names.
 *
 * <p>"from sqlite3.dbapi2 import *" binds every name of the module
 * "sqlite3.dbapi2", and that module binds them by a star import of its own.
 * The tool followed one link of the chain only, and the names that the
 * chain binds outside the project were calls of members that the model does
 * not hold.
 */
class PythonStarImportTest {

    /** The sample: the module that hands the name on. */
    private static final Path SAMPLE = Path.of("src", "test", "resources", "starimport");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the call on a name of a star import is not a call of the model")
    void theCallOnANameOfAStarImportIsNotACallOfTheModel() {
        SystemModel model = model();

        // The name comes from a module outside the project, and the call on
        // it is not a call of the model.
        assertEquals(0, model.referenceCounts(ReferenceKind.CALL).total(),
                "the calls on the name: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the model holds no gap for the name of the star import")
    void theModelHoldsNoGapForTheNameOfTheStarImport() {
        SystemModel model = model();

        assertEquals(0, model.unresolvedReferences(),
                "unresolved: " + model.unresolvedSamples());
    }
}
