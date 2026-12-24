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
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Two variables that call each other say nothing about a type.
 *
 * <p>The walk that finds the type of a variable follows the calls it holds:
 * a variable that holds the result of a call takes the type that the callee
 * says it returns, and the receiver of that call is looked at in the same
 * way. Two variables that call each other therefore send the walk in a
 * circle, and the walk has to end somewhere: the type of such a variable is
 * not known, and nothing is guessed.
 *
 * <p>The walk used to go round and round until the stack ran out. A real
 * project has such a pair - the standard library of Python does - and the
 * analysis of it died with a StackOverflowError.
 */
class PythonRecursiveTypeTest {

    private static final Path RECURSIVE = Path.of("src", "test", "resources", "recursive");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(RECURSIVE)));
    }

    private BehaviouralNode member(SystemModel model, String fqn) {
        return model.typeByFqn("data.App").orElseThrow().memberByFqn(fqn);
    }

    @Test
    @DisplayName("the walk ends when it comes back to a name it has already been")
    void theWalkEnds() {
        SystemModel model = model();

        // "first = second.build()" and "second = first.make()" say nothing
        // about a type: each one needs the other. The read on "first" is
        // therefore skipped, and the model is built all the same.
        BehaviouralNode reader = member(model, "data.App.price_of_pair(0)");
        assertTrue(reader.accessesForeignData().isEmpty(),
                "the read found a type: " + reader.accessesForeignData());
    }

    @Test
    @DisplayName("the calls that do resolve still resolve")
    void theCallsThatDoResolveStillResolve() {
        SystemModel model = model();

        // "product = self.make_product()" holds a Product, because
        // make_product says that it returns one. The pair that calls itself
        // does not take that away from it.
        BehaviouralNode reader = member(model, "data.App.price_of_made(0)");
        assertEquals(Set.of("data.Product#price"), reader.accessesForeignData());
        assertEquals(Set.of("data.Product"), reader.foreignDataProviders());
    }

    @Test
    @DisplayName("an argument that says nothing does not stop the walk")
    void anArgumentThatSaysNothingDoesNotStopTheWalk() {
        SystemModel model = model();

        // "self.make_product(...)" carries an argument that is nothing but
        // dots: it says nothing about a type, and the call that follows it
        // is resolved all the same.
        BehaviouralNode reader = member(model, "data.App.price_of_ellipsis(0)");
        assertEquals(Set.of("data.Product#price"), reader.accessesForeignData());
        assertEquals(Set.of("data.Product"), reader.foreignDataProviders());
    }

    @Test
    @DisplayName("nothing of the sample is left unresolved")
    void nothingIsUnresolved() {
        SystemModel model = model();
        assertEquals(0, model.unresolvedReferences(),
                "unresolved: " + model.unresolvedSamples());
    }
}
