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
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The type of an attribute that a name of the same simple name shadows
 *
 * <p>Two modules may declare classes of the same name, and the name of the
 * package does not tell them apart: the name of the module does. A module
 * that imports a name says which of them it means, and the type of an
 * attribute that the module writes is the class that the import binds the
 * name to.
 *
 * <p>The type was looked up by the simple name alone, and a name that more
 * than one class of the project carries was given one of them at random: the
 * attribute was held to be of the class of another module, and the members
 * of the class that the import names were gaps of the model.
 */
class PythonAmbiguousAttributeTypeTest {

    /** The sample: two classes of the same name, and the test that writes one. */
    private static final Path SAMPLE = Path.of("src", "test", "resources",
            "r79ambattr");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    private boolean hasRelation(SystemModel model, RelationKind kind,
                                String source, String target) {
        for (var relation : model.relations()) {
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

    /** The type of an attribute of a class. */
    private String typeOf(SystemModel model, String owner, String field) {
        return model.typeByFqn(owner).orElseThrow().fields().stream()
                .filter(node -> node.simpleName().equals(field))
                .map(node -> node.typeFqn())
                .findFirst()
                .orElse(null);
    }

    @Test
    @DisplayName("the type of the attribute is the class that the import binds")
    void theTypeOfTheAttributeIsTheClassThatTheImportBinds() {
        SystemModel model = model();

        // "from pkg.undo import UndoDelegator" binds the name to the class
        // of the module "pkg.undo", and the attribute that the test writes
        // holds an object of that class - and not of the class of the same
        // name that another module of the package declares.
        assertEquals("pkg.undo.UndoDelegator",
                typeOf(model, "pkg.UndoDelegatorTest", "delegator"),
                "the type of the attribute");
        assertEquals("pkg.undo.UndoDelegator",
                typeOf(model, "pkgidle.UndoDelegatorTest", "delegator"),
                "the type of the attribute");
    }

    @Test
    @DisplayName("the call on the attribute reaches the member of the class")
    void theCallOnTheAttributeReachesTheMemberOfTheClass() {
        SystemModel model = model();

        // "self.delegator.resetcache()" calls the member that the class of
        // the import holds: the class of the module "pkg.undo" inherits it
        // from the class "pkg.Delegator".
        assertTrue(hasRelation(model, RelationKind.CALL,
                        "pkg.UndoDelegatorTest.tearDown(0)",
                        "pkg.Delegator.resetcache(0)"),
                "the call of the member: " + relations(model));
        assertTrue(hasRelation(model, RelationKind.CALL,
                        "pkgidle.UndoDelegatorTest.tearDown(0)",
                        "pkg.Delegator.resetcache(0)"),
                "the call of the member: " + relations(model));
        assertTrue(hasRelation(model, RelationKind.CALL,
                        "pkg.UndoDelegatorTest.test_event(0)",
                        "pkg.undo.UndoDelegator.undo_event(1)"),
                "the call of the member: " + relations(model));
    }

    @Test
    @DisplayName("the sample holds no gap at all")
    void theSampleHoldsNoGapAtAll() {
        SystemModel model = model();

        assertEquals(0, model.unresolvedReferences(),
                "unresolved: " + model.unresolvedSamples());
    }
}
