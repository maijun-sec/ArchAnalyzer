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
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * An annotation names every type it mentions
 *
 * <p>An annotation may be written as a string, may name several types at
 * once, and may name a type variable. The frontend read the annotation as
 * one name and took the first argument of a subscript: the annotation
 * "order: \"Order\"" named no type at all, the annotation
 * "customer: Union[Order, Customer]" named the order and not the customer,
 * and the annotation "item: T" named the type variable and not the type the
 * variable is bound to.
 *
 * <p>The types that an annotation names are the dependencies of the code
 * that carries it, and the model keeps every one of them.
 *
 * <p>The name "Self" says the class that holds it, and the frontend
 * that read every annotation as a name did not know which class that was.
 *
 * <p>The quotes of an annotation are not the quotes of a literal: the
 * receiver of the call "'a'.format()" is a string, and not the class "a"
 * of the project. The frontend that strips the quotes of every name it
 * looks up takes the literal for the class, and reports a member of the
 * class that the model does not hold as missing from it.
 */
class PythonAnnotationTest {

    /** The sample: the models of the shop. */
    private static final Path SAMPLE = Path.of("src", "test", "resources", "annotation");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    private StructuralNode field(SystemModel model, String fqn) {
        for (var type : model.types()) {
            for (StructuralNode attribute : type.fields()) {
                if (attribute.fqn().equals(fqn)) {
                    return attribute;
                }
            }
        }
        throw new AssertionError("the model holds no field " + fqn);
    }

    private String returnTypeOf(SystemModel model, String fqn) {
        for (var type : model.types()) {
            for (var member : type.members()) {
                if (member.fqn().equals(fqn)) {
                    return member.returnTypeFqn();
                }
            }
        }
        throw new AssertionError("the model holds no member " + fqn);
    }

    private boolean hasRelation(SystemModel model, RelationKind kind,
                                String source, String target) {
        for (var relation : model.relations()) {
            if (relation.kind() == kind
                    && relation.source().fqn().equals(source)
                    && relation.target().fqn().equals(target)) {
                return true;
            }
        }
        return false;
    }

    @Test
    @DisplayName("an annotation that is written as a string names the type it holds")
    void anAnnotationThatIsWrittenAsAStringNamesTheTypeItHolds() {
        SystemModel model = model();

        // "order: \"Order\"" says the same as "order: Order", and the
        // attribute holds an order.
        assertEquals("shop.Order", field(model, "shop.Line.order").typeFqn(),
                "the type of the attribute of the quoted annotation");
    }

    @Test
    @DisplayName("a type variable is the type it is bound to")
    void aTypeVariableIsTheTypeItIsBoundTo() {
        SystemModel model = model();

        // "T = TypeVar(\"T\", bound=Order)" binds the name "T" to the
        // order, and the attribute that the annotation "item: T" describes
        // holds an order.
        assertEquals("shop.Order", field(model, "shop.Basket.item").typeFqn(),
                "the type of the attribute of the type variable");
    }

    @Test
    @DisplayName("an annotation that names several types depends on all of them")
    void anAnnotationThatNamesSeveralTypesDependsOnAllOfThem() {
        SystemModel model = model();

        // "customer: Union[Order, Customer]" names an order and a customer,
        // and the class depends on both of them.
        assertTrue(hasRelation(model, RelationKind.REFER,
                        "shop.Line", "shop.Customer"),
                "the class does not depend on the customer of the union: "
                        + model.relations());
        assertTrue(hasRelation(model, RelationKind.REFER,
                        "shop.Line.__init__(2)", "shop.Customer"),
                "the constructor does not depend on the customer of the union: "
                        + model.relations());
        assertTrue(hasRelation(model, RelationKind.REFER,
                        "shop.Line", "shop.Order"),
                "the class does not depend on the order of the union: "
                        + model.relations());
    }

    @Test
    @DisplayName("a subscript names the types that stand inside it")
    void aSubscriptNamesTheTypesThatStandInsideIt() {
        SystemModel model = model();

        // "factory: Callable[[Order], Customer]" names an order and a
        // customer, and so does "catalog: dict[str, Order | None]". The bar
        // of the union stands inside the subscript, and it is read there.
        assertTrue(hasRelation(model, RelationKind.REFER,
                        "shop.Registry", "shop.Order"),
                "the registry does not depend on the order of the callable: "
                        + model.relations());
        assertTrue(hasRelation(model, RelationKind.REFER,
                        "shop.Registry", "shop.Customer"),
                "the registry does not depend on the customer of the callable: "
                        + model.relations());
    }

    @Test
    @DisplayName("a literal that is a receiver is not a type")
    void aLiteralThatIsAReceiverIsNotAType() {
        SystemModel model = model();

        // The project holds a class "a", and the receiver of the call
        // "'a'.format()" is the string "a". The member "format" belongs
        // to the string of the standard library, and the model does not
        // miss it: the literal is not the class.
        assertEquals(0, model.referenceCounts(ReferenceKind.CALL).unresolved(),
                "the call on the literal was taken for a call of the class: "
                        + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the name Self is the class that holds it")
    void theNameSelfIsTheClassThatHoldsIt() {
        SystemModel model = model();

        // "def copy(self) -> Self" says that the copy is an object of the
        // class that holds the method, and the class is what the name
        // stands for there.
        assertEquals("shop.Registry",
                returnTypeOf(model, "shop.Registry.copy(0)"),
                "the type that the copy returns");
    }

    @Test
    @DisplayName("the sample holds no gap at all")
    void theSampleHoldsNoGapAtAll() {
        SystemModel model = model();

        assertEquals(0, model.unresolvedReferences(),
                "unresolved: " + model.unresolvedSamples());
        assertEquals(0, model.referenceCounts(ReferenceKind.TYPE).unresolved(),
                "the references to a type that were not resolved");
    }
}
