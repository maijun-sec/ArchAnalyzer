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
 * The call sites say what the parameters of a member hold.
 *
 * <p>Python writes no type when the source does not say one, and a member
 * that takes an order without saying so has no type for it. The callers
 * know: the caller hands over an object of a type, and that is what the
 * parameter holds. The frontend therefore types a parameter by the arguments
 * the call sites pass for it, and the reads on the parameter become the
 * reads of that type.
 *
 * <p>When the call sites disagree, the parameter keeps no type: nothing says
 * which one of the types it holds, and a wrong type is worse than no type.
 */
class PythonGivenParameterTypeTest {

    private static final Path GIVEN = Path.of("src", "test", "resources", "given");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(GIVEN)));
    }

    private BehaviouralNode member(SystemModel model, String fqn) {
        return model.typeByFqn("data.Service").orElseThrow().memberByFqn(fqn);
    }

    @Test
    @DisplayName("the call sites type the parameter")
    void theCallSitesTypeTheParameter() {
        SystemModel model = model();

        // "service.price_of(order)" hands over an Order, so the parameter
        // "order" of "price_of" holds an Order.
        BehaviouralNode pricer = member(model, "data.Service.price_of(1)");
        assertEquals(List.of("data.Order"), pricer.parameterTypes());
    }

    @Test
    @DisplayName("the read on the parameter is a read of that type")
    void theReadOnTheParameterIsAReadOfThatType() {
        SystemModel model = model();

        // "order.total" is a data access of the Order, so the coupling of
        // the member is no longer too small.
        BehaviouralNode pricer = member(model, "data.Service.price_of(1)");
        assertEquals(Set.of("data.Order#total"), pricer.accessesForeignData());
        assertEquals(Set.of("data.Order"), pricer.foreignDataProviders());
    }

    @Test
    @DisplayName("a parameter whose call sites disagree keeps no type")
    void aParameterWhoseCallSitesDisagreeKeepsNoType() {
        SystemModel model = model();

        // "name_of" is given an Order at one call site and another thing at
        // another one, so nothing says what it holds.
        BehaviouralNode namer = member(model, "data.Service.name_of(1)");
        assertEquals(java.util.Arrays.asList((String) null), namer.parameterTypes());
        assertEquals(Set.of(), namer.accessesForeignData());
    }

    @Test
    @DisplayName("nothing of the sample is left unresolved")
    void nothingIsUnresolved() {
        SystemModel model = model();
        assertEquals(0, model.unresolvedReferences(),
                "unresolved: " + model.unresolvedSamples());
    }
}
