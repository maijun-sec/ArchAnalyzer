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
import io.github.maijunsec.archanalyzer.core.model.ReferenceKind;
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import io.github.maijunsec.archanalyzer.core.model.Visibility;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The private field of a class.
 *
 * <p>A field that is written with a hash in front of its name belongs to
 * its class and to nothing else. It is the state of its class all the
 * same, and the class reads it and writes it as it reads any other field
 * of its own. A frontend that does not know the shape of a private field
 * loses the state of the class and reports a reference that it could not
 * find.
 */
class TypeScriptPrivateFieldTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "privatefields");

    private SystemModel model() {
        return new TypeScriptFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("a private field is an attribute of its class")
    void readsThePrivateFieldAsAnAttribute() {
        SystemModel model = model();
        TypeNode vault = model.typeByFqn("vaults.Vault").orElseThrow();
        assertEquals(List.of("#secret"),
                vault.fields().stream().map(StructuralNode::simpleName).toList());
        // A private field cannot be reached from outside of its class.
        assertEquals(Visibility.PRIVATE, vault.fields().get(0).visibility());
    }

    @Test
    @DisplayName("the reads and the writes of a private field are accesses of it")
    void drawsTheAccessesOfThePrivateField() {
        SystemModel model = model();

        // The write of the constructor, the read of the getter and the
        // write of the setter are three accesses of the same attribute.
        assertTrue(hasRelation(model, RelationKind.ACCESS,
                "vaults.Vault.constructor(1)", "vaults.Vault.#secret"));
        assertTrue(hasRelation(model, RelationKind.ACCESS,
                "vaults.Vault.reveal(0)", "vaults.Vault.#secret"));
        assertTrue(hasRelation(model, RelationKind.ACCESS,
                "vaults.Vault.change(1)", "vaults.Vault.#secret"));
    }

    @Test
    @DisplayName("a private field leaves no reference unresolved")
    void resolvesThePrivateField() {
        SystemModel model = model();

        // The three accesses of the field were found, and nothing was left
        // looking for a name that the model holds.
        assertEquals(3, model.referenceCounts(ReferenceKind.FIELD).total());
        assertEquals(3, model.referenceCounts(ReferenceKind.FIELD).resolved());
        assertEquals(0, model.unresolvedReferences());
        assertTrue(model.unresolvedSamples().isEmpty(),
                "unresolved: " + model.unresolvedSamples());
    }

    // ---- helpers -------------------------------------------------------------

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
