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
 * A method may be called on an object that a call built
 *
 * <p>A call of a class builds an object of that class, and the method
 * that is called on the object is a method of the class: "Runner().run(name)"
 * calls the method "run" of the class "Runner". The extractor read the
 * receiver of such a call as a function of the project and not as a class,
 * so the variable that holds the result of the call was left without a type,
 * and the reads on it were a gap of the model.
 *
 * <p>The answer of the method is the value that its body returns, and the
 * body may return a class of the project - "return Results" - or may call
 * an attribute that holds a class of the project: "return self._class(fp)"
 * builds an object of the class that the attribute holds. The default of a
 * parameter says what the parameter holds when the call site says nothing,
 * so the attribute that the constructor gives the parameter holds that class.
 *
 */
class PythonBuiltCallTest {

    /** The sample: a method called on an object that a call built. */
    private static final Path SAMPLE = Path.of("src", "test", "resources",
            "r85builtcall");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    private boolean hasRelation(SystemModel model, RelationKind kind,
                                String source, String target) {
        for (Relation relation : model.relations()) {
            if (relation.kind() == kind
                    && relation.source().fqn().equals(source)
                    && relation.target().fqn().equals(target)) {
                return true;
            }
        }
        return false;
    }

    @Test
    @DisplayName("a method called on an object that a call built reaches the member it calls")
    void aMethodCalledOnAnObjectThatACallBuiltReachesTheMemberItCalls() {
        SystemModel model = model();

        // The call of the class builds an object of the class, and the
        // method that is called on it is the method of the class.
        assertTrue(hasRelation(model, RelationKind.CALL,
                        "pkg.Checker.check(1)", "pkg.Message.get_content_type(0)"),
                "the call on the object that a call built did not reach the member");

        // The answer of the method is the class that its body returns, and
        // the attribute of the class is an attribute of the model.
        assertTrue(hasRelation(model, RelationKind.ACCESS,
                        "pkg.Checker.check(1)", "pkg.Results.failed"),
                "the read of the answer did not reach the attribute of the class");

        assertTrue(hasRelation(model, RelationKind.ACCESS,
                        "pkg.Checker.check(1)", "pkg.Results.attempted"),
                "the read of the answer of the body that returns a class did not reach it");

        assertEquals(List.of(), model.unresolvedSamples().stream()
                .map(gap -> gap.kind() + ":" + gap.symbol()).toList(),
                "gaps: " + model.unresolvedSamples());
    }
}
