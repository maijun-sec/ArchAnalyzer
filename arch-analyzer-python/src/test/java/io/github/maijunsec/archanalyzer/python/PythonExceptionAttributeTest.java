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
 * The attributes that an exception of the language holds are not a gap in
 * the model.
 *
 * <p>{@code self.args} is the tuple of the arguments the exception was
 * raised with, and it comes from {@code BaseException} and not from the
 * project. A class that derives from an exception of the language holds it
 * all the same, and no class of a project has to declare it.
 */
class PythonExceptionAttributeTest {

    private static final Path EXCEPTATTRS = Path.of("src", "test", "resources", "exceptattrs");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(EXCEPTATTRS)));
    }

    @Test
    @DisplayName("the attribute of an exception is not a gap")
    void theAttributeOfAnExceptionIsNotAGap() {
        SystemModel model = model();

        // "self.args" belongs to "BaseException".
        assertEquals(0, model.referenceCounts(ReferenceKind.FIELD).unresolved(),
                "unresolved: " + model.unresolvedSamples());
        assertEquals(1, model.referenceCounts(ReferenceKind.FIELD).resolved());
    }
}
