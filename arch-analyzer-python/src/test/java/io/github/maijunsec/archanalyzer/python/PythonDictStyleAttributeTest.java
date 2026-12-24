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

package io.github.maijunsec.archanalyzer.python;

import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * An attribute that is reached through the dictionary of the attributes.
 *
 * <p>{@code order.__dict__["total"]} is the attribute "total" of the
 * object: the dictionary holds the attributes of the instance at run
 * time. The name is written down in the source, so the access is a fact
 * and not a guess, and the extractor sees it the same way it sees
 * {@code setattr(order, "total", 3)}.
 */
class PythonDictStyleAttributeTest {

    private static final Path DICT = Path.of("src", "test", "resources", "dictstyle");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(DICT)));
    }

    private BehaviouralNode member(SystemModel model, String type, String fqn) {
        return model.typeByFqn(type).orElseThrow().memberByFqn(fqn);
    }

    @Test
    @DisplayName("the attribute that the receiver writes through the dictionary belongs to the class")
    void theAttributeWrittenThroughTheDictionaryBelongsToTheClass() {
        SystemModel model = model();
        TypeNode order = model.typeByFqn("data.Order").orElseThrow();

        // "self.__dict__['total'] = 0" writes an instance attribute of the
        // order, the same way "self.total = 0" does.
        assertTrue(order.fields().stream().anyMatch(field -> field.simpleName().equals("total")),
                "the attributes of the order: " + order.fields());
    }

    @Test
    @DisplayName("the attribute that is read through the dictionary is a data access of its own state")
    void theAttributeReadThroughTheDictionaryIsADataAccess() {
        SystemModel model = model();

        // "self.__dict__['total']" reads the state of the order itself.
        BehaviouralNode add = member(model, "data.Order", "data.Order.add(1)");
        assertEquals(Set.of("data.Order#total"), add.accessesOwnData());
        assertTrue(add.accessesForeignData().isEmpty(),
                add.accessesForeignData().toString());
    }

    @Test
    @DisplayName("the attribute that is written on another object is a data access of that type")
    void theAttributeWrittenOnAnotherObjectIsADataAccess() {
        SystemModel model = model();

        // "order.__dict__['stamp'] = 'now'" writes the state of the order.
        BehaviouralNode stamp = member(model, "data.App", "data.App.stamp(1)");
        assertEquals(Set.of("data.Order#stamp"), stamp.accessesForeignData());
        assertEquals(Set.of("data.Order"), stamp.foreignDataProviders());
    }

    @Test
    @DisplayName("the attribute that is written at run time is not a gap in the model")
    void theDynamicAttributeIsNotAGap() {
        SystemModel model = model();

        // The attribute is created at run time, so the model cannot hold a
        // field for it, and its absence is not a gap in the model.
        assertEquals(0, model.unresolvedReferences(),
                "unresolved: " + model.unresolvedSamples());
    }
}
