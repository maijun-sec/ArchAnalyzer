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

/**
 * The name that an import binds to a module outside the project.
 *
 * <p>An import binds a name to a module, and the module may be one that the
 * project does not hold: "import native" binds the name "native" to a module
 * of the language or of a third party package. The project may hold a class
 * that carries the same simple name, and the name is not that class. The
 * frontend looked among the classes of the project first, took the class, and
 * counted the call made on the module as a gap of the model.
 *
 * <p>A star import binds every name of the module it names, but it binds only
 * the names that no other import binds: the import of the name itself says
 * what the name stands for.
 */
class PythonForeignModuleNameTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "r82foreignname");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the call on a module outside the project is no gap")
    void theCallOnAModuleOutsideTheProjectIsNoGap() {
        SystemModel model = model();

        // "native.sleep(1)" calls a function of a module that the project
        // does not hold, and the project holds a class that carries the
        // same simple name.
        assertNoGap(model, "sleep", 12);
    }

    @Test
    @DisplayName("the sample of r82foreignname holds no gap at all")
    void theSampleOfR82foreignnameHoldsNoGapAtAll() {
        SystemModel model = model();

        assertEquals(0, model.unresolvedReferences(),
                "unresolved: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the class of the project that carries the same name is held")
    void theClassOfTheProjectThatCarriesTheSameNameIsHeld() {
        SystemModel model = model();

        // The class "native" of the module "dates" is a class of the
        // project, and the model holds it: the name of the module that the
        // project does not hold is not the name of that class.
        typeNamed(model, "native");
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
