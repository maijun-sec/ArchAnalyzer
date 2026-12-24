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
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A generic class of the project was taken for the type of its first type
 * argument.
 *
 * <p>A type of the project may take type arguments:
 * {@code ResolutionImpossible[Requirement, Candidate]} names the class
 * {@code ResolutionImpossible} and not the type of its first argument. The
 * frontend took what stood in the bracket for the type of the annotation, so
 * the variable that holds the object was taken for an object of a type
 * variable, and the members of the class were looked for in it. The read of
 * a field of the class was then a gap in the model, and the model does not
 * miss it: the class holds the field.
 *
 * <p>The name of {@code typing} keeps saying what it says:
 * {@code Optional[Order]} names the order and {@code List[Order]} names the
 * list of the standard library.
 */
class PythonGenericClassTest {

    /** The sample: a generic class of the project and the code that reads it. */
    private static final Path SAMPLE = Path.of("src", "test", "resources", "genericscope");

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
        throw new AssertionError("the model holds no member " + fqn);
    }

    @Test
    @DisplayName("the field of a generic class of the project is not a gap")
    void theFieldOfAGenericClassOfTheProjectIsNotAGap() {
        SystemModel model = model();

        // "state.mapping" reads a field of the class "State": the model
        // holds the field, and its absence as a member of a type variable
        // is not a gap in the model.
        assertEquals(0, model.referenceCounts(ReferenceKind.FIELD).unresolved(),
                "unresolved: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the read of the field reaches the class of the project")
    void theReadOfTheFieldReachesTheClassOfTheProject() {
        SystemModel model = model();

        // The read of the field of the generic class is an access of that
        // class, and not of a type variable.
        boolean read = false;
        for (Relation relation : model.relations()) {
            if (relation.kind() == RelationKind.ACCESS
                    && relation.source().fqn().equals("app.use::mapping(1)")
                    && relation.target().fqn().equals("models.State.mapping")) {
                read = true;
            }
        }
        assertTrue(read, "the read of the field of the generic class");
    }

    @Test
    @DisplayName("the parameter holds an object of the class of the project")
    void theParameterHoldsAnObjectOfTheClassOfTheProject() {
        SystemModel model = model();

        // The parameter holds an object of the class "State", and not an
        // object of the type of its first type argument.
        assertEquals(List.of("models.State"),
                member(model, "app.use::mapping(1)").parameterTypes(),
                "the parameter types of the function");
    }
}
