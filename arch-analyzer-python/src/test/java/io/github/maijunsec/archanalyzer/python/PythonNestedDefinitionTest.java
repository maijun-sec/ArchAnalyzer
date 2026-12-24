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

/**
 * The name that a definition binds was not a name of the body.
 *
 * <p>A body may declare a class or a function of its own, and the
 * declaration binds its name in the body that holds it: "class Inner: ..."
 * binds the name "Inner" in the body, and so does "def helper(): ...". The
 * extractor walked past the declaration and left the name out of the scope
 * of the body, and the frontend looked the name up among the classes of the
 * project: a class of the project that carries the same simple name is a
 * different class, and the member that the class holds is not the member
 * that the body holds.
 *
 * <p>The name of a class is still the name of a class when the body does not
 * declare it: a body that reads the name of a class reaches the class.
 */
class PythonNestedDefinitionTest {

    /** The sample: the orders of the shop. */
    private static final Path SAMPLE = Path.of("src", "test", "resources", "nesteddef");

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
    @DisplayName("the name that a class of a body binds is not the name of a class of the project")
    void theNameThatAClassOfABodyBindsIsALocalVariable() {
        SystemModel model = model();

        // "c.label()" is a call of a member of the class that the body
        // declares: the model holds no type for the name, and the call
        // reaches nothing the model holds, which is a limit of the language
        // and not a gap in the model.
        assertEquals(List.of(), model.unresolvedSamples().stream()
                .filter(gap -> gap.kind() == ReferenceKind.CALL
                        || gap.kind() == ReferenceKind.FIELD)
                .map(gap -> gap.symbol())
                .toList());
    }

    @Test
    @DisplayName("the member of the class of the project is not reached by the body")
    void theMemberOfTheClassOfTheProjectIsNotReachedByTheBody() {
        SystemModel model = model();

        // "c.label()" in the body that declares a class of the same name
        // is a call of the member of the class of the body: the model
        // holds no member of it, and the member of the class of the project
        // is a member of another class.
        BehaviouralNode amount = member(model, "shop.c", "amount");
        BehaviouralNode helper = freeFunction(model, "helper");
        assertEquals(0, edgesBetween(model, RelationKind.CALL,
                helper.fqn(), amount.fqn()));
        assertEquals(0, edgesBetween(model, RelationKind.REFER,
                helper.fqn(), "shop.c"));
    }

    @Test
    @DisplayName("the name of a class is still the name of a class")
    void theNameOfAClassIsStillTheNameOfAClass() {
        SystemModel model = model();

        // "c.amount()" in the body that declares no class of that name is
        // a call of the member of the class of the project.
        BehaviouralNode amount = member(model, "shop.c", "amount");
        BehaviouralNode classValue = freeFunction(model, "class_value");
        assertEquals(1, edgesBetween(model, RelationKind.CALL,
                classValue.fqn(), amount.fqn()));
    }

    @Test
    @DisplayName("the name that a body binds is not looked up among the classes of the project")
    void theNameThatABodyBindsIsNotLookedUpAmongTheClasses() {
        SystemModel model = model();

        // "c.label()" and "c.amount()" reach the class that the body of
        // "helper" declares: the class is a type of the model, and the
        // members of it are members of the model. The call of "d()" reaches
        // the definition that the body of "local" declares - it is a member
        // of the model - and the call of "class_value" reaches the class of
        // the project.
        assertEquals(4, model.referenceCounts(ReferenceKind.CALL).total());
    }
}
