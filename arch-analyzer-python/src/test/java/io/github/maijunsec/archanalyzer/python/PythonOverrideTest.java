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
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * An operation that a class replaces is not an ambiguity.
 *
 * <p>A class that declares an operation that its base declares as well
 * replaces it: the call goes to the operation of the class. The resolver
 * used to collect the candidates of the class and of its base into one
 * list and to give up when the list held two of them, so every call to a
 * replaced operation was dropped and counted as a gap. On a real project
 * that is a lot of calls.
 *
 * <p>The attributes that every object has are written by the language and
 * not by the project, so their absence from the model is not a gap in it
 * either.
 */
class PythonOverrideTest {

    private static final Path OVERRIDES = Path.of("src", "test", "resources", "overrides");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(OVERRIDES)));
    }

    private BehaviouralNode member(SystemModel model, String fqn) {
        return model.typeByFqn("data.App").orElseThrow().memberByFqn(fqn);
    }

    @Test
    @DisplayName("the call goes to the operation that replaces the one of the base")
    void theCallGoesToTheReplacement() {
        SystemModel model = model();

        // "item.close()" reaches the operation of Child, not the one of
        // Base that Child replaces.
        BehaviouralNode caller = member(model, "data.App.close_it(1)");
        assertEquals(Set.of("data.Child.close(0)"), caller.calledMethods());
    }

    @Test
    @DisplayName("an attribute that every object has is not a gap")
    void anAttributeThatEveryObjectHasIsNotAGap() {
        SystemModel model = model();

        // "self.__class__" is written by the language.
        BehaviouralNode reader = member(model, "data.App.name_of(0)");
        assertTrue(reader.accessesForeignData().isEmpty(),
                "the read found another type: " + reader.accessesForeignData());
        assertEquals(0, model.unresolvedReferences(),
                "unresolved: " + model.unresolvedSamples());
    }
}
