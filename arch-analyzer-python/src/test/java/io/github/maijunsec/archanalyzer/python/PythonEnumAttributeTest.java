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
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * An enum of the standard library holds the attributes of an enum.
 *
 * <p>The machinery of the "enum" module gives every enum the name and the
 * value of its members, and it gives the class the maps that hold them.
 * The source does not write those names down, so the model held no field
 * for them, and every read of one of them was a gap of the model.
 *
 * <p>A class is an enum when it derives from one of the bases of that
 * module, as "class Status(IntEnum)" does, or when a decorator builds it
 * as one, as "@simple(IntEnum)" does.
 */
class PythonEnumAttributeTest {

    /** The sample: the enum of the shop. */
    private static final Path SAMPLE = Path.of("src", "test", "resources", "enumattrs");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the sample holds no gap at all")
    void theSampleHoldsNoGapAtAll() {
        SystemModel model = model();

        assertEquals(0, model.unresolvedReferences(),
                "unresolved: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the read of the attributes of an enum is counted")
    void theReadOfTheAttributesOfAnEnumIsCounted() {
        SystemModel model = model();

        // "self.name" and "self.value" are the attributes that the
        // machinery of the enum gives, and the references to them are
        // counted as found.
        SystemModel.ReferenceCounts fields = model.referenceCounts(ReferenceKind.FIELD);
        assertEquals(0, fields.unresolved(),
                "the attribute references that were not found: " + fields);
        assertTrue(fields.total() >= 2,
                "the reads of the attributes of the enum were not counted: " + fields);
    }
}
