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
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import io.github.maijunsec.archanalyzer.core.model.UnresolvedReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The base class that stands for a class of another module.
 *
 * <p>A module may bind a name to a class of itself: "Pen = Turtle" makes
 * "Pen" another name of the class "Turtle". A star import binds every name
 * of the module it names, and the base class of a class that derives from
 * the alias is the class behind the alias. The frontend looked among the
 * classes the module declares, did not find one there, and counted the
 * base class as a gap of the model.
 */
class PythonAliasedBaseTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "r82aliasbase");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the base class that stands for a class of another module is no gap")
    void theBaseClassThatStandsForAClassOfAnotherModuleIsNoGap() {
        SystemModel model = model();

        // "class CurvesTurtle(Pen)" derives from the class that the name
        // "Pen" stands for.
        assertNoGap(model, "Pen", 6);
    }

    @Test
    @DisplayName("the sample of r82aliasbase holds no gap at all")
    void theSampleOfR82aliasbaseHoldsNoGapAtAll() {
        SystemModel model = model();

        assertEquals(0, model.unresolvedReferences(),
                "unresolved: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the class that derives from the alias derives from the class behind it")
    void theClassThatDerivesFromTheAliasDerivesFromTheClassBehindIt() {
        SystemModel model = model();

        TypeNode turtle = typeNamed(model, "Turtle");
        TypeNode curves = typeNamed(model, "CurvesTurtle");
        assertTrue(curves.superTypes().stream()
                        .anyMatch(type -> type.fqn().equals(turtle.fqn())),
                "the base classes of the turtle: " + curves.superTypes());
    }

    /** The class of the model that carries the given simple name. */
    private static TypeNode typeNamed(SystemModel model, String simpleName) {
        for (TypeNode type : model.types()) {
            if (simpleName.equals(type.simpleName())) {
                return type;
            }
        }
        throw new AssertionError("the model holds no class " + simpleName);
    }

    /** Whether the model has a gap for the name on the line. */
    private static void assertNoGap(SystemModel model, String symbol, int line) {
        for (UnresolvedReference unresolved : model.unresolvedSamples()) {
            assertFalse(unresolved.symbol().equals(symbol)
                            && unresolved.line() == line,
                    "the gap of " + symbol + " on line " + line + ": "
                            + model.unresolvedSamples());
        }
    }
}
