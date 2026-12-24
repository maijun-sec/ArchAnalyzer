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
 * A base class is the class the name of the base class stands for.
 *
 * <p>The frontend looked for the class of a base class among the classes
 * of the project, and it took the first one it found: a base class that a
 * star import binds was a class of the project that carries the same
 * name, a base class that was written with the module in front of it was
 * a class of the project that carries the same simple name, and a base
 * class that a module outside the project holds was a class the model was
 * missing. A class of a mixin was a class of the project that carries the
 * same name as well.
 *
 * <p>The slots of a class are the other side of the coin: a class that
 * names its attributes in its slots holds them all the same, and the
 * model has to hold them too.
 */
class PythonBaseScopeTest {

    /** The sample: the base classes of a project and the names they carry. */
    private static final Path SAMPLE = Path.of("src", "test", "resources", "basescope");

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
    @DisplayName("the slots of a class are the attributes it holds")
    void theSlotsOfAClassAreTheAttributesItHolds() {
        SystemModel model = model();

        // "Point" names its attributes in its slots, and the read of
        // "self.x" reaches the attribute that the slots declare.
        assertTrue(hasRelation(model, RelationKind.ACCESS,
                        "_root.Point.total(0)", "_root.Point.x"),
                "the slot did not become an attribute of the class: "
                        + relations(model));
        assertTrue(hasRelation(model, RelationKind.ACCESS,
                        "_root.Point.total(0)", "_root.Point.y"),
                "the slot did not become an attribute of the class: "
                        + relations(model));
    }

    @Test
    @DisplayName("a base class that a star import binds is no gap")
    void aBaseClassThatAStarImportBindsIsNoGap() {
        SystemModel model = model();

        // "Holder" derives from "AST", and the name "AST" is bound by the
        // star import of a module outside the project: the model holds no
        // class of it, and its absence is not a gap in the model.
        assertEquals(0, model.referenceCounts(ReferenceKind.INHERIT).unresolved(),
                "unresolved: " + model.unresolvedSamples());
        assertEquals(0, model.unresolvedReferences(),
                "unresolved: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("a base class written with its module names the class of that module")
    void aBaseClassWrittenWithItsModuleNamesTheClassOfThatModule() {
        SystemModel model = model();

        // "host.Thing" names the class "Thing" of the module "host", and
        // the module hands the class on from the module "models".
        assertTrue(hasRelation(model, RelationKind.INHERIT,
                        "_root.Local", "_root.Thing"),
                "the qualified name did not reach the class it names: "
                        + relations(model));
    }

    @Test
    @DisplayName("a base class of a module outside the project is no gap")
    void aBaseClassOfAModuleOutsideTheProjectIsNoGap() {
        SystemModel model = model();

        // "host.Base" names the class "Base" that the module "host"
        // hands on from the module "native", and that module hands it on
        // from a module outside the project: the model holds no class of
        // it, and its absence is not a gap in the model.
        assertEquals(0, model.referenceCounts(ReferenceKind.INHERIT).unresolved(),
                "unresolved: " + model.unresolvedSamples());
        assertFalse(hasRelation(model, RelationKind.INHERIT,
                        "_root.Foreign", "_root.Base"),
                "the base class reached a class of the project");
    }

    @Test
    @DisplayName("a member a mixin leaves to the class that uses it is no gap")
    void aMemberAMixinLeavesToTheClassThatUsesItIsNoGap() {
        SystemModel model = model();

        // "Root.read" reads "self.version", and the attribute is the one
        // of the mixin that the class that uses the mixin names as well.
        assertEquals(0, model.referenceCounts(ReferenceKind.FIELD).unresolved(),
                "unresolved: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("an exception of the language is no gap")
    void anExceptionOfTheLanguageIsNoGap() {
        SystemModel model = model();

        // "BadMonth" derives from "IndexError", and the exception is one
        // of the language: the model holds no class of it, and its
        // absence is not a gap in the model.
        assertEquals(0, model.referenceCounts(ReferenceKind.INHERIT).unresolved(),
                "unresolved: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("a qualified name that names an alias names the class behind it")
    void aQualifiedNameThatNamesAnAliasNamesTheClassBehindIt() {
        SystemModel model = model();

        // "future._PyFuture" names the class "Future" that the module
        // "future" binds the name to.
        assertTrue(hasRelation(model, RelationKind.INHERIT,
                        "_root.Task", "_root.Future"),
                "the qualified name did not reach the class behind the "
                        + "alias: " + relations(model));
    }

    @Test
    @DisplayName("a name that a module binds to several classes names no class")
    void aNameThatAModuleBindsToSeveralClassesNamesNoClass() {
        SystemModel model = model();

        // The module "ambiguous" binds the name "Choice" to two classes,
        // and the name says nothing about a class then: the frontend may
        // not pick one of them at random.
        assertFalse(reachesType(model, "ambiguoususe::pick(1)",
                        "_root.First"),
                "the name reached the first of the two classes: "
                        + relations(model));
        assertFalse(reachesType(model, "ambiguoususe::pick(1)",
                        "_root.Second"),
                "the name reached the second of the two classes: "
                        + relations(model));
        assertEquals(0, model.unresolvedReferences(),
                "unresolved: " + model.unresolvedSamples());
    }
}
