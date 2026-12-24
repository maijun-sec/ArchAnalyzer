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
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The parameter of a constructor was taken for the type of the attribute
 * that carries the same name.
 *
 * <p>A constructor that gives an attribute something else than its parameter
 * says nothing about the type of the attribute: "self.order =
 * os.path.join(...)" holds the path of a drawing, and the parameter "order"
 * says nothing about it. The frontend took the type of the parameter for the
 * type of the attribute, looked for the member that is called on the
 * attribute in that class, did not find it there, and counted the call as a
 * gap in the model - and the model does not miss it: the object that the
 * attribute holds is not an object of the project, and the model holds no
 * member of it.
 */
class PythonConstructorValueTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "ctorvalue");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the call on the attribute that the constructor fills with something else is not a gap")
    void theCallOnTheAttributeTheConstructorFillsWithSomethingElseIsNotAGap() {
        SystemModel model = model();

        // "self.order.paint()" is called on an object that is not an object
        // of the project, and the model does not miss the member.
        assertEquals(0, model.referenceCounts(ReferenceKind.CALL).unresolved(),
                "unresolved calls: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the attribute that the constructor fills with something else keeps no type")
    void theAttributeTheConstructorFillsWithSomethingElseKeepsNoType() {
        SystemModel model = model();

        // The window holds the path of a drawing and not an order: the
        // parameter "order" says nothing about the attribute that holds it.
        StructuralNode order = field(model, "shop.Window", "order");
        assertNull(order.typeFqn());
    }

    @Test
    @DisplayName("the attribute that the constructor fills with the parameter keeps the type of the parameter")
    void theAttributeTheConstructorFillsWithTheParameterKeepsTheTypeOfTheParameter() {
        SystemModel model = model();

        // "self.order = order" holds the order itself, and the parameter
        // says what the attribute holds.
        StructuralNode order = field(model, "shop.Frame", "order");
        assertEquals("shop.Order", order.typeFqn());
    }

    @Test
    @DisplayName("the attribute that the constructor fills with the parameter under another name keeps the type")
    void theAttributeTheConstructorFillsWithTheParameterUnderAnotherNameKeepsTheType() {
        SystemModel model = model();

        // "self.window = order" holds the order itself, and the name of the
        // attribute is not the name of the parameter.
        StructuralNode window = field(model, "shop.Window", "window");
        assertEquals("shop.Order", window.typeFqn());
    }

    @Test
    @DisplayName("the attribute that the constructor fills with a choice keeps the type of the parameter")
    void theAttributeTheConstructorFillsWithAChoiceKeepsTheTypeOfTheParameter() {
        SystemModel model = model();

        // "self.screen = screen if screen is not None else models.Screen()"
        // holds the screen of the caller or another one, and the parameter
        // says what a screen is.
        StructuralNode screen = field(model, "shop.Window", "screen");
        assertEquals("shop.Screen", screen.typeFqn());
    }

    @Test
    @DisplayName("the call on the attribute that holds the parameter reaches the member of the class")
    void theCallOnTheAttributeThatHoldsTheParameterReachesTheMember() {
        SystemModel model = model();

        // "self.window.total()" calls the member of the class that the
        // attribute holds.
        boolean call = false;
        for (var relation : model.relations()) {
            if (relation.kind() == RelationKind.CALL
                    && relation.source().fqn().equals("shop.Window.show(0)")
                    && relation.target().fqn().equals("shop.Order.total(0)")) {
                call = true;
            }
        }
        assertTrue(call, "the call of the member of the order: "
                + model.relations());
    }

    /** The attribute of a type. */
    private static StructuralNode field(SystemModel model, String typeFqn, String name) {
        TypeNode type = model.typeByFqn(typeFqn).orElseThrow();
        return type.fields().stream()
                .filter(field -> field.simpleName().equals(name))
                .findFirst()
                .orElseThrow(() -> new AssertionError(
                        "the type " + typeFqn + " has no attribute " + name));
    }
}
