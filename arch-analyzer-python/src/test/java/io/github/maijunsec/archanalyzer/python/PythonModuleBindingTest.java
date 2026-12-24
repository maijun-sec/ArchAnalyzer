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
 * The name that a module binds was looked for among the classes of the
 * project alone.
 *
 * <p>A module binds a name of its own: "Flags = re.compile(...)" binds the
 * name "Flags" to the pattern of the standard library. The frontend did not
 * look at that binding, and it took the class "Flags" of another module of
 * the project for the name - a different class, whose members the call does
 * not reach. The call was then a gap in the model, and the model does not
 * miss it: the name stands for something outside the model.
 *
 * <p>The binding of the module comes first, and it may name a class of the
 * project: "Assist = Helper()" binds the name to the object of the class
 * "Helper", and the call reaches the method of that class.
 *
 * <p>A base class that the module binds to a value it builds at run time is
 * a class outside the model as well, and its absence from the model is not a
 * gap in it.
 */
class PythonModuleBindingTest {

    /** The sample: the orders of the shop. */
    private static final Path SAMPLE = Path.of("src", "test", "resources", "modulebinding");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the name that the module binds is not a class of the project")
    void theNameThatTheModuleBindsIsNotAClassOfTheProject() {
        SystemModel model = model();

        assertEquals(0, model.unresolvedReferences(),
                "unresolved: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the call of the name that the module binds reaches the member of the module")
    void theCallOfTheNameThatTheModuleBindsReachesTheMemberOfTheModule() {
        SystemModel model = model();

        // The call reaches the method "assist" of the class "Helper" of the
        // module "orders", and not the class "Assist" of the module
        // "tokens", which is a different class.
        boolean called = false;
        for (Relation relation : model.relations()) {
            if (relation.kind() == RelationKind.CALL
                    && relation.target().fqn().contains("Helper")
                    && relation.target().fqn().contains("assist")) {
                called = true;
            }
        }
        assertTrue(called, "the call of the member of the module: "
                + model.relations());
    }

    @Test
    @DisplayName("the base class that the module builds at run time is not a gap")
    void theBaseClassThatTheModuleBuildsAtRunTimeIsNotAGap() {
        SystemModel model = model();

        assertEquals(Set.of(),
                model.unresolvedSamples().stream()
                        .filter(sample -> sample.kind() == ReferenceKind.INHERIT)
                        .map(sample -> sample.symbol())
                        .collect(Collectors.toSet()));
    }
}
