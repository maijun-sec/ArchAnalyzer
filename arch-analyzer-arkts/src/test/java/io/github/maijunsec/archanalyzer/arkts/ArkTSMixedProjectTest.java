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

package io.github.maijunsec.archanalyzer.arkts;

import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A project of ArkTS may hold TypeScript files next to the files of the
 * language.
 *
 * <p>The language of OpenHarmony is a branch of TypeScript, and a project
 * that mixes the two writes part of its code in ".ts". The frontend reads
 * those files as well, so a type that is written in one of them is a type of
 * the project: the numbers of the project count it, and the edges of the
 * model reach it.
 *
 * <p>A declaration file (".d.ts") states the shape of a type without writing
 * it, so it holds no code of the project and is not read.
 */
class ArkTSMixedProjectTest {

    private static final Path MIXED = Path.of("src", "test", "resources", "arkts-mixed");

    private SystemModel model() {
        return new ArkTSFrontend().parse(ParseRequest.ofSources(List.of(MIXED)));
    }

    @Test
    @DisplayName("a TypeScript file of a mixed project is read")
    void theTypeScriptFileIsRead() {
        SystemModel model = model();

        TypeNode pricing = model.typeByFqn("typescript.Pricing").orElseThrow(
                () -> new AssertionError("the TypeScript file of the project was not read"));
        assertEquals("Pricing", pricing.simpleName());
        assertEquals(1, pricing.fields().size(), "the attributes of Pricing");
        assertEquals(3, pricing.members().size(), "the members of Pricing");
    }

    @Test
    @DisplayName("the file of the language reaches the type of the TypeScript file")
    void theImportIsResolved() {
        SystemModel model = model();

        assertTrue(model.typeByFqn("arkts.Order").isPresent(),
                "the file of the language was not read");
        assertEquals("typescript.Pricing", typeOf(model, "arkts.Order", "pricing"),
                "the type of the attribute that holds the collaborator");
        assertTrue(hasRelation(model, RelationKind.REFER, "arkts.Order", "typescript.Pricing"),
                "the model does not couple the two types of the two languages");
    }

    @Test
    @DisplayName("a declaration file is not a source of the project")
    void theDeclarationFileIsNotRead() {
        SystemModel model = model();

        assertTrue(model.typeByFqn("typescript.Legacy").isEmpty(),
                "the declaration file was read as a source of the project");
    }

    @Test
    @DisplayName("the model of a mixed project holds no gap")
    void theModelIsComplete() {
        SystemModel model = model();

        assertEquals(0, model.unresolvedReferences());
        assertEquals(1.0, model.resolutionRatio(), 1e-9);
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
