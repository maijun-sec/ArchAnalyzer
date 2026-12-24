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
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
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
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A type of the default package is found under the root that holds it.
 *
 * <p>The solver looks for a type at the place its package says, and a file
 * of the default package declares no package: the directory that holds the
 * file is the root under which the type has to be looked for. A build whose
 * default package sits one directory below the root of the analysis - which
 * is the case of every sample that lives in a directory of its own - gives
 * the solver no root at all, and every reference to a type of the default
 * package is then counted as a gap of the model.
 */
class JavaDefaultPackageLayoutTest {

    private static final Path LAYOUT = Path.of("src", "test", "resources", "defaultlayout");

    private static SystemModel model;

    @BeforeAll
    static void analyzeTheSample() {
        if (!Files.isDirectory(LAYOUT)) {
            return;
        }
        model = new JavaParserFrontend().parse(ParseRequest.ofSources(List.of(LAYOUT)));
    }

    @Test
    @DisplayName("the types of the default package are part of the model")
    void keepsTheTypesOfTheDefaultPackage() {
        assertNotNull(model, "the sample of the default package was not analyzed");
        assertEquals(2, model.types().size(),
                "types of the default package: " + model.types().size());
    }

    @Test
    @DisplayName("no type reference of the default package is left unresolved")
    void leavesNoTypeReferenceUnresolved() {
        assertNotNull(model, "the sample of the default package was not analyzed");
        SystemModel.ReferenceCounts types = model.referenceCounts(ReferenceKind.TYPE);
        assertTrue(types.total() > 0, "the frontend looked for no type at all");
        assertEquals(types.total(), types.resolved(),
                "the type references that were found");
        assertEquals(0, types.unresolved(),
                "the type references that were not found");
    }

    @Test
    @DisplayName("no reference of the default package is left unresolved")
    void leavesNoReferenceUnresolved() {
        assertNotNull(model, "the sample of the default package was not analyzed");
        assertEquals(0, model.unresolvedReferences(),
                "every reference of the project was found");
    }
}
