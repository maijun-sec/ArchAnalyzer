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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The embedding of a structure.
 *
 * <p>Go promotes the members of an embedded type into the method set of the
 * outer type: a call that is made on the outer type reaches the method of
 * the embedded one. The embedded type stays an attribute of the outer type,
 * because that is what the embedding means for the measures of the
 * inheritance, and the fields of the embedded type are not counted twice.
 */
class GoEmbeddingTest {

    private static final Path IDIOMS = Path.of("src", "test", "resources", "idioms");

    private SystemModel model() {
        return new GoFrontend().parse(ParseRequest.ofSources(List.of(IDIOMS)));
    }

    @Test
    @DisplayName("a promoted method resolves to the method of the embedded type")
    void aPromotedMethodResolves() {
        SystemModel model = model();
        assertTrue(hasRelation(model, RelationKind.CALL,
                        "idioms.Doubler.Doubled(0)", "idioms.Counter.Add(1)"),
                "the promoted call is missing");
    }

    @Test
    @DisplayName("a promoted call is not reported as unresolved")
    void aPromotedCallIsNotUnresolved() {
        SystemModel model = model();
        assertEquals(0, model.unresolvedReferences(),
                "unresolved: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("a promoted field resolves to the field of the embedded type")
    void aPromotedFieldResolves() {
        SystemModel model = model();
        assertTrue(hasRelation(model, RelationKind.ACCESS,
                        "idioms.Doubler.Total(0)", "idioms.Counter.total"),
                "the promoted read is missing");
    }

    @Test
    @DisplayName("the fields of the embedded type are not counted twice")
    void theFieldsAreNotCountedTwice() {
        SystemModel model = model();
        assertFalse(hasRelation(model, RelationKind.ACCESS,
                        "idioms.Doubler.Total(0)", "idioms.Doubler.Counter"),
                "the embedded attribute was read instead of the field it holds");
        TypeNode doubler = model.typeByFqn("idioms.Doubler").orElseThrow();
        assertEquals(List.of("Counter", "factor"),
                doubler.fields().stream().map(StructuralNode::simpleName).sorted().toList(),
                "the outer type declares the embedded type and its own field");
    }

    @Test
    @DisplayName("the embedding stays an attribute and not an inheritance edge")
    void theEmbeddingStaysAnAttribute() {
        SystemModel model = model();
        TypeNode doubler = model.typeByFqn("idioms.Doubler").orElseThrow();
        for (TypeNode superType : doubler.superTypes()) {
            assertFalse("idioms.Counter".equals(superType.fqn()),
                    "the embedding of a structure is not an inheritance edge");
        }
        // The type declares the members it declares: the promoted ones are
        // not members of it.
        assertEquals(List.of("Doubled", "Total"),
                doubler.members().stream().map(member -> member.simpleName()).sorted().toList());
    }

    /** Whether the model holds an edge of a kind between two entities. */
    private static boolean hasRelation(SystemModel model,
                                       RelationKind kind,
                                       String source,
                                       String target) {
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
