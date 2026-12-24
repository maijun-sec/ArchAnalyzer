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
import io.github.maijunsec.archanalyzer.core.model.ReferenceKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * An annotation that names a type of another module names no type of the
 * project.
 *
 * <p>A module binds a name by an import, and the import says which module the
 * name comes from: "from typing import Any" binds the name of a type of the
 * standard library. The frontend looked for the name among the types of the
 * project, and a project that has a type of the same name - the module
 * "typing_extensions" of the standard library has one - was taken for the type
 * the annotation names.
 *
 * <p>The member that then reads the parameter was looked for in that type,
 * where it is not, and the read was counted as a gap of the model. The model
 * does not miss the member: the type of the standard library is not part of it.
 */
class PythonForeignAnnotationTest {

    private static final Path FOREIGN = Path.of("src", "test", "resources", "foreign");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(FOREIGN)));
    }

    @Test
    @DisplayName("the member of a type of the standard library is not a gap")
    void theMemberOfATypeOfTheStandardLibraryIsNotAGap() {
        SystemModel model = model();

        // "params.get(\"a\")" reads a member of the type "Any" of the
        // standard library: the model does not hold that type, and the
        // absence of the member is not a gap in it.
        assertEquals(0, model.referenceCounts(ReferenceKind.CALL).unresolved(),
                "unresolved: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the type of the project that carries the same name is held")
    void theTypeOfTheProjectThatCarriesTheSameNameIsHeld() {
        SystemModel model = model();

        // The class "Any" of the module of the project is a class of the
        // project: the model holds it, and only the annotation that names
        // the type of the standard library is left alone.
        assertTrue(model.typeByFqn("_root.Any").isPresent(),
                "the model holds the class of the project");
    }
}