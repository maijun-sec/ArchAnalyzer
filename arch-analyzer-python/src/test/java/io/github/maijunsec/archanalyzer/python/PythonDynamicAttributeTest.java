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
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * An attribute that is written by its name is an attribute.
 *
 * <p>Python can write and read an attribute whose name the source spells out
 * as a literal: {@code setattr(order, "total", 3)} writes the attribute
 * "total" of the object. The extractor used to see nothing of it: the
 * attribute was not in the model, and the access to it built no edge, so the
 * measures of the coupling (ATFD, FDP, LAA) and the size of the class were
 * too small.
 *
 * <p>The name has to be a literal. A name that is a variable says nothing
 * about which attribute is meant, and a guess would be worse than nothing.
 */
class PythonDynamicAttributeTest {

    private static final Path DYNAMIC = Path.of("src", "test", "resources", "dynamic");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(DYNAMIC)));
    }

    private BehaviouralNode member(SystemModel model, String type, String fqn) {
        return model.typeByFqn(type).orElseThrow().memberByFqn(fqn);
    }

    @Test
    @DisplayName("the attribute that the receiver writes by its name belongs to the class")
    void theAttributeWrittenByItsNameBelongsToTheClass() {
        SystemModel model = model();
        TypeNode order = model.typeByFqn("data.Order").orElseThrow();

        // "setattr(self, 'total', 0)" writes an instance attribute of the
        // order, the same way "self.total = 0" does.
        assertTrue(order.fields().stream().anyMatch(field -> field.simpleName().equals("total")),
                "the attributes of the order: " + order.fields());
    }

    @Test
    @DisplayName("the attribute that is read by its name is a data access of its own state")
    void theAttributeReadByItsNameIsADataAccessOfItsOwnState() {
        SystemModel model = model();

        // "getattr(self, 'total')" reads the state of the order itself.
        BehaviouralNode add = member(model, "data.Order", "data.Order.add(1)");
        assertEquals(Set.of("data.Order#total"), add.accessesOwnData());
        assertTrue(add.accessesForeignData().isEmpty(),
                add.accessesForeignData().toString());
    }

    @Test
    @DisplayName("the attribute that is written on another object is a data access of that type")
    void theAttributeWrittenOnAnotherObjectIsADataAccess() {
        SystemModel model = model();

        // "setattr(order, 'stamp', 'now')" writes the state of the order.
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
