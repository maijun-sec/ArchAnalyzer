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
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */
package io.archanalyzer.python;

import io.archanalyzer.core.frontend.ParseRequest;
import io.archanalyzer.core.model.RelationKind;
import io.archanalyzer.core.model.SystemModel;
import io.archanalyzer.core.model.UnresolvedReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What the source says at run time belongs to the model.
 *
 * <p>A class holds the members that its body declares under a condition:
 * the condition says when the member is there, and not whether it is.
 *
 * <p>A write of an attribute on an object creates the attribute at run
 * time, and the class of that object holds it all the same - the model
 * holds the class, so it has to hold the attribute as well.
 *
 * <p>A name that a loop binds to a literal says which attribute is written
 * by that name: "for name in ('spaces', 'tabs'): setattr(self, name, x)"
 * writes the attribute "spaces" and the attribute "tabs".
 *
 * <p>A chain that goes on behind a call holds what the attribute behind
 * the call holds, and not what the call returns.
 */
class PythonRuntimeAttributeTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "runtimeattr");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the member that the class declares under a condition is a member")
    void theMemberThatTheClassDeclaresUnderAConditionIsAMember() {
        SystemModel model = model();

        // "_check" is declared under a condition, and the call of it
        // reaches the class all the same.
        assertNoGap(model, "_check", 19);
    }

    @Test
    @DisplayName("the write of an attribute gives the class the attribute")
    void theWriteOfAnAttributeGivesTheClassTheAttribute() {
        SystemModel model = model();

        // The write gives the class of the session the attribute at run
        // time, and the read reaches it.
        assertNoGap(model, "cache_controller", 17);
        boolean attribute = false;
        for (var relation : model.relations()) {
            if (relation.kind() == RelationKind.ACCESS
                    && relation.target().fqn().equals("net.Session.cache_controller")) {
                attribute = true;
            }
        }
        assertTrue(attribute, "the attribute of the session: "
                + model.relations());
    }

    @Test
    @DisplayName("the name that a loop binds to a literal says which attribute is written")
    void theNameThatALoopBindsToALiteralSaysWhichAttributeIsWritten() {
        SystemModel model = model();

        // The loop writes the attribute "spaces" of the paper, and the
        // read reaches it.
        assertNoGap(model, "spaces", 15);
    }

    @Test
    @DisplayName("the chain holds what the attribute behind the call holds")
    void theChainHoldsWhatTheAttributeBehindTheCallHolds() {
        SystemModel model = model();

        // The chain holds a candidate, and the read reaches the version of
        // the candidate.
        assertNoGap(model, "version", 11);
    }

    @Test
    @DisplayName("the sample holds no gap at all")
    void theSampleHoldsNoGapAtAll() {
        SystemModel model = model();

        assertEquals(0, model.unresolvedReferences(),
                "unresolved: " + model.unresolvedSamples());
    }

    /** Whether the model has a gap for the name on the line. */
    private static void assertNoGap(SystemModel model, String symbol, int line) {
        for (UnresolvedReference unresolved : model.unresolvedSamples()) {
            assertTrue(!(unresolved.symbol().equals(symbol)
                            && unresolved.line() == line),
                    "the gap of " + symbol + " on line " + line + ": "
                            + model.unresolvedSamples());
        }
    }
}
