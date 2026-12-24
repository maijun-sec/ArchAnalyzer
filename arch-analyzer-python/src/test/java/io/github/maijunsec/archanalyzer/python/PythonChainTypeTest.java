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
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import io.github.maijunsec.archanalyzer.core.model.UnresolvedReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * The chain of calls that says nothing about a type.
 *
 * <p>A name may hold the result of a call: "history =
 * self.get_history().lines" holds what the attribute of the result of the
 * call holds. When the source does not say what that attribute holds, the
 * frontend kept the type it had before the chain - the class the method
 * stands in - and the member the chain reaches was looked up in that class.
 * The chain has to give the type up instead: the name holds nothing, and
 * the call made on it reaches nothing the model holds.
 */
class PythonChainTypeTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "r83chaintype");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the call on a chain that says nothing about a type is no gap")
    void theCallOnAChainThatSaysNothingAboutATypeIsNoGap() {
        SystemModel model = model();

        // "history.append(line)" is made on a name that holds what the
        // attribute of the result of a call holds, and the source does not
        // say what that attribute holds.
        assertNoGap(model, "append", 19);
    }

    @Test
    @DisplayName("the sample of r83chaintype holds no gap at all")
    void theSampleOfR83chaintypeHoldsNoGapAtAll() {
        SystemModel model = model();

        assertEquals(0, model.unresolvedReferences(),
                "unresolved: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the chain that says nothing about a type draws no edge")
    void theChainThatSaysNothingAboutATypeDrawsNoEdge() {
        SystemModel model = model();

        // The name holds nothing, so the call made on it reaches no class
        // of the project: the model draws no edge to the class the chain
        // stands in.
        String history = typeNamed(model, "History").fqn();
        for (Relation relation : model.relations()) {
            assertFalse(relation.target().fqn().equals(history)
                            && relation.source().fqn().contains(".add("),
                    "the edge of the call on the chain: "
                            + relation.source().fqn() + " -> "
                            + relation.target().fqn());
        }
    }

    /** The class of the model that carries the given simple name. */
    private static TypeNode typeNamed(SystemModel model, String simpleName) {
        for (TypeNode type : model.types()) {
            if (simpleName.equals(type.simpleName())) {
                return type;
            }
        }
        throw new AssertionError("the model holds no class " + simpleName);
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
