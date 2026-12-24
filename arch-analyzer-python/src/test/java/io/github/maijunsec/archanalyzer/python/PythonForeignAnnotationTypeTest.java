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
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.ReferenceKind;
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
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
 * An annotation that names a type of another module names no type of the
 * project.
 *
 * <p>A module binds a name by an import, and the import says which module the
 * name comes from: "from typing import Any" binds the name of a type of the
 * standard library. The frontend looked for the name among the types of the
 * project, and a project that has a type of the same name - the module
 * "typing_extensions" of the standard library has one - was taken for the type
 * the annotation names.
 *
 * <p>The type of the attribute that the constructor parameter holds was that
 * type, and the member that was read of it was looked for in it, where it is
 * not: the read was counted as a gap in the model, and the model does not
 * miss it. The signature of the member was written down as a name of the
 * project as well, and the model pointed at a class the code does not mean.
 */
class PythonForeignAnnotationTypeTest {

    /** The sample: a project that has a type of a name of the standard library. */
    private static final Path SAMPLE = Path.of("src", "test", "resources", "foreigntype");

    /** The sample: a project whose module is imported by the name it is installed under. */
    private static final Path INSTALLED = Path.of("src", "test", "resources", "installed", "shop");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    /** The member of the project with that qualified name. */
    private BehaviouralNode member(SystemModel model, String fqn) {
        for (PackageNode pkg : model.packages()) {
            for (BehaviouralNode member : pkg.members()) {
                if (member.fqn().equals(fqn)) {
                    return member;
                }
            }
        }
        for (TypeNode type : model.types()) {
            for (BehaviouralNode member : type.members()) {
                if (member.fqn().equals(fqn)) {
                    return member;
                }
            }
        }
        throw new AssertionError("the model holds no member " + fqn);
    }

    @Test
    @DisplayName("the member of a type of the standard library is not a gap")
    void theMemberOfATypeOfTheStandardLibraryIsNotAGap() {
        SystemModel model = model();

        // "self.config_holder.config_settings" reads a member of the type
        // that the standard library names "Any": the model does not hold
        // that type, and the absence of the member is not a gap in it.
        assertEquals(0, model.referenceCounts(ReferenceKind.FIELD).unresolved(),
                "unresolved: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the signature does not name the type of the project that carries the same name")
    void theSignatureDoesNotNameTheTypeOfTheProjectThatCarriesTheSameName() {
        SystemModel model = model();

        // The annotation names the type of the standard library, and the
        // model writes down the name as it was written: the class of the
        // project that carries the same name is not the type it names.
        assertEquals(List.of("Any"), member(model, "_root.Configured.__init__(1)")
                .parameterTypes(),
                "the parameter types of the constructor");
        assertEquals(List.of("Any"), member(model, "app::build(1)").parameterTypes(),
                "the parameter types of the function");
    }

    @Test
    @DisplayName("the model points at no type of the project that carries the same name")
    void theModelPointsAtNoTypeOfTheProjectThatCarriesTheSameName() {
        SystemModel model = model();

        // The model holds a relation to the type it believes the annotation
        // names, and that type is the one of the project that carries the
        // same name: the code means the type of the standard library.
        for (Relation relation : model.relations()) {
            assertFalse("_root.Any".equals(relation.target().fqn()),
                    "a relation to the type of the project: " + relation.kind()
                            + " " + relation.source().fqn() + " -> "
                            + relation.target().fqn());
        }
    }

    @Test
    @DisplayName("the type of the project that carries the same name is held")
    void theTypeOfTheProjectThatCarriesTheSameNameIsHeld() {
        SystemModel model = model();

        // The class of the project is a class of the project: the model holds
        // it, and only the annotation that names the type of the standard
        // library is left alone.
        assertTrue(model.typeByFqn("_root.Any").isPresent(),
                "the model holds the class of the project");
    }

    @Test
    @DisplayName("the type of a module of the project is not a type of another module")
    void theTypeOfAModuleOfTheProjectIsNotATypeOfAnotherModule() {
        SystemModel model = new PythonFrontend()
                .parse(ParseRequest.ofSources(List.of(INSTALLED)));

        // "from shop.models import Order" names the module "models" of the
        // project: the project is the package "shop", and the import names
        // it by the name it is installed under. The type is a type of the
        // project, and not a type of another module.
        assertEquals(List.of("_root.Order"),
                member(model, "app::total(1)").parameterTypes(),
                "the parameter types of the function");
        boolean read = false;
        for (Relation relation : model.relations()) {
            if (relation.kind() == RelationKind.ACCESS
                    && relation.source().fqn().equals("app::total(1)")
                    && relation.target().fqn().equals("_root.Order.total")) {
                read = true;
            }
        }
        assertTrue(read, "the read of the field of the order");
    }
}
