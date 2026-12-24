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
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A class that a body declares was not a type of the model.
 *
 * <p>A body may declare a class of its own, and the declaration makes a
 * type of the model: the name of that type carries the name of the member
 * that holds it, so the class "Line" that the body of "total" declares is
 * the type "Order.total.Line". The extractor walked past the class that
 * the body declares, so the class was nowhere in the model: the members
 * of it, the calls of them and the complexity of them were all lost.
 *
 * <p>The name of the class is a plain one in the body that declares it,
 * and it shadows the name of a class of the project that carries the same
 * simple name.
 */
class PythonLocalClassTest {

    /** The sample: the orders of the shop. */
    private static final Path SAMPLE = Path.of("src", "test", "resources", "localclass");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    private static TypeNode type(SystemModel model, String fqn) {
        return model.typeByFqn(fqn).orElseThrow(
                () -> new AssertionError("the model holds no type " + fqn));
    }

    private static BehaviouralNode member(SystemModel model, String typeFqn,
                                          String name) {
        TypeNode type = type(model, typeFqn);
        return type.members().stream()
                .filter(member -> member.simpleName().equals(name))
                .findFirst()
                .orElseThrow(() -> new AssertionError(
                        "the member " + name + " of " + typeFqn));
    }

    private static BehaviouralNode freeFunction(SystemModel model, String name) {
        for (PackageNode pkg : model.packages()) {
            for (BehaviouralNode member : pkg.members()) {
                if (member.simpleName().equals(name)) {
                    return member;
                }
            }
        }
        throw new AssertionError("the model holds no free function " + name);
    }

    private static long edgesBetween(SystemModel model, RelationKind kind,
                                      String sourceFqn, String targetFqn) {
        return model.relations().stream()
                .filter(relation -> relation.kind() == kind)
                .filter(relation -> relation.source().fqn().equals(sourceFqn))
                .filter(relation -> relation.target().fqn().equals(targetFqn))
                .count();
    }

    private static boolean reachesType(SystemModel model, String sourceFqn,
                                        String typeFqn) {
        return model.relations().stream()
                .filter(relation -> relation.kind() == RelationKind.REFER)
                .filter(relation -> relation.source().fqn().equals(sourceFqn))
                .anyMatch(relation -> relation.target().fqn().equals(typeFqn));
    }

    @Test
    @DisplayName("a class that the body of a function declares is a type of the model")
    void aClassOfTheBodyOfAFunctionIsAType() {
        SystemModel model = model();

        // The class "Discount" that the body of "make_discount" declares is
        // the type "make_discount.Discount" of the module.
        TypeNode discount = type(model, "shop.orders.make_discount.Discount");
        assertEquals("make_discount.Discount", discount.simpleName());
    }

    @Test
    @DisplayName("a class that the body of a method declares is a type of the model")
    void aClassOfTheBodyOfAMethodIsAType() {
        SystemModel model = model();

        // The class "Line" that the body of "total" declares is the type
        // "Order.total.Line" of the module.
        TypeNode line = type(model, "shop.orders.Order.total.Line");
        assertEquals("Order.total.Line", line.simpleName());
    }

    @Test
    @DisplayName("the members of a class that a body declares are members of it")
    void theMembersOfALocalClassAreMembersOfIt() {
        SystemModel model = model();

        // The method "amount" of the class that the body declares is a
        // member of the class and not of the member that holds it.
        BehaviouralNode amount = member(model, "shop.orders.Order.total.Line", "amount");
        assertEquals(3, amount.loc());
    }

    @Test
    @DisplayName("the call of a class that a body declares reaches its constructor")
    void theCallOfALocalClassReachesItsConstructor() {
        SystemModel model = model();

        // "Line(3)" calls the constructor of the class that the body
        // declares, and the model holds it.
        BehaviouralNode total = member(model, "shop.Order", "total");
        BehaviouralNode constructor = member(model, "shop.orders.Order.total.Line", "__init__");
        assertEquals(1, edgesBetween(model, RelationKind.CALL,
                total.fqn(), constructor.fqn()));
    }

