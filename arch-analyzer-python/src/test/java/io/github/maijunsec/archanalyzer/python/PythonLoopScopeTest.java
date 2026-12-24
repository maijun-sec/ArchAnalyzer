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
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import io.github.maijunsec.archanalyzer.core.model.UnresolvedReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * The name that a body binds was read as the name of a class.
 *
 * <p>A body binds the names it uses: a loop binds the name of its target,
 * a comprehension binds the name of its generator, and a lambda binds the
 * names of its parameters. The extractor read the body of the loop and the
 * body of the comprehension and the body of the lambda, but it read
 * neither the target of the loop nor the target of the generator, and it
 * recorded neither the parameters of the lambda: the names the body binds
 * were not in the scope of the member that holds the body. The frontend
 * looked such a name up among the classes of the project, and a class of
 * the project that carries the same simple name is a different class: the
 * call of a member that the class does not hold was reported as a gap of
 * the model, and the member that the class does hold was linked to the body
 * that does not reach it.
 *
 * <p>The name of a class is still the name of a class when the body does
 * not bind it: a body that reads the name of a class reaches the class.
 */
class PythonLoopScopeTest {

    /** The sample: the orders of the shop. */
    private static final Path SAMPLE = Path.of("src", "test", "resources", "loopscope");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    private static BehaviouralNode member(SystemModel model, String typeFqn,
                                          String name) {
        TypeNode type = model.typeByFqn(typeFqn).orElseThrow(
                () -> new AssertionError("the model holds no type " + typeFqn));
        return type.members().stream()
                .filter(member -> member.simpleName().equals(name))
                .findFirst()
                .orElseThrow(() -> new AssertionError(
                        "the member " + name + " of " + typeFqn));
    }

    private static StructuralNode attribute(SystemModel model, String typeFqn,
                                            String name) {
        TypeNode type = model.typeByFqn(typeFqn).orElseThrow(
                () -> new AssertionError("the model holds no type " + typeFqn));
        return type.fields().stream()
                .filter(field -> field.simpleName().equals(name))
                .findFirst()
                .orElseThrow(() -> new AssertionError(
                        "the attribute " + name + " of " + typeFqn));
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

    @Test
    @DisplayName("the name that a loop binds is a local variable")
    void theNameThatALoopBindsIsALocalVariable() {
        SystemModel model = model();

        // "c.missing()" is a call of a member that no class of the project
        // holds, but the object it is made on is a local variable of the
        // body: the model holds no type for it, and the call is not a gap
        // in the model.
        assertEquals(List.of(), model.unresolvedSamples().stream()
                .filter(gap -> gap.kind() == ReferenceKind.CALL
                        || gap.kind() == ReferenceKind.FIELD)
                .map(UnresolvedReference::symbol)
                .toList());
    }

    @Test
    @DisplayName("the attribute of a local variable is not the attribute of the class")
    void theAttributeOfALocalVariableIsNotTheAttributeOfTheClass() {
        SystemModel model = model();

        // "c.amount" reads the attribute of a local variable of the body,
        // and not the attribute of the class that carries the same simple
        // name: the read is not an access of the attribute of the class.
        StructuralNode amount = attribute(model, "shop.c", "amount");
        BehaviouralNode helper = freeFunction(model, "helper");
        assertEquals(0, edgesBetween(model, RelationKind.ACCESS,
                helper.fqn(), amount.fqn()));
    }

    @Test
    @DisplayName("the member of a local variable is not the member of the class")
    void theMemberOfALocalVariableIsNotTheMemberOfTheClass() {
        SystemModel model = model();

        // "c.value()" is a call of a member of the class that carries the
        // same simple name, but the object it is made on is a local
        // variable of the body: the call does not reach the member of the
        // class. The one call that does reach it is the one of the body
        // that does not bind the name.
        BehaviouralNode value = member(model, "shop.c", "value");
        BehaviouralNode helper = freeFunction(model, "helper");
        BehaviouralNode classValue = freeFunction(model, "class_value");
        assertEquals(0, edgesBetween(model, RelationKind.CALL,
                helper.fqn(), value.fqn()));
        assertEquals(1, edgesBetween(model, RelationKind.CALL,
                classValue.fqn(), value.fqn()));
    }

    @Test
    @DisplayName("the name that a comprehension binds is a local variable")
    void theNameThatAComprehensionBindsIsALocalVariable() {
        SystemModel model = model();

        // "c.name" reads an attribute of a local variable of the
        // comprehension: the model holds no type for it, and the read is
        // not a gap in the model.
        for (UnresolvedReference gap : model.unresolvedSamples()) {
            assertFalse("name".equals(gap.symbol()),
                    "the read of the attribute is a gap: "
                            + model.unresolvedSamples());
        }
    }

    @Test
    @DisplayName("the name that a lambda binds is a local variable")
    void theNameThatALambdaBindsIsALocalVariable() {
        SystemModel model = model();

        // "lambda c: c.label" binds the name "c" in the body of the
        // lambda, and the body of the lambda is the body of the member
        // that holds it: the model holds no type for the name, and the
        // read is not a gap in the model.
        for (UnresolvedReference gap : model.unresolvedSamples()) {
            assertFalse("label".equals(gap.symbol()),
                    "the read of the attribute is a gap: "
                            + model.unresolvedSamples());
        }
    }
}
