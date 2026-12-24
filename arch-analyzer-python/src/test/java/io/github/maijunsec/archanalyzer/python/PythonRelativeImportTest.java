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
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * A relative import that names a module the project does not hold was
 * taken for an import of the project.
 *
 * <p>A relative import names a module of the package the file lives in,
 * and the package is a part of the project - but the package may hold a
 * module that is no source: a compiled extension of it. "from ._ext
 * import Font" names the class of the extension "data._ext", and the
 * project holds no member of it.
 *
 * <p>The frontend took the relative import for an import of the project,
 * and the name it binds for the class of the project that carries the
 * same simple name: the class "Font" of another module of the package.
 * The attribute that the annotation declares was given that type, and the
 * members it was read for were looked up in it - and their absence was
 * counted as a gap in the model, and the model does not miss them: it
 * holds no member of the extension.
 */
class PythonRelativeImportTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "relimport");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the name a relative import binds to a module the project does not hold names no class")
    void theNameARelativeImportBindsToAModuleTheProjectDoesNotHoldNamesNoClass() {
        SystemModel model = model();

        // The attribute "font" holds an object of the extension, and the
        // model holds no type for it: the class of the project that
        // carries the same simple name is a different class.
        TypeNode holder = model.typeByFqn("data.Holder").orElseThrow();
        StructuralNode font = holder.fields().stream()
                .filter(field -> "font".equals(field.simpleName()))
                .findFirst()
                .orElseThrow();
        assertNull(font.typeFqn(), "the type of the attribute");
    }

    @Test
    @DisplayName("the member of the object of the extension is not a gap")
    void theMemberOfTheObjectOfTheExtensionIsNotAGap() {
        SystemModel model = model();

        // "self.font.family" reads a member of the extension: the model
        // does not hold the extension, so it does not miss the member.
        assertEquals(0, model.referenceCounts(ReferenceKind.FIELD).unresolved(),
                "unresolved: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the model points at no class of the project that carries the same name")
    void theModelPointsAtNoClassOfTheProjectThatCarriesTheSameName() {
        SystemModel model = model();

        // The code means the class of the extension, and not the class of
        // the project that carries the same simple name.
        for (Relation relation : model.relations()) {
            assertFalse("data.Font".equals(relation.target().fqn()),
                    "a relation to the class of the project: " + relation.kind()
                            + " " + relation.source().fqn() + " -> "
                            + relation.target().fqn());
        }
    }

    @Test
    @DisplayName("the relative import of a module of the project still names its class")
    void theRelativeImportOfAModuleOfTheProjectStillNamesItsClass() {
        SystemModel model = model();

        // "from .base import Base" names a module the project holds, and
        // the class "Kept" derives from the class that module declares.
        TypeNode kept = model.typeByFqn("data.Kept").orElseThrow();
        assertEquals(List.of("data.Base"),
                kept.superTypes().stream().map(TypeNode::fqn).toList(),
                "the base classes of the kept class");
    }
}