    @Test
    @DisplayName("the call of a member of a class that a body declares reaches it")
    void theCallOfAMemberOfALocalClassReachesIt() {
        SystemModel model = model();

        // "Line(3).amount()" calls the member of the class that the body
        // declares.
        BehaviouralNode total = member(model, "shop.Order", "total");
        BehaviouralNode amount = member(model, "shop.orders.Order.total.Line", "amount");
        assertEquals(1, edgesBetween(model, RelationKind.CALL,
                total.fqn(), amount.fqn()));
    }

    @Test
    @DisplayName("the body of a member reaches the class that it declares")
    void theBodyOfAMemberReachesTheClassThatItDeclares() {
        SystemModel model = model();

        // The name of the class stands for the class in the body that
        // declares it, and the body reaches it.
        BehaviouralNode makeDiscount = freeFunction(model, "make_discount");
        assertTrue(reachesType(model, makeDiscount.fqn(),
                        "shop.orders.make_discount.Discount"),
                "the body did not reach the class that it declares: "
                        + model.relations());
    }

    @Test
    @DisplayName("the lines of a class that a body declares are counted once")
    void theLinesOfALocalClassAreCountedOnce() {
        SystemModel model = model();

        // The lines of the class belong to the class and not to the member
        // that holds it.
        BehaviouralNode makeDiscount = freeFunction(model, "make_discount");
        TypeNode discount = type(model, "shop.orders.make_discount.Discount");
        int classLines = discount.endLine() - discount.startLine() + 1;
        assertEquals(4, makeDiscount.loc());
        assertEquals(10, makeDiscount.loc() + classLines);
    }

    @Test
    @DisplayName("a base that the body writes as an expression is not a gap")
    void aBaseThatIsAnExpressionIsNotAGap() {
        SystemModel model = model();

        // "class Holder(self.theclass)" derives from whatever the receiver
        // holds: the model holds no name for it, and the absence of it
        // from the model is not a gap in the model.
        assertEquals(List.of(), model.unresolvedSamples().stream()
                .filter(gap -> gap.kind() == ReferenceKind.INHERIT)
                .map(gap -> gap.symbol())
                .toList());
    }

    @Test
    @DisplayName("the base class that the same body declares is a type of the model")
    void theBaseClassThatTheBodyDeclaresIsAType() {
        SystemModel model = model();

        // The class "Pair" of the body of "make_pair" derives from the
        // class "Base" that the same body declares, and the model holds
        // the edge between them.
        assertEquals(1, edgesBetween(model, RelationKind.INHERIT,
                "shop.orders.make_pair.Pair", "shop.orders.make_pair.Base"));
    }

    @Test
    @DisplayName("a base that the body binds is no class of the model")
    void aBaseThatTheBodyBindsIsNoClass() {
        SystemModel model = model();

        // The base of the class "Unknown" is the parameter "base" of the
        // body that declares it: the body binds the name, so the model
        // holds no class for it, and the class has no ancestor in the
        // model.
        TypeNode unknown = type(model, "shop.orders.make_unknown.Unknown");
        assertTrue(unknown.superTypes().isEmpty(),
                "the model holds a class for the parameter of the body: "
                        + unknown.superTypes());
    }

    @Test
    @DisplayName("a class that the body of a nested function declares is found in it")
    void aClassOfTheBodyOfANestedFunctionIsFound() {
        SystemModel model = model();

        // The class "Nested" that the body of "build" declares is the
        // type "make_nested.build.Nested" of the module, and the body of
        // the nested function reaches it.
        TypeNode nested = type(model, "shop.orders.make_nested.build.Nested");
        assertEquals("make_nested.build.Nested", nested.simpleName());
        BehaviouralNode build = freeFunction(model, "make_nested.build");
        assertTrue(reachesType(model, build.fqn(), nested.fqn()),
                "the body of the nested function did not reach the class that it "
                        + "declares: " + model.relations());
    }

    @Test
    @DisplayName("the sample holds no gap of the model")
    void theSampleHoldsNoGapOfTheModel() {
        SystemModel model = model();

        // Every call of the sample reaches a member of the model.
        assertEquals(List.of(), model.unresolvedSamples().stream()
                .filter(gap -> gap.kind() == ReferenceKind.CALL
                        || gap.kind() == ReferenceKind.FIELD)
                .map(gap -> gap.symbol())
                .toList());
    }
}
