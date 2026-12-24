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
 * A member that a class leaves to the classes that derive from it is not a
 * gap in the model.
 *
 * <p>A mixin names what the class that uses it has to provide, and it calls
 * it on {@code self}, which is the class that uses the mixin and not the
 * mixin itself. The frontend looked for the name among the members of the
 * class that was written, failed, and reported a gap of the model -
 * although the project holds the member in the class that derives from it.
 */
class PythonMixinNameTest {

    private static final Path SUBTYPES = Path.of("src", "test", "resources", "subtypes");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SUBTYPES)));
    }

    @Test
    @DisplayName("the member the class leaves to the derived classes is not a gap")
    void theMemberTheClassLeavesToTheDerivedClassesIsNotAGap() {
        SystemModel model = model();

        // "self.acquire()" and "self.release()" are written in the mixin,
        // and the lock that derives from it is the one that holds them.
        assertEquals(0, model.referenceCounts(ReferenceKind.CALL).unresolved(),
                "unresolved: " + model.unresolvedSamples());
        assertEquals(2, model.referenceCounts(ReferenceKind.CALL).resolved());
    }
}
