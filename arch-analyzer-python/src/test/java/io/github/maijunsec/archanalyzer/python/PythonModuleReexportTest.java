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
import io.github.maijunsec.archanalyzer.core.model.ReferenceKind;
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The call of a name that a module of the project binds by an import was
 * counted as a gap in the model.
 *
 * <p>A module may bind a name by an import: "from .wait import
 * wait_for_read" binds the name "wait_for_read" to the function that the
 * module "wait" declares. The frontend looked the name up among the
 * members of the module alone, found none, and counted the call as a gap
 * in the model - and the model does not miss it: the model holds the
 * function of the module "wait".
 *
 * <p>An import of a module outside the project binds the name to something
 * the model holds no member of, and the call of that name is not a call of
 * the model at all.
 */
class PythonModuleReexportTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "reexport");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the call of a name that the module binds by an import is not a gap")
    void theCallOfANameThatTheModuleBindsByAnImportIsNotAGap() {
        SystemModel model = model();

        // The name "wait_for_read" is the function of the module "wait",
        // and the name "getcwd" is the function of the standard library.
        assertEquals(Set.of(),
                model.unresolvedSamples().stream()
                        .filter(sample -> sample.kind() == ReferenceKind.CALL)
                        .map(sample -> sample.symbol())
                        .collect(Collectors.toSet()));
    }

    @Test
    @DisplayName("the call of a name that the module binds by an import reaches the member")
    void theCallOfANameThatTheModuleBindsByAnImportReachesTheMember() {
        SystemModel model = model();

        // The call reaches the function of the module "wait", and not the
        // function of the standard library.
        boolean called = false;
        for (Relation relation : model.relations()) {
            if (relation.kind() == RelationKind.CALL
                    && relation.target().fqn().contains("wait_for_read")) {
                called = true;
            }
        }
        assertTrue(called, "the call of the function of the module: "
                + model.relations());
    }
}
