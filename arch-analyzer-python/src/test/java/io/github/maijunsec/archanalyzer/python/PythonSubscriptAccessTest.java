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
 * A subscript is a data access.
 *
 * <p>The measures of the coupling - ATFD, FDP and LAA - are computed from
 * the accesses of a member. A subscript reaches into the data that an object
 * holds, and the extractor used to see nothing of it: a method that read a
 * key of a dictionary, or an attribute of an element of a list, was reported
 * as touching less foreign data than it does.
 */
class PythonSubscriptAccessTest {

    private static final Path SUBSCRIPTS = Path.of("src", "test", "resources", "subscripts");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SUBSCRIPTS)));
    }

    private BehaviouralNode member(SystemModel model, String fqn) {
        return model.typeByFqn("data.Basket").orElseThrow().memberByFqn(fqn);
    }

    @Test
    @DisplayName("the key of the data that an object holds is a data access")
    void theKeyOfTheDataIsADataAccess() {
        SystemModel model = model();

        // "self.config['timeout']" reads the timeout of the configuration of
        // the basket: the data belongs to the configuration and not to the
        // basket.
        BehaviouralNode timeout = member(model, "data.Basket.timeout(0)");
        assertEquals(Set.of("data.Config#timeout"), timeout.accessesForeignData());
        assertEquals(Set.of("data.Config"), timeout.foreignDataProviders());
        assertEquals(Set.of("data.Basket#config"), timeout.accessesOwnData());
    }

    @Test
    @DisplayName("the attribute of an element of a container is a data access")
    void theAttributeOfAnElementIsADataAccess() {
        SystemModel model = model();

        // "products[0].sku" reads the number of the first product of the
        // list of products.
        BehaviouralNode sku = member(model, "data.Basket.sku(1)");
        assertEquals(Set.of("data.Product#sku"), sku.accessesForeignData());
        assertEquals(Set.of("data.Product"), sku.foreignDataProviders());
    }

    @Test
    @DisplayName("the container of a subscript is an access of its own")
    void theContainerIsAnAccessOfItsOwn() {
        SystemModel model = model();

        // "self.items[0]" reads the attribute "items" of the basket. The
        // element of it is a list of the standard library, so it is not part
        // of the model.
        BehaviouralNode first = member(model, "data.Basket.first(0)");
        assertEquals(Set.of("data.Basket#items"), first.accessesOwnData());
        assertTrue(first.accessesForeignData().isEmpty(),
                first.accessesForeignData().toString());
    }
}
