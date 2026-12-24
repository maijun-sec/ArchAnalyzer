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
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The result of a call whose receiver is the result of a call was taken for
 * the object the receiver was.
 *
 * <p>"Auth()(request)" calls the object that the call of "Auth" built: the
 * member that is called on it is the one the language writes on every
 * object, "__call__", and the value holds what that member returns. The
 * frontend read the value as a call of a function and gave the variable the
 * type of the class that was built, so the members of the request were not
 * found in it.
 */
class PythonCallOfCallTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "callcall");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the call of the result of a call gives the value its type")
    void theCallOfTheResultOfACallGivesTheValueItsType() {
        SystemModel model = model();

        // "request.register_hook(...)" calls a member of the request, and
        // the model holds the request.
        assertEquals(0, model.referenceCounts(ReferenceKind.CALL).unresolved(),
                "unresolved calls: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the call reaches the member of the type that returns")
    void theCallReachesTheMemberOfTheTypeThatReturns() {
        SystemModel model = model();

        // The call reaches the member that the request declares.
        boolean called = false;
        for (Relation relation : model.relations()) {
            if (relation.kind() == RelationKind.CALL
                    && relation.target().fqn().contains("register_hook")) {
                called = true;
            }
        }
        assertTrue(called, "the call of the member of the request: "
                + model.relations());
    }
}
