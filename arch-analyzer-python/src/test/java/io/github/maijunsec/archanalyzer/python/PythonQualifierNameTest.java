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
 */package io.github.maijunsec.archanalyzer.python;

import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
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
 * A qualified name was taken for a class of the project that carries the
 * same simple name.
 *
 * <p>The name in front of a class says which module the class comes from,
 * and the import that binds the name says which module that is. The name
 * of a module is not a module, though: "from shims import bridge" binds the
 * name "bridge", and the module that holds the name says what the name
 * stands for. The module "shims.bridge" binds the name "transport" to the
 * module "http.client" of the standard library, and
 * "bridge.transport.HTTPConnection" names the class of the standard
 * library.
 *
 * <p>The frontend took the path of the name for the path of a module, and
 * the class of the project that carries the same simple name was found
 * under it: the class "Delivery" was made to derive from the class
 * "shims.HTTPConnection", and the members the class inherits from the class
 * of the standard library were counted as gaps in the model.
 */
class PythonQualifierNameTest {

    /** The sample: the names that stand for something outside the project. */
    private static final Path SAMPLE = Path.of("src", "test", "resources", "qualifier");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the model points at no class of the project that carries the same name")
    void theModelPointsAtNoClassOfTheProjectThatCarriesTheSameName() {
        SystemModel model = model();

        // The code means the class of the standard library, and not the
        // class of the project that carries the same simple name.
        for (Relation relation : model.relations()) {
            assertFalse("shims.HTTPConnection".equals(relation.target().fqn()),
                    "a relation to the class of the project: " + relation.kind()
                            + " " + relation.source().fqn() + " -> "
                            + relation.target().fqn());
        }
    }

    @Test
    @DisplayName("the member the class inherits from a base outside the project is not a gap")
    void theMemberTheClassInheritsFromABaseOutsideTheProjectIsNotAGap() {
        SystemModel model = model();

        // "self.host" reads a member of the class of the standard library:
        // the model does not hold that class, and the absence of the
        // member is not a gap in it.
        assertEquals(0, model.referenceCounts(ReferenceKind.FIELD).unresolved(),
                "unresolved: " + model.unresolvedSamples());
        assertEquals(0, model.referenceCounts(ReferenceKind.CALL).unresolved(),
                "unresolved: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the class that names something outside the project has no base class")
    void theClassThatNamesSomethingOutsideTheProjectHasNoBaseClass() {
        SystemModel model = model();

        // The class "Delivery" is held, and the model holds no base class
        // for it: the class of the standard library is not part of the
        // model.
        TypeNode delivery = model.typeByFqn("app.Delivery").orElseThrow();
        assertTrue(delivery.superTypes().isEmpty(),
                "the base classes of the delivery: " + delivery.superTypes());
    }

    @Test
    @DisplayName("the base class of the project is still the one the name means")
    void theBaseClassOfTheProjectIsStillTheOneTheNameMeans() {
        SystemModel model = model();

        // "from shims.base import Base" names a class of the project, and
        // the class "Order" derives from it.
        TypeNode order = model.typeByFqn("app.Order").orElseThrow();
        assertEquals(List.of("shims.Base"),
                order.superTypes().stream().map(TypeNode::fqn).toList(),
                "the base classes of the order");
        assertEquals(1, model.relations().stream()
                .filter(relation -> relation.kind() == RelationKind.INHERIT)
                .filter(relation -> "app.Order".equals(relation.source().fqn()))
                .count(),
                "the relations that say what the order derives from");
    }
}
