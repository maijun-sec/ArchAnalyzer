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
 * The classes that the source reaches through another class
 *
 * <p>A class may declare another class inside itself, and a class that
 * takes such a class as its base names it through the class that declares
 * it: "class Order(Holder.Inner)". The model held no class for the name,
 * and the base of the class was a gap of the model.
 *
 * <p>A class may be built at run time, and the class that comes out of it
 * holds the attributes of the classes it is put together with: the mixin
 * holds the attribute "executor_type", and the body of the class that is
 * put together with the mixin reads it. The model held the attribute of
 * the mixin, but the body of the class reached nothing, and the reading
 * was a gap of the model.
 */
class PythonIndirectClassTest {

    /** The sample: the classes that the source reaches through another one. */
    private static final Path SAMPLE = Path.of("src", "test", "resources",
            "indirect");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the classes the source reaches through another class are no gap")
    void theClassesTheSourceReachesThroughAnotherClassAreNoGap() {
        SystemModel model = model();

        // The class that another class declares is a class of the project,
        // and the attribute that the class that is put together at run time
        // holds is an attribute of the project: neither of them is a gap.
        assertEquals(List.of(),
                model.unresolvedSamples().stream()
                        .map(gap -> gap.kind() + ":" + gap.symbol())
                        .toList(),
                "gaps: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the references to those classes are counted")
    void theReferencesToThoseClassesAreCounted() {
        SystemModel model = model();

        // The references are real ones, and the model counts them as
        // resolved: the base of "Order" and the reading of the attribute
        // of the mixin.
        assertEquals(0, model.referenceCounts(ReferenceKind.INHERIT).unresolved(),
                "unresolved: " + model.unresolvedSamples());
        assertEquals(0, model.referenceCounts(ReferenceKind.CALL).unresolved(),
                "unresolved: " + model.unresolvedSamples());
        assertTrue(model.referenceCounts(ReferenceKind.INHERIT).total() >= 2,
                "the sample holds no reference to a base: "
                        + model.referenceCounts(ReferenceKind.INHERIT));
        assertTrue(model.referenceCounts(ReferenceKind.CALL).total() >= 1,
                "the sample holds no reference to a member: "
                        + model.referenceCounts(ReferenceKind.CALL));
        assertEquals(0, model.referenceCounts(ReferenceKind.FIELD).unresolved(),
                "unresolved: " + model.unresolvedSamples());
        assertTrue(model.referenceCounts(ReferenceKind.FIELD).total() >= 1,
                "the sample holds no reference to an attribute: "
                        + model.referenceCounts(ReferenceKind.FIELD));
    }
}
