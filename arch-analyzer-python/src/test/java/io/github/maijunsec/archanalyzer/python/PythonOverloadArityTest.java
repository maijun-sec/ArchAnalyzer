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
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Two classes that carry a method of the same name.
 *
 * <p>Python lets a class override a method of its base, and then two classes
 * carry a name. The call site is what tells them apart: a call that passes
 * one argument cannot be a call of a method that takes two. The call site
 * used to be dropped, because the facts of a call did not say how many
 * arguments it passes - so the call was a gap in the model and the measures
 * of the coupling (CBO, CALLERS, UNUSED_MEMBERS) were too small.
 */
class PythonOverloadArityTest {

    private static final Path OVERLOADS = Path.of("src", "test", "resources", "overloads");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(OVERLOADS)));
    }

    @Test
    @DisplayName("a call that passes one argument reaches the method that takes one")
    void oneArgumentReachesTheMethodOfOneArgument() {
        SystemModel model = model();

        // "target.read('a.txt')" passes one argument, so it is the call of
        // the override and not of the method of the base.
        BehaviouralNode caller = model.typeByFqn("data.App").orElseThrow()
                .memberByFqn("data.App.use(1)");
        assertEquals(Set.of("data.Derived.read(1)"), caller.calledMethods());
    }

    @Test
    @DisplayName("the call of an overridden method is not a gap any more")
    void theCallIsNotAGapAnyMore() {
        SystemModel model = model();
        assertEquals(0, model.unresolvedReferences(),
                "unresolved: " + model.unresolvedSamples());
    }
}
