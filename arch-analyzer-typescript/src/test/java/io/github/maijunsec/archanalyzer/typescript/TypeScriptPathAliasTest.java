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
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A project of TypeScript may name its imports with an alias.
 *
 * <p>The configuration of the project - the "tsconfig.json" - maps a name
 * onto a directory of the project, and the compiler resolves an import that
 * carries such a name. The frontend has to resolve it as well: an import
 * that names an alias is the import of a file of the project, so the type
 * it names is a type of the project, the call it reaches is a call of the
 * project, and the coupling between them is real.
 *
 * <p>Without the configuration the same import names nothing, and the model
 * of the project holds a type without a type and a call that lands nowhere.
 */
class TypeScriptPathAliasTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "tsconfig-paths");

    private SystemModel model() {
        return new TypeScriptFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("an import that names an alias is the import of a file of the project")
    void theAliasIsResolved() {
        SystemModel model = model();

        assertTrue(model.typeByFqn("src.Model").isPresent(),
                "the file the alias points at was not read");
        assertTrue(hasRelation(model, RelationKind.REFER, "src.Service", "src.Model"),
                "the model does not couple the two types of the two files");
    }

    @Test
    @DisplayName("the type of an attribute is the type of the aliased file")
    void theAttributeIsTyped() {
        SystemModel model = model();

        assertEquals("src.Model", typeOf(model, "src.Service", "model"),
                "the type of the attribute that holds the collaborator");
    }

    @Test
    @DisplayName("the call of a method of an aliased file lands on it")
    void theCallIsDrawn() {
        SystemModel model = model();

        assertTrue(hasRelation(model, RelationKind.CALL, "src.Service.label(0)", "src.Model.label(0)"),
                "the call does not reach the method of the aliased file");
    }

    @Test
    @DisplayName("the model of a project with aliases holds no gap")
    void theModelIsComplete() {
        SystemModel model = model();

        assertEquals(0, model.unresolvedReferences());
        assertEquals(1.0, model.resolutionRatio(), 1e-9);
        assertTrue(model.typeByFqn("src.Service").orElseThrow().unusedImports().isEmpty(),
                "the import of the alias is reported as unused");
    }

    // ---- helpers -------------------------------------------------------------

    private static String typeOf(SystemModel model, String owner, String attribute) {
        return model.typeByFqn(owner).orElseThrow().fields().stream()
                .filter(field -> field.simpleName().equals(attribute))
                .findFirst().orElseThrow().typeFqn();
    }

    private static boolean hasRelation(SystemModel model, RelationKind kind,
                                       String source, String target) {
        for (Relation relation : model.relations()) {
            if (relation.kind() == kind
                    && relation.source().fqn().equals(source)
                    && relation.target().fqn().equals(target)) {
                return true;
            }
        }
        return false;
    }
}
