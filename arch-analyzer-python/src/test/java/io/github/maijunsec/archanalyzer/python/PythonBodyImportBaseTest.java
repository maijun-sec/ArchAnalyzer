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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The base class that an import in the body of a member binds
 *
 * <p>A body may import a name: "from typing import Protocol" inside the
 * body of a member binds the name "Protocol" to the class "Protocol" of
 * the module "typing". A class that the body declares may take that
 * class as its base: "class P(Protocol): ...". The module the class
 * lives in binds no name of its own, and the base class was a gap of the
 * model.
 */
class PythonBodyImportBaseTest {

    /** The sample: the classes that a body declares. */
    private static final Path SAMPLE = Path.of("src", "test", "resources",
            "r78bodyimport");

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

    @Test
    @DisplayName("the base class that an import in the body binds is no gap")
    void theBaseClassThatAnImportInTheBodyBindsIsNoGap() {
        SystemModel model = model();

        // "class Derived(Base)" derives from the class that the import of
        // the body binds, and the model holds that class: the base class
        // is not a gap.
        assertEquals(0, model.referenceCounts(ReferenceKind.INHERIT).unresolved(),
                "unresolved: " + model.unresolvedSamples());
        assertEquals(List.of(),
                model.unresolvedSamples().stream()
                        .map(gap -> gap.kind() + ":" + gap.symbol())
                        .toList(),
                "gaps: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the members of the base class reach the class of the body")
    void theMembersOfTheBaseClassReachTheClassOfTheBody() {
        SystemModel model = model();

        // "self.greet()" reads the member that the base class declares,
        // and the read reaches it.
        assertTrue(hasRelation(model, RelationKind.CALL,
                        "use.build.Derived.go(0)", "_root.Base.greet(0)"),
                "the call of the member: " + relations(model));
        assertTrue(hasRelation(model, RelationKind.INHERIT,
                        "use.build.Derived", "_root.Base"),
                "the base class: " + relations(model));
    }

    @Test
    @DisplayName("the base class that the body binds under another name is no gap")
    void theBaseClassThatTheBodyBindsUnderAnotherNameIsNoGap() {
        SystemModel model = model();

        // "from base import Base as Renamed" binds the name "Renamed" to
        // the class "Base", and the class that the body declares takes
        // that class as its base.
        assertTrue(hasRelation(model, RelationKind.INHERIT,
                        "use.build_renamed.Derived", "_root.Base"),
                "the base class: " + relations(model));

        // "class Derived(Gen[Item])" names the generic class with its type
        // arguments, and the name of the class is the one that the import
        // binds.
        assertTrue(hasRelation(model, RelationKind.INHERIT,
                        "use.build_generic.Derived", "_root.Gen"),
                "the base class: " + relations(model));
    }
}
