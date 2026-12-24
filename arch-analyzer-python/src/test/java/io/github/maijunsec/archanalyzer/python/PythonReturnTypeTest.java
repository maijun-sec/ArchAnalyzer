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
 * The result of a call is of the type the callee says it returns.
 *
 * <p>Python does not say what the type of an object is unless the source
 * annotates it, and a local variable that holds the result of a call says
 * nothing at all. The annotation of the callee says it though: a function
 * that says it returns a {@code Product} hands back a {@code Product}, and
 * the reads on that object belong to that type. The frontend used to skip
 * those reads, so the coupling measures of the caller were too small and
 * the completeness of the model said nothing about them.
 */
class PythonReturnTypeTest {

    private static final Path RETURNS = Path.of("src", "test", "resources", "returns");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(RETURNS)));
    }

    private BehaviouralNode member(SystemModel model, String fqn) {
        return model.typeByFqn("data.App").orElseThrow().memberByFqn(fqn);
    }

    @Test
    @DisplayName("the result of a function of the project is of the type it returns")
    void theResultOfAFunctionIsOfTheTypeItReturns() {
        SystemModel model = model();

        // "product = build_product(1.5)" holds a Product, because
        // build_product says that it returns one.
        BehaviouralNode reader = member(model, "data.App.price_of_built(0)");
        assertEquals(Set.of("data.Product#price"), reader.accessesForeignData());
        assertEquals(Set.of("data.Product"), reader.foreignDataProviders());
    }

    @Test
    @DisplayName("the result of a method is of the type it returns")
    void theResultOfAMethodIsOfTheTypeItReturns() {
        SystemModel model = model();

        // "product = self.make_product()" holds a Product, because
        // make_product says that it returns one.
        BehaviouralNode reader = member(model, "data.App.price_of_made(0)");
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
