/*
 * Copyright (c) 2026 maijun
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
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
import io.github.maijunsec.archanalyzer.core.model.ReferenceKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * A call of "__new__" builds an object of the class.
 *
 * <p>Python has two constructors: "__new__" builds the object and
 * "__init__" initializes it. The model holds the constructor of a class
 * under the name "__init__", and the frontend looked for the member
 * "__new__" among the members of the class: it is not there, so the call
 * was counted as a gap of the model.
 *
 * <p>The model does not miss that call: the class is in the model, and the
 * call builds an object of it.
 */
class PythonConstructorCallTest {

    private static final Path NEW = Path.of("src", "test", "resources", "newcall");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(NEW)));
    }

    @Test
    @DisplayName("the call of the constructor of the language is not a gap")
    void theCallOfTheConstructorOfTheLanguageIsNotAGap() {
        SystemModel model = model();

        // "Thing.__new__(Thing)" builds an object of the class of the
        // project: the model holds the class and its constructor.
        assertEquals(0, model.referenceCounts(ReferenceKind.CALL).unresolved(),
                "unresolved: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the call of the constructor reaches the constructor of the class")
    void theCallOfTheConstructorReachesTheConstructorOfTheClass() {
        SystemModel model = model();

        // The model holds the constructor under the name "__init__", and
        // the call reaches it.
        TypeNode thing = model.typeByFqn("_root.Thing").orElseThrow();
        BehaviouralNode clone = thing.members().stream()
                .filter(member -> "clone".equals(member.simpleName()))
                .findFirst().orElseThrow();
        assertEquals(Set.of("_root.Thing.__init__(1)"), clone.calledMethods());
    }
}