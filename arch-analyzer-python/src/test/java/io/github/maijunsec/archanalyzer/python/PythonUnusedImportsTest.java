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

import io.github.maijunsec.archanalyzer.core.analysis.AnalysisResult;
import io.github.maijunsec.archanalyzer.core.analysis.Analyzer;
import io.github.maijunsec.archanalyzer.core.detection.FlawInstance;
import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The imports of a module that nothing in the module uses.
 *
 * <p>An import binds a name. The module uses it when the name is mentioned
 * somewhere outside the import statements, and the name of a module that is
 * only mentioned in a comment still counts as used.
 *
 * <p>The imports belong to the type that owns the file: the type whose name
 * is the name of the file, or the first one the file declares. A module that
 * declares no type has nowhere to keep them, and reports nothing.
 */
class PythonUnusedImportsTest {

    private static final Path IMPORTS = Path.of("src", "test", "resources", "imports");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(IMPORTS)));
    }

    @Test
    @DisplayName("the import that the module does not use is recorded on the type that owns the file")
    void recordsTheUnusedImport() {
        SystemModel model = model();

        // The module imports json and os, and it only mentions json.
        TypeNode owner = model.typeByFqn("_root.Report").orElseThrow();
        assertEquals(List.of("os"), owner.unusedImports());
    }

    @Test
    @DisplayName("the types that do not own the file carry no import")
    void theOtherTypesCarryNothing() {
        SystemModel model = model();

        // The second class of the file does not own the imports.
        TypeNode other = model.typeByFqn("_root.Summary").orElseThrow();
        assertTrue(other.unusedImports().isEmpty());
    }

    @Test
    @DisplayName("the imports that the module uses are not reported")
    void theUsedImportsAreNotReported() {
        SystemModel model = model();

        // The second module of the sample imports a future statement, a
        // module of the standard library that is only named in a comment, a
        // dotted name that binds its first segment, a name under another
        // name, a name of a from import, a wildcard and a local import of a
        // function. Every one of them is used, or is not the import of the
        // module, so none of them is reported.
        TypeNode owner = model.typeByFqn("_root.Edge").orElseThrow();
        assertTrue(owner.unusedImports().isEmpty(), owner.unusedImports().toString());
    }

    @Test
    @DisplayName("the rule of the unnecessary coupling fires on the type that carries the import")
    void theRuleFires() {
        PythonFrontend frontend = new PythonFrontend();
        SystemModel model = frontend.parse(ParseRequest.ofSources(List.of(IMPORTS)));
        AnalysisResult result = new Analyzer(frontend.defaultRules()).analyze(model);

        FlawInstance flaw = result.flaws().stream()
                .filter(candidate -> candidate.flawId().equals("UNNECESSARY_COUPLING"))
                .findFirst().orElseThrow(() -> new AssertionError(
                        "the unused import was not reported"));
        assertEquals("_root.Report", flaw.entityFqn());
    }
}
