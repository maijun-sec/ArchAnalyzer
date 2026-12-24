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

package io.github.maijunsec.archanalyzer.typescript;

import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The type of a JavaScript parameter that nobody fills.
 *
 * <p>A JavaScript source writes no type for a parameter, and the type of a
 * parameter comes from the call sites that fill it. A method that nobody
 * calls has no call site, so its parameters had no type and the calls that
 * the body makes on them were lost: the coupling of the program was smaller
 * than the program has.
 *
 * <p>The body says something as well: the members that are called on a
 * parameter are members of its type. The frontend uses that when the call
 * sites say nothing, and only then: a parameter that two types of the file
 * could hold keeps no type, and a parameter that the call sites fill with
 * two types keeps no type either.
 *
 * <p>That is the fix of the gap of the capability audit of the frontends:
 * the receiver that nobody hands over.
 */
class JavaScriptReceiverInferenceTest {

    private static final Path RECEIVER = Path.of("src", "test", "resources", "jreceiver");
    private static final Path AMBIGUOUS = Path.of("src", "test", "resources", "jreceiverambiguous");
    private static final Path DISAGREE = Path.of("src", "test", "resources", "jreceiverdisagree");

    @Test
    @DisplayName("the type of a parameter that nobody fills comes from the members that are called on it")
    void theTypeComesFromTheMembersThatAreCalledOnTheParameter() {
        BehaviouralNode use = member(RECEIVER, "use");
        assertEquals(List.of("core.Counter"), use.parameterTypes(),
                "the type of the parameter of the method");
    }

    @Test
    @DisplayName("the call on a parameter that nobody fills reaches the member of its type")
    void theCallOnAParameterThatNobodyFillsReachesItsMember() {
        BehaviouralNode use = member(RECEIVER, "use");
        assertTrue(use.calledMethods().contains("core.Counter.bump(0)"),
                "the calls of the method: " + use.calledMethods());
    }

    @Test
    @DisplayName("a parameter that two types of the file could hold keeps no type")
    void aParameterThatTwoTypesOfTheFileCouldHoldKeepsNoType() {
        BehaviouralNode use = member(AMBIGUOUS, "use");
        assertTrue(use.parameterTypes().stream().allMatch(String::isEmpty),
                "the type of the parameter of the method: " + use.parameterTypes());
        assertTrue(use.calledMethods().isEmpty(),
                "the calls of the method: " + use.calledMethods());
    }

    @Test
    @DisplayName("the shape of the body does not settle what the call sites leave open")
    void theShapeOfTheBodyDoesNotSettleWhatTheCallSitesLeaveOpen() {
        BehaviouralNode use = member(DISAGREE, "use");
        assertTrue(use.parameterTypes().stream().allMatch(String::isEmpty),
                "the type of the parameter of the method: " + use.parameterTypes());
        assertTrue(use.calledMethods().isEmpty(),
                "the calls of the method: " + use.calledMethods());
    }

    /** The member of the type that uses the counter, in a sample. */
    private static BehaviouralNode member(Path sample, String name) {
        SystemModel model = new JavaScriptFrontend().parse(ParseRequest.ofSources(List.of(sample)));
        TypeNode type = model.typeByFqn("app.App").orElseThrow();
        for (BehaviouralNode member : type.members()) {
            if (member.simpleName().equals(name)) {
                return member;
            }
        }
        throw new IllegalStateException("the member " + name + " of app.App is not there");
    }
}
