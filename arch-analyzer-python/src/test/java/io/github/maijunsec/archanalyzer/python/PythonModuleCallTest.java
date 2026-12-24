/*
 * Copyright (c) 2026 maijun
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 * *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 * *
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
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * A call that is made on a module of the project is a call of the model.
 *
 * <p>A module of the project holds functions and classes, and a call may be
 * made on it: "helpers.build_tile(...)" calls the function "build_tile"
 * of the module "helpers", and "helpers.Tile(...)" builds the class
 * "Tile" of that module.
 *
 * <p>The frontend used to look for the member among the types of the
 * project only: the name of a module was then a name that the model did not
 * hold, and the call was counted as a gap. The name of a module is also the
 * name of a class in many a project, and the class was taken for the module,
 * so the member was looked for in the class and was not found there.
 *
 * <p>The module of a package may bind a name to the module of that name, as
 * "from . import helpers" does, or to a name of it, as "from .helpers
 * import Tile" does. The two are told apart by the imports of the module
 * of the package.
 */
class PythonModuleCallTest {

    private static final Path MODULES = Path.of("src", "test", "resources", "modules");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(MODULES)));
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
    @DisplayName("the function of a module of the project is called")
    void theFunctionOfAModuleOfTheProjectIsCalled() {
        SystemModel model = model();

        // "helpers.build_tile(name)" calls the function of the module
        // "helpers" and not a method of a class.
        BehaviouralNode caller = member(model, "data.app::make(1)");
        assertEquals(Set.of("data.helpers::build_tile(1)", "data.Tile.__init__(1)"),
                caller.calledMethods());
    }

    @Test
    @DisplayName("the class of a module of the project is built")
    void theClassOfAModuleOfTheProjectIsBuilt() {
        SystemModel model = model();

        // "helpers.Tile(name)" builds the class "Tile" of the module
        // "helpers", and the call reaches its constructor.
        BehaviouralNode caller = member(model, "data.app::make(1)");
        assertEquals(Set.of("data.helpers::build_tile(1)", "data.Tile.__init__(1)"),
                caller.calledMethods());
    }

    @Test
    @DisplayName("the class a package binds is built")
    void theClassAPackageBindsIsBuilt() {
        SystemModel model = model();

        // "from data import Tile" binds the class "Tile" of the module
        // "data.helpers", because the module of the package binds the name
        // to a name of that module. The call builds the class.
        BehaviouralNode caller = member(model, "data.app::make(1)");
        assertEquals(Set.of("data.helpers::build_tile(1)", "data.Tile.__init__(1)"),
                caller.calledMethods());
    }

    @Test
    @DisplayName("the call without a receiver builds a class of the project")
    void theCallWithoutAReceiverBuildsAClassOfTheProject() {
        SystemModel model = model();

        // "Tile(name)" builds the class "Tile" without a receiver: the
        // name of a class is the name of its constructor in the language.
        BehaviouralNode caller = member(model, "data.helpers::build_tile(1)");
        assertEquals(Set.of("data.Tile.__init__(1)"), caller.calledMethods());
    }

    @Test
    @DisplayName("the value of a module of the project is called")
    void theValueOfAModuleOfTheProjectIsCalled() {
        SystemModel model = model();

        // "helpers.build(name)" calls the value that the module binds to
        // the name, and the value may hold a callable. The model holds the
        // value, so the reference is counted and it is not a gap.
        // The model holds seven calls of the project: the three that the
        // body makes on the members of the module, the one that the body
        // makes on a member the module does not hold, and the three that
        // build a class of the project without a receiver.
        assertEquals(7, model.referenceCounts(ReferenceKind.CALL).total(),
                "the calls of the model");
        assertEquals(1, model.referenceCounts(ReferenceKind.CALL).unresolved(),
                "unresolved: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the member a module does not hold is a gap")
    void theMemberAModuleDoesNotHoldIsAGap() {
        SystemModel model = model();

        // The module of the project holds no member of that name, and the
        // model is missing it.
        assertEquals(1, model.referenceCounts(ReferenceKind.CALL).unresolved(),
                "unresolved: " + model.unresolvedSamples());
        assertEquals(Set.of("absent"),
                model.unresolvedSamples().stream()
                        .filter(sample -> sample.kind() == ReferenceKind.CALL)
                        .map(sample -> sample.symbol())
                        .collect(Collectors.toSet()));
    }
}
