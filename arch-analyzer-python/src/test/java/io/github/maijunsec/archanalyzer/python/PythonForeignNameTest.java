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
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A name that the module binds to something outside the project was taken for
 * a class of the project that carries the same simple name.
 *
 * <p>An import binds a name to a module, and the module it names says whether
 * it is part of the project: {@code from io import BytesIO} binds the name to
 * a class of the standard library. The frontend took the only class of the
 * project that carried the same simple name, and the object was then an
 * object of that class: the members of the class of the standard library were
 * looked for in the class of the project, and their absence was counted as a
 * gap in the model.
 *
 * <p>A type variable is the same kind of name: {@code RT = TypeVar("RT")}
 * binds the name to a type variable, and not to the class that builds it.
 */
class PythonForeignNameTest {

    /** The sample: the names that the standard library binds. */
    private static final Path SAMPLE = Path.of("src", "test", "resources", "foreignname");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    /** The member of the model that has the given qualified name. */
    private BehaviouralNode member(SystemModel model, String fqn) {
        for (PackageNode pkg : model.packages()) {
            for (BehaviouralNode candidate : pkg.members()) {
                if (candidate.fqn().equals(fqn)) {
                    return candidate;
                }
            }
        }
        throw new AssertionError("the model holds no member " + fqn);
    }

    @Test
    @DisplayName("the member of the object of the standard library is not a gap")
    void theMemberOfTheObjectOfTheStandardLibraryIsNotAGap() {
        SystemModel model = model();

        // "stream.seek(0)" calls a member of the class of the standard
        // library: the model does not hold that class, and the absence of
        // the member is not a gap in it.
        assertEquals(0, model.referenceCounts(ReferenceKind.CALL).unresolved(),
                "unresolved: " + model.unresolvedSamples());
        assertEquals(0, model.referenceCounts(ReferenceKind.FIELD).unresolved(),
                "unresolved: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the type variable names no type of the project")
    void theTypeVariableNamesNoTypeOfTheProject() {
        SystemModel model = model();

        // "value.count" reads a member of the object of the type variable:
        // the model does not hold the type variable, and the absence of the
        // member is not a gap in it.
        assertEquals(0, model.referenceCounts(ReferenceKind.FIELD).unresolved(),
                "unresolved: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the model points at no class of the project that carries the same name")
    void theModelPointsAtNoClassOfTheProjectThatCarriesTheSameName() {
        SystemModel model = model();

        // The code means the class of the standard library and the type
        // variable of the standard library, and not the classes of the
        // project that carry the same simple names.
        for (Relation relation : model.relations()) {
            assertFalse("shims.BytesIO".equals(relation.target().fqn()),
                    "a relation to the class of the project: " + relation.kind()
                            + " " + relation.source().fqn() + " -> "
                            + relation.target().fqn());
            assertFalse("shims.TypeVar".equals(relation.target().fqn()),
                    "a relation to the class of the project: " + relation.kind()
                            + " " + relation.source().fqn() + " -> "
                            + relation.target().fqn());
        }
    }

    @Test
    @DisplayName("the parameter of the type variable holds an object of an unknown type")
    void theParameterOfTheTypeVariableHoldsAnObjectOfAnUnknownType() {
        SystemModel model = model();

        // The annotation names the type variable, and the model writes the
        // name down as it was written.
        assertEquals(List.of("RT"),
                member(model, "app.code::read_value(1)").parameterTypes(),
                "the parameter types of the function");
        assertTrue(model.typeByFqn("shims.TypeVar").isPresent(),
                "the model holds the class of the project");
    }
}
