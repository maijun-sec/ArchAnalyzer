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
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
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
 * A container of the standard library named by the name of typing is a
 * container.
 *
 * <p>{@code List[Order]} names the list of the standard library, like
 * {@code list[Order]} does: the name of typing is the name of the container,
 * and the element type is what the container holds. The frontend knew the
 * containers of the language and not the containers of typing, so the
 * annotation was taken for the type of its element, and the object the
 * variable holds was an order and not a list of orders. The member of the
 * container - {@code items.append(...)} - was then looked for in the element
 * and was not found, and the call was counted as a gap in the model.
 */
class PythonTypingContainerTest {

    /** The sample: a container of the standard library named by typing. */
    private static final Path SAMPLE = Path.of("src", "test", "resources", "typingcontainer");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    /** The member of the project with that qualified name. */
    private BehaviouralNode member(SystemModel model, String fqn) {
        for (PackageNode pkg : model.packages()) {
            for (BehaviouralNode member : pkg.members()) {
                if (member.fqn().equals(fqn)) {
                    return member;
                }
            }
        }
        throw new AssertionError("the model holds no member " + fqn);
    }

    @Test
    @DisplayName("the container of typing is not the type of its element")
    void theContainerOfTypingIsNotTheTypeOfItsElement() {
        SystemModel model = model();

        // The parameter holds a list of items, and not an item: the
        // annotation is written down as it was written.
        assertEquals(List.of("List[Item]"),
                member(model, "data.app::read(1)").parameterTypes(),
                "the parameter types of the function");
    }

    @Test
    @DisplayName("the member of the container is not a gap")
    void theMemberOfTheContainerIsNotAGap() {
        SystemModel model = model();

        // "items.append(...)" calls a member of the list of the standard
        // library: the model does not hold the list, and the absence of the
        // member is not a gap in it.
        assertEquals(0, model.referenceCounts(ReferenceKind.CALL).unresolved(),
                "unresolved calls: " + model.unresolvedSamples());
        assertEquals(0, model.referenceCounts(ReferenceKind.FIELD).unresolved(),
                "unresolved attributes: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the element of the container is the type of the item")
    void theElementOfTheContainerIsTheTypeOfTheItem() {
        SystemModel model = model();

        // "items[0].total" reads a member of an item, and the list holds
        // items: the model knows the type of the element.
        boolean read = false;
        for (Relation relation : model.relations()) {
            if (relation.kind() == RelationKind.ACCESS
                    && relation.source().fqn().equals("data.app::read(1)")
                    && relation.target().fqn().equals("data.Item.total")) {
                read = true;
            }
        }
        assertTrue(read, "the read of the member of the item");
    }
}
