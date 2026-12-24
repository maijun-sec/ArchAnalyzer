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

package io.github.maijunsec.archanalyzer.typescript;

import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.ReferenceKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
/**
 * A JavaScript project holds no gap that the language does not have.
 *
 * <p>The accuracy of a report rests on the gaps the model reports: a gap
 * that the language does not have is a lie about the project. Three kinds
 * of them were reported by the frontend of JavaScript:
 *
 * <ul>
 * <li>the property that every object has - the constructor - read on a
 * type of the project; the language writes it, not the project;</li>
 * <li>a property that holds a function read as a value: the property is a
 * member of the class, and a member is not a field the model does not
 * hold;</li>
 * <li>a name that a binding pattern binds: it stands for a property of a
 * value, and the value may well be one that belongs to a library, so the
 * call of it is not a call of the project.</li>
 * </ul>
 */
class JavaScriptFalseGapTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "jgaps");

    private SystemModel model() {
        return new JavaScriptFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the project holds no gap that the language does not have")
    void theProjectHoldsNoGap() {
        SystemModel model = model();

        assertEquals(0, model.unresolvedReferences(),
                "the references that were not found: " + model.unresolvedSamples());
        assertEquals(1.0, model.resolutionRatio(), 1e-9);
    }

    @Test
    @DisplayName("the fields that were looked for are all found")
    void theFieldsThatWereLookedForAreAllFound() {
        SystemModel model = model();

        assertEquals(4, model.referenceCounts(ReferenceKind.FIELD).total(),
                "the fields that were looked for");
        assertEquals(4, model.referenceCounts(ReferenceKind.FIELD).resolved(),
                "the fields that were found");
    }

    @Test
    @DisplayName("a name that a binding pattern binds is not a call of the project")
    void theNameOfABindingPatternIsNotACallOfTheProject() {
        SystemModel model = model();

        assertEquals(0, model.referenceCounts(ReferenceKind.CALL).total(),
                "the calls that were looked for");
    }
}
