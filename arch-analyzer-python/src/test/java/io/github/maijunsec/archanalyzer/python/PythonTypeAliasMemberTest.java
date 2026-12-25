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
 * The type alias that a class body declares is an attribute of the class
 *
 * <p>A body may declare a type alias: "type Alias = dict" binds the name
 * "Alias" to a type of the language. A class body is such a body, and the
 * alias it declares is an attribute of the class: the class holds the name
 * "Alias", and a body that reads "Holder.Alias" reads an attribute of the
 * class.
 *
 * <p>The extractor did not know the statement, so the class held no such
 * attribute and every read of one was a gap of the model.
 *
 */
class PythonTypeAliasMemberTest {

    /** The sample: the type aliases that the class bodies declare. */
    private static final Path SAMPLE = Path.of("src", "test", "resources",
            "r81typealias");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    private boolean hasRelation(SystemModel model, RelationKind kind,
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

    private List<String> relations(SystemModel model) {
        return model.relations().stream()
                .map(relation -> relation.kind() + " " + relation.source().fqn()
                        + " -> " + relation.target().fqn())
                .toList();
    }

    private List<String> gaps(SystemModel model) {
        return model.unresolvedSamples().stream()
                .map(gap -> gap.kind() + ":" + gap.symbol())
                .toList();
    }

    @Test
    @DisplayName("the class that declares a type alias holds it")
    void theClassThatDeclaresATypeAliasHoldsIt() {
        SystemModel model = model();

        // The class "Holder" declares the alias "Alias", and the model
        // holds the attribute of it.
        TypeNode holder = model.typeByFqn("pkg.Holder")
                .orElseThrow(() -> new AssertionError(
                        "the model holds no class of the sample"));
        assertTrue(holder.fields().stream()
                        .anyMatch(field -> field.simpleName().equals("Alias")),
                "the attributes of the class: " + holder.fields());
        assertTrue(hasRelation(model, RelationKind.ACCESS,
                        "pkg.Holder.alias(0)", "pkg.Holder.Alias"),
                "the read of the alias: " + relations(model));
        assertEquals(List.of(), gaps(model), "gaps: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the class that a body declares holds the alias that its body declares")
    void theClassThatABodyDeclaresHoldsTheAliasThatItsBodyDeclares() {
        SystemModel model = model();

        // The class "Parent" that the body of "build" declares holds the
        // alias that its own body declares.
        TypeNode parent = model.typeByFqn("pkg.holder.Holder.build.Parent")
                .orElseThrow(() -> new AssertionError(
                        "the model holds no class of the body"));
        assertTrue(parent.fields().stream()
                        .anyMatch(field -> field.simpleName().equals("TA1")),
                "the attributes of the class: " + parent.fields());
        assertTrue(hasRelation(model, RelationKind.ACCESS,
                        "pkg.Holder.build(0)", "pkg.holder.Holder.build.Parent.TA1"),
                "the read of the alias: " + relations(model));
    }
}
