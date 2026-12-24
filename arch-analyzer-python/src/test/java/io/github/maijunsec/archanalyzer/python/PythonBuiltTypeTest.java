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
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The call that builds no object of the project
 *
 * <p>A call builds an object of a class, and a call of a function builds
 * none: {@code label = maker("hello")} calls the function {@code maker} of
 * the module {@code text}. The project may hold a class of another package
 * that carries the same name, and that class is a different one: the call
 * does not build it, and the attribute that the call fills holds no type.
 */
class PythonBuiltTypeTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "r89built");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the call of a function gives the attribute no type")
    void theCallOfAFunctionGivesTheAttributeNoType() {
        SystemModel model = model();

        // The call builds no object of the class "maker" of the package
        // "other": the attribute holds no type.
        String type = model.typeByFqn("note.User").orElseThrow()
                .fields().stream()
                .filter(field -> field.simpleName().equals("label"))
                .findFirst()
                .map(field -> field.typeFqn())
                .orElse(null);
        assertNull(type, "the type of the attribute that holds the text");
    }

    @Test
    @DisplayName("the call of a function reaches no class of the project")
    void theCallOfAFunctionReachesNoClassOfTheProject() {
        SystemModel model = model();

        // The model holds no edge from the user to the class that carries the
        // name of the function.
        String collides = model.types().stream()
                .filter(type -> type.simpleName().equals("maker"))
                .map(type -> type.fqn())
                .findFirst()
                .orElseThrow();
        assertTrue(relations(model).stream().noneMatch(edge -> edge.endsWith(collides)),
                "the edges of the model: " + relations(model));
    }

    @Test
    @DisplayName("the sample holds no gap at all")
    void theSampleHoldsNoGapAtAll() {
        SystemModel model = model();

        assertEquals(0, model.unresolvedReferences(),
                "unresolved: " + model.unresolvedSamples());
    }

    /** The edges of the model. */
    private static List<String> relations(SystemModel model) {
        return model.relations().stream()
                .map(relation -> relation.kind() + " "
                        + relation.source().fqn() + " -> "
                        + relation.target().fqn())
                .toList();
    }
}
