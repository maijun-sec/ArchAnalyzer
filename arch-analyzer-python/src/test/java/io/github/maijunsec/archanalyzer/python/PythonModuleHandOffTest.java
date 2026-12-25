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
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The name that a module hands on to another one
 *
 * <p>A module may hand a name on: "from .inner import *" binds every name
 * of the module "inner" to the module of the package, and the module
 * "inner" may bind the name by an import of its own - "from base import
 * compute" - or by a value - "compute = base.compute". The call of the
 * name that is handed on reaches the member it names, and the model held
 * no member for it: the call was a gap of the model.
 *
 * <p>The answer that the hand-off gives was lost on the way: a module that
 * binds a name to a value says that the name stands for a value of the
 * project, and the answer did not survive the hand-off to another module.
 */
class PythonModuleHandOffTest {

    /** The sample: the names that a module hands on. */
    private static final Path SAMPLE = Path.of("src", "test", "resources",
            "r75handoff");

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
    @DisplayName("the name that a star import hands on reaches the member")
    void theNameThatAStarImportHandsOnReachesTheMember() {
        SystemModel model = model();

        // "from .inner import *" binds every name of the module "inner", and
        // the module "inner" binds the name "compute" by an import of its
        // own. The call "pack.compute(1)" reaches the function "compute"
        // of the module "base".
        BehaviouralNode caller = member(model, "use::go(0)");
        assertEquals(Set.of("base::compute(1)"), caller.calledMethods());
    }

    @Test
    @DisplayName("the value that a star import hands on is no gap")
    void theValueThatAStarImportHandsOnIsNoGap() {
        SystemModel model = model();

        // "compute = base.compute" binds the name "compute" of the module
        // "inner" to a value, and the module of the package hands the name
        // on. The model holds the value, so the name is not missing from
        // it, and the call is not a gap.
        assertEquals(2, model.referenceCounts(ReferenceKind.CALL).total(),
                "the calls of the model");
        assertEquals(0, model.referenceCounts(ReferenceKind.CALL).unresolved(),
                "unresolved: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the name that a module hands on is no gap")
    void theNameThatAModuleHandsOnIsNoGap() {
        SystemModel model = model();

        // Neither of the two calls is a gap: the one that reaches a member
        // of the project and the one that reaches a value of it.
        assertEquals(List.of(),
                model.unresolvedSamples().stream()
                        .map(gap -> gap.kind() + ":" + gap.symbol())
                        .toList(),
                "gaps: " + model.unresolvedSamples());
    }
}
