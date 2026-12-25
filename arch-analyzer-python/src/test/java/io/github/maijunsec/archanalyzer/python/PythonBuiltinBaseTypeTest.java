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
 * The base class that names a builtin type of the language
 *
 * <p>Python writes its builtins into the interpreter: there is no Python
 * source for {@code dict} or {@code frozenset}. The names of the builtins
 * that Python 3.15 added - "frozendict" and "sentinel" - are names of the
 * language, and a class may derive from them. The model knew the names
 * and not that they are types, and every base class of that kind was a gap
 * of the model.
 */
class PythonBuiltinBaseTypeTest {

    /** The sample: the base classes that name a builtin type. */
    private static final Path SAMPLE = Path.of("src", "test", "resources",
            "r77builtintype");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the base class that names a builtin type is no gap")
    void theBaseClassThatNamesABuiltinTypeIsNoGap() {
        SystemModel model = model();

        // "class Frozen(frozendict)" derives from a type of the language,
        // and the model holds no type for it: the base class is not a gap.
        assertEquals(0, model.referenceCounts(ReferenceKind.INHERIT).unresolved(),
                "unresolved: " + model.unresolvedSamples());
        assertEquals(List.of(),
                model.unresolvedSamples().stream()
                        .map(gap -> gap.kind() + ":" + gap.symbol())
                        .toList(),
                "gaps: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the class of the language is no base class of the model")
    void theClassOfTheLanguageIsNoBaseClassOfTheModel() {
        SystemModel model = model();

        // The base class is of the standard library and not of the project,
        // so the model holds no type for it and counts no reference.
        assertEquals(0, model.referenceCounts(ReferenceKind.INHERIT).total(),
                "the base classes of the model");
    }
}
