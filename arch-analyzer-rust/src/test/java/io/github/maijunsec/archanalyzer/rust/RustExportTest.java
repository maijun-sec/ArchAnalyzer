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

package io.github.maijunsec.archanalyzer.rust;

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
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The export mark of the types of Rust and the imports that nothing uses.
 *
 * <p>Rust writes a type that the other crates may use with the {@code pub}
 * keyword. A {@code pub(crate)} is visible to the crate it belongs to and to
 * nobody else, and a declaration that says nothing is visible to its module
 * alone.
 *
 * <p>The {@code use} declaration is the import of Rust. The names it binds
 * that nothing of the file mentions are the imports that nothing uses, and
 * the compiler warns about them.
 */
class RustExportTest {

    /** The sample: the types of the three visibilities and two unused imports. */
    private static final Path SAMPLE =
            Path.of("src", "test", "resources", "rust", "exports");

    /** The model of the sample. */
    private static final SystemModel MODEL =
            new RustFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));

    @Test
    @DisplayName("only the type that is written with pub is exported")
    void onlyThePublicTypeIsExported() {
        assertTrue(typeNamed("Exported").isExported(), "the public type is exported");
        assertFalse(typeNamed("Hidden").isExported(), "the private type is not exported");
        assertFalse(typeNamed("CrateOnly").isExported(),
                "the type of the crate alone is not exported");
    }

    @Test
    @DisplayName("an enumeration and a promise are exported as well")
    void theEnumerationsAndThePromisesAreExported() {
        TypeNode color = typeNamed("Color");
        assertEquals(TypeKind.ENUM, color.kind(), "the kind of the enumeration");
        assertTrue(color.isExported(), "the enumeration is exported");

        TypeNode shape = typeNamed("Shape");
        assertEquals(TypeKind.INTERFACE, shape.kind(), "the kind of the promise");
        assertTrue(shape.isExported(), "the promise is exported");
    }

    @Test
    @DisplayName("the use declarations that nothing uses are recorded")
    void theUseDeclarationsThatNothingUsesAreRecorded() {
        TypeNode exported = typeNamed("Exported");
        assertEquals(List.of("HashMap", "fmt"), exported.unusedImports(),
                "the imports that nothing uses");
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
