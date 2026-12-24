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

package io.github.maijunsec.archanalyzer.go;

import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeKind;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The export mark of the types of Go.
 *
 * <p>Go writes a type that the other packages may use with a capital letter,
 * and one that they may not use with a small one. The rule is the same one
 * that gives the visibility of a member, and the model has to carry it for
 * the type as well: a criterion that looks at the exported types cannot tell
 * a Go project without it.
 *
 * <p>The sample holds the three kinds of type that Go writes: a structure,
 * a named type of an integer and a type with a small letter.
 */
class GoExportTest {

    /** The sample: a type with a capital letter and one with a small one. */
    private static final Path SAMPLE = Path.of("src", "test", "resources", "exports");

    /** The model of the sample. */
    private static final SystemModel MODEL =
            new GoFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));

    @Test
    @DisplayName("a type with a capital letter is exported and one with a small letter is not")
    void theCapitalLetterIsTheExportMark() {
        TypeNode exported = typeNamed("Exported");
        assertTrue(exported.isExported(), "the type with a capital letter is exported");

        TypeNode hidden = typeNamed("hidden");
        assertFalse(hidden.isExported(), "the type with a small letter is not exported");
    }

    @Test
    @DisplayName("a structure is a structure and a named type is an ordinary type")
    void theStructuresAreStructures() {
        TypeNode exported = typeNamed("Exported");
        assertEquals(TypeKind.STRUCT, exported.kind(), "the kind of a structure");

        TypeNode named = typeNamed("named");
        assertEquals(TypeKind.CLASS, named.kind(),
                "a named type of an integer is an ordinary type of the model");
    }

    /** The type of the sample that carries a given name. */
    private static TypeNode typeNamed(String simpleName) {
        for (TypeNode type : MODEL.types()) {
            if (type.simpleName().equals(simpleName)) {
                return type;
            }
        }
        throw new AssertionError("the sample holds no type named " + simpleName);
    }
}
