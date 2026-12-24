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
import io.github.maijunsec.archanalyzer.core.metrics.MetricContext;
import io.github.maijunsec.archanalyzer.core.metrics.impl.PackageShapeMetrics;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The name of a parameter is not a type.
 *
 * <p>Python writes no type when the source does not say one, and the
 * frontend used to put the name of the parameter where the type belongs.
 * The name is not a type, and the pairs of the parameter types are what the
 * data clump measure reads: three services that take the same three
 * parameters whose types are unknown were therefore reported as a clump of
 * data, although nothing says that the parameters have a type at all.
 *
 * <p>The list of the parameter types keeps the arity of the signature, so
 * the entry of a parameter whose type is not known is null.
 */
class PythonParameterTypeTest {

    private static final Path CLUMPS = Path.of("src", "test", "resources", "clumps");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(CLUMPS)));
    }

    private BehaviouralNode member(SystemModel model, String typeFqn, String fqn) {
        return model.typeByFqn(typeFqn).orElseThrow().memberByFqn(fqn);
    }

    @Test
    @DisplayName("a parameter without an annotation is no type")
    void anUnannotatedParameterIsNoType() {
        SystemModel model = model();

        // "handle(self, order, customer, product)": the arity is kept, and
        // no entry of the list is a name.
        BehaviouralNode handler = member(model, "data.Billing", "data.Billing.handle(3)");
        assertEquals(Arrays.asList(null, null, null), handler.parameterTypes());
    }

    @Test
    @DisplayName("a parameter that carries an annotation keeps its type")
    void anAnnotatedParameterKeepsItsType() {
        SystemModel model = model();

        // "price(self, order: Order, customer: Customer)": the types are
        // the ones the source spells out, named by their qualified name the
        // way the other frontends write them.
        BehaviouralNode pricer = member(model, "data.Priced", "data.Priced.price(2)");
        assertEquals(List.of("data.Order", "data.Customer"), pricer.parameterTypes());
    }

    @Test
    @DisplayName("parameters of an unknown type carry no data clump")
    void unknownParameterTypesCarryNoClump() {
        SystemModel model = model();

        // The three services take the same three parameters, and none of
        // them says what the parameters are: there is no clump of data.
        MetricContext context = new MetricContext(model);
        for (String name : List.of("data.Billing", "data.Shipping", "data.Support")) {
            TypeNode type = model.typeByFqn(name).orElseThrow();
            assertEquals(0.0, context.value(new PackageShapeMetrics.ClumpParameters(), type), 1e-9,
                    "a clump of data is reported for " + name);
        }
    }
}
