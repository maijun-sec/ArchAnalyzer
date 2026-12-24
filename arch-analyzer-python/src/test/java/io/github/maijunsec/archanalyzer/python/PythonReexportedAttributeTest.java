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
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.UnresolvedReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The class that a module hands on from an object
 *
 * <p>A module may hand the members of an object on to its own namespace:
 * "globals().update((name, getattr(context._default_context, name)) for name
 * in __all__)" binds the name of every member of the object to the module.
 * The member may be an attribute that holds a class - "Process = Process" in
 * the class of the context - and the call of the name builds an object of
 * that class.
 */
class PythonReexportedAttributeTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "r87reexport");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the class that the module hands on is no gap")
    void theClassThatTheModuleHandsOnIsNoGap() {
        SystemModel model = model();

        // "zoo.Process()" builds a process through the name that the
        // module hands on.
        assertNoGap(model, "Process", 8);
    }

    @Test
    @DisplayName("the sample of r87reexport holds no gap at all")
    void theSampleOfR87reexportHoldsNoGapAtAll() {
        SystemModel model = model();

        assertEquals(0, model.unresolvedReferences(),
                "unresolved: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the call reaches the class that the object holds")
    void theCallReachesTheClassThatTheObjectHolds() {
        SystemModel model = model();

        // The call of the name builds an object of the class that the
        // attribute of the object holds.
        boolean reference = false;
        for (var relation : model.relations()) {
            if (relation.kind() == RelationKind.REFER
                    && relation.source().fqn().equals("zoo.use::build(0)")
                    && relation.target().fqn().equals("zoo.Process")) {
                reference = true;
            }
        }
        assertTrue(reference, "the reference to the process: " + model.relations());
    }

    /** Whether the model has a gap for the name on the line. */
    private static void assertNoGap(SystemModel model, String symbol, int line) {
        for (UnresolvedReference unresolved : model.unresolvedSamples()) {
            assertFalse(unresolved.symbol().equals(symbol)
                            && unresolved.line() == line,
                    "the gap of " + symbol + " on line " + line + ": "
                            + model.unresolvedSamples());
        }
    }
}
