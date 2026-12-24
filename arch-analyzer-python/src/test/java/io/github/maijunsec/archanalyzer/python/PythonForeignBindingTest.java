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
import io.github.maijunsec.archanalyzer.core.model.UnresolvedReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * The names that stand for something outside the project.
 *
 * <p>A star import binds the names of the module it names, and the source
 * does not write them down. Every name the module binds stands for the
 * one the import binds, and a class of the project that carries the same
 * simple name is a different class.
 *
 * <p>An import of a module that the project does not hold binds a name
 * to that module, and not to a class of the project that carries the
 * same simple name.
 *
 * <p>The machinery of the enum creates a class and binds it in the module
 * that asks for it: "_IntFlag._convert_('Options', __name__, ...)" binds
 * the name "Options" to a class that the source does not write down.
 */
class PythonForeignBindingTest {

    private SystemModel model(String sample) {
        return new PythonFrontend().parse(ParseRequest.ofSources(
                List.of(Path.of("src", "test", "resources", sample))));
    }
    @Test
    @DisplayName("the name that the star import binds is not a class of the project")
    void theNameThatTheStarImportBindsIsNotAClassOfTheProject() {
        SystemModel model = model("r80starimport");

        assertNoGap(model, "unused_data", 7);
    }

    @Test
    @DisplayName("the sample of r80starimport holds no gap at all")
    void theSampleOfR80starimportHoldsNoGapAtAll() {
        SystemModel model = model("r80starimport");

        assertEquals(0, model.unresolvedReferences(),
                "unresolved: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the name that the import binds is not a class of the project")
    void theNameThatTheImportBindsIsNotAClassOfTheProject() {
        SystemModel model = model("r80foreignimport");

        assertNoGap(model, "time", 4);
    }

    @Test
    @DisplayName("the sample of r80foreignimport holds no gap at all")
    void theSampleOfR80foreignimportHoldsNoGapAtAll() {
        SystemModel model = model("r80foreignimport");

        assertEquals(0, model.unresolvedReferences(),
                "unresolved: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the name that the machinery of the enum binds is not a class of the project")
    void theNameThatTheMachineryOfTheEnumBindsIsNotAClassOfTheProject() {
        SystemModel model = model("r80runtimeenum");

        assertNoGap(model, "OP_NO_SSLv3", 10);
    }

    @Test
    @DisplayName("the sample of r80runtimeenum holds no gap at all")
    void theSampleOfR80runtimeenumHoldsNoGapAtAll() {
        SystemModel model = model("r80runtimeenum");

        assertEquals(0, model.unresolvedReferences(),
                "unresolved: " + model.unresolvedSamples());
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
