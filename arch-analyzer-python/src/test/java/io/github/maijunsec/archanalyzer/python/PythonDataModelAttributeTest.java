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
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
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
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The metadata that the data model of Python writes on the objects.
 *
 * <p>The interpreter writes the annotations, the type parameters and the
 * weak reference of a class, the code, the globals and the closure of a
 * function, and the code and the frame of a generator. The project does
 * not write them down, so the model holds no attribute for them and their
 * absence from the model is not a gap in it.
 */
class PythonDataModelAttributeTest {

    /** The sample: the objects that read the metadata of the language. */
    private static final Path SAMPLE = Path.of("src", "test", "resources",
            "datamodel");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the metadata of the language is no gap of the model")
    void theMetadataOfTheLanguageIsNoGapOfTheModel() {
        SystemModel model = model();

        // The model holds no attribute for the metadata the interpreter
        // writes, and the reading of it is not a gap of the model.
        assertEquals(List.of(), model.unresolvedSamples().stream()
                .filter(gap -> gap.kind() == ReferenceKind.FIELD)
                .map(gap -> gap.symbol())
                .toList());
    }

    @Test
    @DisplayName("the references to the metadata of the language are counted")
    void theReferencesToTheMetadataOfTheLanguageAreCounted() {
        SystemModel model = model();

        // The reference is a real one: the model counts it as resolved.
        assertEquals(0, model.referenceCounts(ReferenceKind.FIELD).unresolved(),
                "unresolved: " + model.unresolvedSamples());
        assertTrue(model.referenceCounts(ReferenceKind.FIELD).total() > 0,
                "the sample holds no reference to an attribute");
    }
}
