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
import io.github.maijunsec.archanalyzer.core.model.ReferenceKind;
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeKind;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A type alias is a type of the project.
 *
 * <p>Rust gives a second name to a type that already exists: a declaration
 * of the form <code>type Count = i32;</code> declares a name of the project,
 * and the code that writes the name writes a type of the project. The model
 * holds the name, and the type it stands for.
 */
class RustTypeAliasTest {

    /** The sample program. */
    private static final Path SAMPLE = Path.of("src", "test", "resources", "rust", "alias");

    @Test
    void theAliasIsATypeOfTheModel() {
        SystemModel model = model();
        assertTrue(model.typeByFqn("alias.Count").isPresent(),
                "the alias is not in the model");
        assertEquals(TypeKind.ALIAS, model.typeByFqn("alias.Count").orElseThrow().kind());
        assertTrue(model.typeByFqn("alias.Alias").isPresent(),
                "the alias of the project type is not in the model");
        assertEquals(TypeKind.ALIAS, model.typeByFqn("alias.Alias").orElseThrow().kind());
    }

    @Test
    void theAliasNamesTheTypeItWasWrittenFor() {
        SystemModel model = model();
        assertTrue(hasRelation(model, RelationKind.REFER, "alias.Alias", "alias.Pair"),
                "the alias does not refer to the type it names");
    }

    @Test
    void theNameOfTheAliasReachesTheAlias() {
        SystemModel model = model();
        List<String> edges = new ArrayList<>();
        for (Relation edge : model.relations()) {
            if (edge.kind() == RelationKind.REFER) {
                edges.add(edge.source().fqn() + " -> " + edge.target().fqn());
            }
        }
        edges.sort(String::compareTo);
        assertEquals(List.of(
                "alias.Alias -> alias.Pair",
                "alias.Pair -> alias.Count",
                "alias.Pair.sum(0) -> alias.Count",
                "alias.sum(1) -> alias.Alias",
                "alias.sum(1) -> alias.Count",
                "alias.total(1) -> alias.Alias",
                "alias.total(1) -> alias.Count"),
                edges, "the types the names of the aliases reach");
        assertEquals(0, model.referenceCounts(ReferenceKind.TYPE).unresolved(),
                "the name of an alias is not a gap: "
                + model.referenceCounts(ReferenceKind.TYPE));
    }

    @Test
    void aValueOfTheAliasIsAValueOfTheTypeItStandsFor() {
        SystemModel model = model();
        assertTrue(hasRelation(model, RelationKind.CALL, "alias.sum(1)", "alias.Pair.sum(0)"),
                "the call on a value of the alias reaches no member");
    }

    /** The model of the sample. */
    private static SystemModel model() {
        return new RustFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    /** Whether the model holds an edge of a kind between two entities. */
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
