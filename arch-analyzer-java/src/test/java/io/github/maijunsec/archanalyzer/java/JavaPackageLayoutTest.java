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

package io.github.maijunsec.archanalyzer.java;

import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.ReferenceKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The symbol solver finds a type at the place its package says.
 *
 * <p>A build with more than one module keeps every module in its own
 * directory, so the directory of a file does not follow the package of the
 * file. The solver has to be given the root under which the package lives,
 * or it cannot name a type of the project, and every reference to that type
 * is counted as a gap of the model.
 */
class JavaPackageLayoutTest {

    private static final Path LAYOUT = Path.of("src", "test", "resources", "layout");

    private SystemModel model() {
        return new JavaParserFrontend().parse(ParseRequest.ofSources(List.of(LAYOUT)));
    }

    @Test
    @DisplayName("a type of a module whose directory does not follow the package is found")
    void findsTheTypeOfTheOtherModule() {
        if (!Files.isDirectory(LAYOUT)) {
            return;
        }
        SystemModel model = model();
        SystemModel.ReferenceCounts types = model.referenceCounts(ReferenceKind.TYPE);
        assertTrue(types.total() > 0, "the frontend looked for no type at all");
        assertEquals(types.total(), types.resolved(),
                "the type references that were found");
        assertEquals(0, types.unresolved(),
                "the type references that were not found");
    }

    @Test
    @DisplayName("the types of both modules are in the model")
    void holdsTheTypesOfBothModules() {
        if (!Files.isDirectory(LAYOUT)) {
            return;
        }
        SystemModel model = model();
        assertTrue(model.typeByFqn("com.example.app.User").isPresent(),
                "the user is not in the model");
        assertTrue(model.typeByFqn("com.example.data.Item").isPresent(),
                "the item is not in the model");
    }

    @Test
    @DisplayName("no reference of the project is left unresolved")
    void leavesNoReferenceUnresolved() {
        if (!Files.isDirectory(LAYOUT)) {
            return;
        }
        SystemModel model = model();
        assertEquals(0, model.unresolvedReferences(),
                "every reference of the project was found");
    }
}
