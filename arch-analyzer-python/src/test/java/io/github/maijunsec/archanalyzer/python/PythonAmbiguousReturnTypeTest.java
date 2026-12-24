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

/**
 * A name that two functions of the project carry says nothing.
 *
 * <p>The type of the result of a call comes from the declaration of the
 * callee, and a name without a receiver reaches the module level in Python.
 * When two functions of the project carry that name, the name alone does not
 * tell them apart: the frontend then leaves the type of the result unknown
 * instead of guessing one of them. A read that hangs on such a result is
 * skipped, and it is not a gap either - the owner is not known to be a type
 * of the project.
 */
class PythonAmbiguousReturnTypeTest {

    private static final Path AMBIGUOUS = Path.of("src", "test", "resources", "ambiguous");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(AMBIGUOUS)));
    }

    private BehaviouralNode member(SystemModel model, String fqn) {
        return model.typeByFqn("data.App").orElseThrow().memberByFqn(fqn);
    }

    @Test
    @DisplayName("a name that two functions of the project carry is not guessed")
    void anAmbiguousNameIsNotGuessed() {
        SystemModel model = model();

        // "build_product(1.5)" names a function of the module and a
        // function of another module of the same package. The name alone
        // does not tell them apart, so the type of the result stays unknown
        // and the read on it is left alone.
        BehaviouralNode reader = member(model, "data.App.price_of_built(0)");
        assertEquals(Set.of(), reader.accessesForeignData());
        assertEquals(Set.of(), reader.foreignDataProviders());
    }

    @Test
    @DisplayName("a call that carries its receiver names one member and is resolved")
    void aQualifiedCallIsResolved() {
        SystemModel model = model();

        // "self.make_product()" names one member of the class, so the
        // result is a Product and the read on it is a data access.
        BehaviouralNode reader = member(model, "data.App.price_of_made(0)");
        assertEquals(Set.of("data.Product#price"), reader.accessesForeignData());
        assertEquals(Set.of("data.Product"), reader.foreignDataProviders());
    }

    @Test
    @DisplayName("a read that hangs on an unknown owner is not a gap")
    void nothingIsUnresolved() {
        SystemModel model = model();
        assertEquals(0, model.unresolvedReferences(),
                "unresolved: " + model.unresolvedSamples());
    }
}
