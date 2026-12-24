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

package io.github.maijunsec.archanalyzer.typescript;

import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

/**
 * End to end test of the accesses to the global variables of a TypeScript
 * project.
 *
 * <p>The sample carries a variable of the file scope in every package. A
 * type of one package reads the variable of another one, and a type reads
 * the variable of its own package. The model has to say who reads which
 * global variable, and the criterion of the global data access has to fire
 * for the type that reaches into the other package.
 */
class TypeScriptGlobalAccessTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "globalsample");

    private SystemModel model() {
        return new TypeScriptFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the variables of the file scope are the globals of their package")
    void theGlobalsAreTheFieldsOfThePackages() {
        DialectGlobals.assertTheGlobalsArePackageFields(model());
    }

    @Test
    @DisplayName("the members that read a global are bound to it by an edge")
    void theEdgesAreDrawn() {
        DialectGlobals.assertTheEdgesAreDrawn(model());
    }

    @Test
    @DisplayName("the measures of the global data are computed from the edges")
    void theMeasuresAreComputed() {
        DialectGlobals.assertTheMeasuresAreComputed(model());
    }

    @Test
    @DisplayName("the accesses are counted as the references they are")
    void theReferencesAreCounted() {
        DialectGlobals.assertTheReferencesAreCounted(model());
    }

    @Test
    @DisplayName("the criterion of the global data access fires for the type that reads another package")
    void theRuleFires() {
        DialectGlobals.assertTheRuleFires(model(), new TypeScriptFrontend().defaultRules());
    }

    @Test
    @DisplayName("the edges of the globals survive the trip through the core")
    void theEdgesSurvive() {
        DialectGlobals.assertTheEdgesSurvive(model());
    }
}
