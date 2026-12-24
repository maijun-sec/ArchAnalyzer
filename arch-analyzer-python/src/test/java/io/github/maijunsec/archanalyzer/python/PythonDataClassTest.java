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
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The fields of a data class are the attributes of its instances
 *
 * <p>The decorator of the standard library builds a class whose annotated
 * names are the attributes of the instances of the class, and it builds the
 * constructor that takes them. The frontend read the names of the class body
 * as the attributes of the class itself, and the constructor of the
 * decorator was nowhere in the model: the number of the attributes was too
 * small, the number of the static attributes was too big, and the members of
 * the class did not hold the constructor that the language builds for it.
 *
 * <p>A class that the decorator does not touch keeps its attributes where
 * they were.
 */
class PythonDataClassTest {

    /** The sample: the data classes of the shop. */
    private static final Path SAMPLE = Path.of("src", "test", "resources", "dataclass");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    private TypeNode type(SystemModel model, String fqn) {
        return model.typeByFqn(fqn).orElseThrow();
    }

    private StructuralNode field(SystemModel model, String fqn) {
        for (TypeNode candidate : model.types()) {
            for (StructuralNode attribute : candidate.fields()) {
                if (attribute.fqn().equals(fqn)) {
                    return attribute;
                }
            }
        }
        throw new AssertionError("the model holds no field " + fqn);
    }

    @Test
    @DisplayName("the fields of a data class are the attributes of its instances")
    void theFieldsOfADataClassAreTheAttributesOfItsInstances() {
        SystemModel model = model();

        // "@dataclass class Order" holds the attributes "number", "total"
        // and "lines", and they are the attributes of the instances of the
        // class and not of the class itself.
        assertFalse(field(model, "shop.Order.number").isStatic(),
                "the field of the data class is an attribute of the class");
        assertFalse(field(model, "shop.Order.total").isStatic(),
                "the field of the data class is an attribute of the class");
        assertFalse(field(model, "shop.Order.lines").isStatic(),
                "the field of the data class is an attribute of the class");
        assertFalse(field(model, "shop.Customer.name").isStatic(),
                "the field of the data class is an attribute of the class");
    }

    @Test
    @DisplayName("the constructor that the decorator builds is a member of the class")
    void theConstructorThatTheDecoratorBuildsIsAMemberOfTheClass() {
        SystemModel model = model();

        // The constructor takes the three fields of the class, and the type
        // of a parameter is the type the field carries.
        BehaviouralNode constructor = type(model, "shop.Order")
                .memberByFqn("shop.Order.__init__(3)");
        assertEquals(List.of("str", "float", "list"), constructor.parameterTypes());
        assertEquals(0, constructor.loc(),
                "the constructor that the decorator builds holds no line of the source");

        // The frozen data class holds a constructor of its own as well.
        BehaviouralNode frozen = type(model, "shop.Customer")
                .memberByFqn("shop.Customer.__init__(2)");
        assertEquals(List.of("str", "str"), frozen.parameterTypes());
    }

    @Test
    @DisplayName("a class that the decorator does not touch keeps its attributes")
    void aClassThatTheDecoratorDoesNotTouchKeepsItsAttributes() {
        SystemModel model = model();

        // "owner = 'nobody'" is an attribute of the class, and the class
        // holds no constructor that nobody wrote.
        assertTrue(field(model, "shop.Cart.owner").isStatic(),
                "the attribute of the plain class is not an attribute of the class");
        assertTrue(type(model, "shop.Cart").members().stream()
                        .noneMatch(member -> member.simpleName().equals("__init__")),
                "the plain class holds a constructor that nobody wrote");
    }

    @Test
    @DisplayName("the sample holds no gap at all")
    void theSampleHoldsNoGapAtAll() {
        SystemModel model = model();

        assertEquals(0, model.unresolvedReferences(),
                "unresolved: " + model.unresolvedSamples());
    }
}
