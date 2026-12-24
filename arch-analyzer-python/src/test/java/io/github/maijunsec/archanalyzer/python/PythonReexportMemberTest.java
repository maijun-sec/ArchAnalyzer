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
 * The members that a module hands on to itself were not in the model.
 *
 * <p>A module may hand the members of an object on to its own namespace:
 * "globals().update((name, getattr(context.default_context, name)) for name
 * in __all__)" binds the name of every member of the context to the module.
 * The module holds those members, and the frontend looked for them among the
 * members the module declares alone - and found none. The call was then a gap
 * in the model, and the model does not miss it: the model holds the member of
 * the object that the module hands on.
 */
class PythonReexportMemberTest {

    /** The sample: the shop that hands its context on. */
    private static final Path SAMPLE = Path.of("src", "test", "resources", "handson");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the call of a name that the module hands on reaches the member")
    void theCallOfANameThatTheModuleHandsOnReachesTheMember() {
        SystemModel model = model();

        // The call reaches the method "open" of the class "Context" of the
        // module "shop.context", and not a member of the package.
        boolean called = false;
        for (Relation relation : model.relations()) {
            if (relation.kind() == RelationKind.CALL
                    && relation.target().fqn().contains("Context")
                    && relation.target().fqn().contains("open")) {
                called = true;
            }
        }
        assertTrue(called, "the call of the member that is handed on: "
                + model.relations());
    }

    @Test
    @DisplayName("the model holds no gap for the members that the module hands on")
    void theModelHoldsNoGapForTheMembersThatTheModuleHandsOn() {
        SystemModel model = model();

        assertEquals(0, model.unresolvedReferences(),
                "unresolved: " + model.unresolvedSamples());
    }
}
