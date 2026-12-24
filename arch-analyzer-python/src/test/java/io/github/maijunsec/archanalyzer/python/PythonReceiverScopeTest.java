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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A name that says nothing does not stand for a type of the project.
 *
 * <p>The frontend looked the name of a receiver up among the types of the
 * project, and it took the first one it found: a call without a receiver
 * reached a method of a class, a name of a local variable of one module
 * became the alias of another module, and a qualified name reached the class
 * that carries the text behind its last dot. Every one of them is a wrong
 * link, and a wrong link is worse than no link.
 *
 * <p>The star import is the other side of the same coin: a module that
 * binds the names of another module by "from x import *" binds a name that
 * the model holds no member of, and the absence of that member is not a
 * gap in the model.
 */
class PythonReceiverScopeTest {

    /** The sample: a shop whose names say more than they mean. */
    private static final Path SAMPLE = Path.of("src", "test", "resources", "receiverscope");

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

    private boolean reachesType(SystemModel model, String source, String type) {
        for (Relation relation : model.relations()) {
            if (relation.source().fqn().equals(source)
                    && relation.target().fqn().startsWith(type)) {
                return true;
            }
        }
        return false;
    }

    @Test
    @DisplayName("a call without a receiver does not reach a method of a class")
    void theCallWithoutAReceiverReachesNoMethodOfAClass() {
        SystemModel model = model();

        // "list(values)" is a call of the builtin, and the class "Tools"
        // has a method of that name: the call must not reach it.
        assertFalse(hasRelation(model, RelationKind.CALL,
                        "app::run(1)", "shop.Tools.list(1)"),
                "the call of the builtin reached a method of a class");
    }

    @Test
    @DisplayName("the alias of another module is not taken for a name")
    void theAliasOfAnotherModuleIsNotTakenForAName() {
        SystemModel model = model();

        // "label" is the variable of the comprehension and not the alias
        // that another module of the package binds: the call "label.name()"
        // says nothing about a type, and it is not a gap in the model.
        assertEquals(0, model.referenceCounts(ReferenceKind.CALL).unresolved(),
                "unresolved: " + model.unresolvedSamples());
        assertFalse(hasRelation(model, RelationKind.CALL,
                        "shop.main::labels(1)", "shop.Tools.list(1)"),
                "the name of the comprehension reached the class of another module");
        assertFalse(reachesType(model, "shop.main::labels(1)", "shop.Tools"),
                "the name of the comprehension reached the class of another module");
    }

    @Test
    @DisplayName("a qualified name names the class of the module it names")
    void aQualifiedNameNamesTheClassOfTheModuleItNames() {
        SystemModel model = model();

        // "limits.end" names the class "end" of the module "limits", and
        // the read of "BOUND.value" reaches that class.
        assertTrue(hasRelation(model, RelationKind.ACCESS,
                        "shop.cut::cut(1)", "shop.end.value"),
                "the qualified name did not reach the class of its module: "
                        + relations(model));
        // "tools.marker" names no class: the module "tools" holds none of
        // that name, and the class "marker" of the module "limits" is a
        // different class.
        assertFalse(hasRelation(model, RelationKind.ACCESS,
                        "shop.cut::cut(1)", "shop.marker.value"),
                "the qualified name reached a class of another module");
    }

    @Test
    @DisplayName("the star import binds the names of the module it names")
    void theStarImportBindsTheNamesOfTheModuleItNames() {
        SystemModel model = model();

        // "shop.helper(values)" calls the function of the module
        // "shop.tools" that the star import of the package binds.
        assertTrue(hasRelation(model, RelationKind.CALL,
                        "app::run(1)", "shop.tools::helper(1)"),
                "the call did not reach the function of the star import: "
                        + relations(model));
    }

    @Test
    @DisplayName("the last import that binds a name is the one that holds it")
    void theLastImportThatBindsANameIsTheOneThatHoldsIt() {
        SystemModel model = model();

        // The module binds the name "Tool" twice, and the second import
        // holds it at run time: the class of the module "shop.two.tool" is
        // the one the annotation names.
        assertTrue(hasRelation(model, RelationKind.REFER,
                        "shop.choose::run(1)", "shop.two.Tool"),
                "the name did not reach the class of the last import: "
                        + relations(model));
        assertFalse(hasRelation(model, RelationKind.REFER,
                        "shop.choose::run(1)", "shop.one.Tool"),
                "the name reached the class of the first import");
    }

    @Test
    @DisplayName("the name that a foreign star import binds is no gap")
    void theNameThatAForeignStarImportBindsIsNoGap() {
        SystemModel model = model();

        // "shop.native_thing(values)" calls a name that the star import of
        // a module outside the project binds: the model holds no member
        // of it, and its absence from the model is not a gap in it.
        assertEquals(0, model.referenceCounts(ReferenceKind.CALL).unresolved(),
                "unresolved: " + model.unresolvedSamples());
        assertEquals(0, model.unresolvedReferences(),
                "unresolved: " + model.unresolvedSamples());
    }
}
