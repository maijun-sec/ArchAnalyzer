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
import io.github.maijunsec.archanalyzer.core.model.ReferenceKind;
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A container of typing that the frontend did not know was taken for the
 * type of its element.
 *
 * <p>"List[Order]" names the list of the standard library, and so does
 * "Iterable[Order]": the name of typing is the name of a container, and the
 * element type is what the container holds. The frontend knew the
 * containers of the language and the containers of typing it had been told
 * about, and it took the annotation of the others for the type of the
 * element: the object the variable held was an order and not an iterable of
 * orders, and the member of the container was not found in it.
 */
class PythonTypingAbstractTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "typingabs");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the abstract container of typing is not the type of its element")
    void theAbstractContainerOfTypingIsNotTheTypeOfItsElement() {
        SystemModel model = model();

        // "items.pop()" calls a member of the container of the standard
        // library, and the model does not hold the container.
        assertEquals(0, model.referenceCounts(ReferenceKind.CALL).unresolved(),
                "unresolved calls: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the optional of typing still names the class")
    void theOptionalOfTypingStillNamesTheClass() {
        SystemModel model = model();

        // "Optional[Order]" says what it holds, and the call reaches the
        // member of the order.
        boolean called = false;
        for (Relation relation : model.relations()) {
            if (relation.kind() == RelationKind.CALL
                    && relation.target().fqn().contains("total")) {
                called = true;
            }
        }
        assertTrue(called, "the call of the member of the order: "
                + model.relations());
    }
}
