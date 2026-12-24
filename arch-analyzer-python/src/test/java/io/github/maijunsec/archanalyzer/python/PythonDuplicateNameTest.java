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
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A name that several classes of the project share was pointed at one of
 * them at random.
 *
 * <p>Two modules may declare classes of the same name, as "Requirement" is
 * declared in two of them. The name alone does not tell them apart, and the
 * frontend may not pick one of them: the module that writes the name says
 * which class it means - the one it declares itself, or the one an import
 * binds the name to - and a name that says nothing points at no class at
 * all. A wrong edge is worse than no edge.
 */
class PythonDuplicateNameTest {

    /** The sample: two modules that declare a class of the same name. */
    private static final Path SAMPLE = Path.of("src", "test", "resources", "samename");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    /** Whether the model holds the relation between the two members. */
    private boolean hasRelation(SystemModel model, RelationKind kind, String from, String to) {
        for (Relation relation : model.relations()) {
            if (relation.kind() == kind
                    && relation.source().fqn().equals(from)
                    && relation.target().fqn().equals(to)) {
                return true;
            }
        }
        return false;
    }

    @Test
    @DisplayName("the import says which class a name means")
    void theImportSaysWhichClassANameMeans() {
        SystemModel model = model();

        // "app.py" imports "Requirement" from "second.models": the read of
        // "req.url" belongs to the class of that module, and the annotation
        // of the parameter says the same.
        assertTrue(hasRelation(model, RelationKind.ACCESS,
                        "data.app::read(1)", "data.second.Requirement.url"),
                "the read did not reach the class of the import");
        assertTrue(hasRelation(model, RelationKind.REFER,
                        "data.app::read(1)", "data.second.Requirement"),
                "the annotation did not reach the class of the import");
    }

    @Test
    @DisplayName("the qualified name says which class a name means")
    void theQualifiedNameSaysWhichClassANameMeans() {
        SystemModel model = model();

        // "third.Widget" names the class "Widget" of the module "third",
        // and not the class of the same name that the other module
        // declares.
        assertTrue(hasRelation(model, RelationKind.ACCESS,
                        "data.app::read_widget(1)", "data.Widget.size"),
                "the read did not reach the class of the qualified name");
        assertTrue(hasRelation(model, RelationKind.REFER,
                        "data.app::read_widget(1)", "data.Widget"),
                "the annotation did not reach the class of the qualified name");
    }

    @Test
    @DisplayName("the class that the name does not mean is not pointed at")
    void theClassThatTheNameDoesNotMeanIsNotPointedAt() {
        SystemModel model = model();

        // The classes of the other module are reached by nothing but their
        // own constructors: the code that means the class of the import
        // never points at the other ones.
        Set<String> reached = model.relations().stream()
                .filter(relation -> relation.target().fqn()
                        .startsWith("data.first.Requirement")
                        || relation.target().fqn().startsWith("data.first.Widget"))
                .map(relation -> relation.source().fqn())
                .collect(Collectors.toSet());
        assertEquals(Set.of("data.first.Requirement.__init__(1)",
                        "data.first.Widget.__init__(1)"), reached,
                "the edges: " + model.relations());
    }

    @Test
    @DisplayName("a name that says nothing about a class points at no class")
    void aNameThatSaysNothingAboutAClassPointsAtNoClass() {
        SystemModel model = model();

        // The read of "req.url" in "loose.py" reaches a class that nothing
        // binds: the model cannot say what it reaches, and its absence from
        // the model is not a gap in it.
        assertEquals(0, model.referenceCounts(ReferenceKind.FIELD).unresolved(),
                "unresolved: " + model.unresolvedSamples());
        // Six attributes are read or written: the two that the code reads
        // and the four the constructors write.
        assertEquals(6, model.referenceCounts(ReferenceKind.FIELD).total(),
                "the reads and the writes of an attribute");
    }
}
