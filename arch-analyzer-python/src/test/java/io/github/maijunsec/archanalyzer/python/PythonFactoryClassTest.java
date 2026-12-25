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
 * The classes that a factory builds at run time
 *
 * <p>A factory may build a class at run time and give it attributes:
 * "setattr(cls, name, value)" does that. The names of the attributes are
 * the names of the keyword arguments that reach the factory, and the call
 * sites of the factory say what they are. The body of a class that the
 * factory builds a class from reads those attributes: the mixin calls
 * "self.__import__()", and the class that is built from it holds the
 * attribute "__import__" at run time. The model held no attribute for the
 * name, and the call was a gap of the model.
 */
class PythonFactoryClassTest {

    /** The sample: the classes that a factory builds at run time. */
    private static final Path SAMPLE = Path.of("src", "test", "resources",
            "factory");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the attributes a factory gives are no gap")
    void theAttributesAFactoryGivesAreNoGap() {
        SystemModel model = model();

        // The class that the factory builds holds the attribute that the
        // keyword arguments name, and the body of the class that it is
        // built from reaches the attribute: the call is not a gap.
        assertEquals(List.of(),
                model.unresolvedSamples().stream()
                        .map(gap -> gap.kind() + ":" + gap.symbol())
                        .toList(),
                "gaps: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the calls to those attributes are counted")
    void theCallsToThoseAttributesAreCounted() {
        SystemModel model = model();

        // The call is a real one, and the model counts it as resolved: the
        // body of the class calls the attribute that the factory gives.
        assertEquals(0, model.referenceCounts(ReferenceKind.CALL).unresolved(),
                "unresolved: " + model.unresolvedSamples());
        assertTrue(model.referenceCounts(ReferenceKind.CALL).total() >= 1,
                "the sample holds no reference to a member: "
                        + model.referenceCounts(ReferenceKind.CALL));
    }
}
