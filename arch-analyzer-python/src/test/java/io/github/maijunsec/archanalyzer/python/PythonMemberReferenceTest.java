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
 * A name that the class holds as a method is not a missing attribute.
 *
 * <p>Python does not tell an attribute from a method at the place of the
 * access: {@code self.callback} reads the bound method and hands it on, and
 * the source looks the same as a read of an attribute. The frontend used to
 * look for the name among the attributes of the class, fail, and report a
 * gap of the model - although the class holds the name all the same.
 *
 * <p>On a real project that is a lot of gaps: in the standard library of
 * Python, most of the attributes the frontend could not resolve were
 * methods of the class that the code hands on.
 */
class PythonMemberReferenceTest {

    private static final Path MEMBERS = Path.of("src", "test", "resources", "memberrefs");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(MEMBERS)));
    }

    @Test
    @DisplayName("the method the class hands on is not a gap in the model")
    void theMethodTheClassHandsOnIsNotAGap() {
        SystemModel model = model();

        // "self.finish" reads the bound method of the runner. The class
        // holds the name, so the reference is resolved.
        assertEquals(0, model.referenceCounts(ReferenceKind.FIELD).unresolved());
        assertEquals(0, model.referenceCounts(ReferenceKind.CALL).unresolved());
        assertEquals(0, model.unresolvedReferences(),
                "unresolved: " + model.unresolvedSamples());
    }
}
