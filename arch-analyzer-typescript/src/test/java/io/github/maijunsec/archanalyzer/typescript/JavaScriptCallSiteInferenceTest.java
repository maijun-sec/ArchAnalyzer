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
 * The type of a JavaScript parameter comes from the call sites that fill it.
 *
 * <p>A JavaScript source writes no type for a parameter, so the compiler knows
 * nothing about it and the receiver of a call on it stays unknown. The call
 * sites know: the caller hands over a value, and the compiler knows the type
 * of that value. The frontend takes the type of the parameter from the call
 * sites that agree on it, so the coupling of a JavaScript program is the
 * coupling of the same program in a language that writes its types down.
 *
 * <p>That is the fix of the gap D72 of the capability audit of the measures.
 */
class JavaScriptCallSiteInferenceTest {

    private static final Path INFER = Path.of("src", "test", "resources", "jinfer");
    private static final Path DISAGREE = Path.of("src", "test", "resources", "jinfer2");

    @Test
    @DisplayName("the parameter of a JavaScript method takes the type that the call site fills it with")
    void theParameterTakesTheTypeOfTheCallSite() {
        SystemModel model = new JavaScriptFrontend().parse(ParseRequest.ofSources(List.of(INFER)));
        BehaviouralNode run = member(model, "app.App", "run");
        assertEquals(List.of("core.Helper"), run.parameterTypes(),
                "the type of the parameter of the method");
    }

    @Test
    @DisplayName("the call on a parameter of JavaScript is resolved through the type of the call site")
    void theCallOnAParameterIsResolved() {
        SystemModel model = new JavaScriptFrontend().parse(ParseRequest.ofSources(List.of(INFER)));
        BehaviouralNode run = member(model, "app.App", "run");
        assertTrue(run.calledMethods().contains("core.Helper.add(1)"),
                "the calls of the method: " + run.calledMethods());
        assertEquals(List.of("core.Helper#total"), List.copyOf(run.accessesForeignData()),
                "the data of another type that the method reads");
    }

    @Test
    @DisplayName("the JavaScript program that writes no type down leaves no gap in the model")
    void theProgramLeavesNoGap() {
        SystemModel model = new JavaScriptFrontend().parse(ParseRequest.ofSources(List.of(INFER)));
        assertEquals(0, model.unresolvedReferences(),
                "the references that were not found: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("a parameter that two call sites fill with two types keeps no type")
    void aParameterThatTheCallSitesDisagreeOnKeepsNoType() {
        SystemModel model = new JavaScriptFrontend().parse(ParseRequest.ofSources(List.of(DISAGREE)));
        BehaviouralNode run = member(model, "app.App", "run");
        assertTrue(run.parameterTypes().stream().allMatch(String::isEmpty),
                "the type of the parameter of the method: " + run.parameterTypes());
        assertTrue(run.accessesForeignData().isEmpty(),
                "the data of another type that the method reads: " + run.accessesForeignData());
    }

    /** The member of a type of a model, or null when the model holds none. */
    private static BehaviouralNode member(SystemModel model, String typeFqn, String name) {
        TypeNode type = model.typeByFqn(typeFqn).orElseThrow();
        for (BehaviouralNode member : type.members()) {
            if (member.simpleName().equals(name)) {
                return member;
            }
        }
        throw new IllegalStateException("the member " + name + " of " + typeFqn + " is not there");
    }
}
