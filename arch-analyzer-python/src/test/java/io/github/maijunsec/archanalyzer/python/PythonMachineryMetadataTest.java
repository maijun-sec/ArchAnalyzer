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
import io.github.maijunsec.archanalyzer.core.model.UnresolvedReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The metadata that the machinery of the standard library writes on a class
 *
 * <p>The decorator of the data classes writes the fields of the class and
 * the parameters of it on it, and it writes the names of the fields that
 * the pattern matching of the language uses on it. The factory of the
 * typed dictionaries writes the keys that are required and the keys that
 * are optional on it, and the marker of typing writes its marker on the
 * class it decorates. The project writes none of them down, so the model
 * held no attribute for them, and every read of one of them was a gap of
 * the model.
 *
 * <p>A class that derives from a class of that kind holds the metadata of
 * it all the same: the lookup of an attribute walks the classes that the
 * class derives from. The base class may be written with the type
 * arguments of the generic type, and the class it names is the one the
 * metadata comes from.
 */
class PythonMachineryMetadataTest {

    /** The sample: the classes that read the metadata of the machinery. */
    private static final Path SAMPLE = Path.of("src", "test", "resources",
            "machinery");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the metadata the machinery writes is no gap of the model")
    void theMetadataTheMachineryWritesIsNoGapOfTheModel() {
        SystemModel model = model();

        // The machinery writes the metadata on the class at run time, and
        // the source writes it down nowhere: the reading of it is no gap
        // of the model. The one that is left is the metadata that the
        // machinery was told not to write.
        assertEquals(List.of("__match_args__"),
                model.unresolvedSamples().stream()
                        .filter(gap -> gap.kind() == ReferenceKind.FIELD)
                        .map(UnresolvedReference::symbol)
                        .toList());
    }

    @Test
    @DisplayName("the references to the metadata are counted")
    void theReferencesToTheMetadataAreCounted() {
        SystemModel model = model();

        // The reference is a real one: the model counts it as resolved.
        assertEquals(1, model.referenceCounts(ReferenceKind.FIELD).unresolved(),
                "unresolved: " + model.unresolvedSamples());
        assertTrue(model.referenceCounts(ReferenceKind.FIELD).total() >= 10,
                "the sample holds no reference to an attribute: "
                        + model.referenceCounts(ReferenceKind.FIELD));
    }
}
