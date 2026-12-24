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
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.ReferenceKind;
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A module may bind its globals under the names that a literal holds.
 *
 * <p>A module may bind its globals by name: "globals()[name] = value"
 * binds the global that stands for the name. The names are written down in
 * a literal that a loop of the module goes over, and the module holds a
 * global for every one of them. The frontend looked for the name among
 * the globals of the module and among the members it imports, and it held
 * no global of that name: the call of the global was a gap of the model.
 */
class PythonNamedGlobalTest {

    /** The sample: the module that binds its globals by name. */
    private static final Path SAMPLE = Path.of("src", "test", "resources", "dynglobals");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    /** The global variable of the model that has the given qualified name. */
    private StructuralNode global(SystemModel model, String fqn) {
        for (PackageNode pkg : model.packages()) {
            for (StructuralNode candidate : pkg.fields()) {
                if (candidate.fqn().equals(fqn)) {
                    return candidate;
                }
            }
        }
        throw new AssertionError("the model holds no global " + fqn);
    }

    @Test
    @DisplayName("the module holds the globals that it binds by name")
    void theModuleHoldsTheGlobalsThatItBindsByName() {
        SystemModel model = model();

        // The literal holds three names, and the loop binds a global under
        // every one of them.
        global(model, "shop.hashes::md5");
        global(model, "shop.hashes::sha1");
        global(model, "shop.hashes::sha256");
    }

    @Test
    @DisplayName("the call of the global that the module binds by name is held")
    void theCallOfTheGlobalThatTheModuleBindsByNameIsHeld() {
        SystemModel model = model();

        // "hashes.md5(data)" calls the global that the module binds under
        // the name of the algorithm, and the model holds it.
        assertEquals(0, model.unresolvedReferences(),
                "unresolved: " + model.unresolvedSamples());
        SystemModel.ReferenceCounts calls = model.referenceCounts(ReferenceKind.CALL);
        assertEquals(0, calls.unresolved(),
                "the calls that were not found: " + calls);
        assertTrue(calls.total() >= 1,
                "the call of the global was not counted: " + calls);
    }
}
