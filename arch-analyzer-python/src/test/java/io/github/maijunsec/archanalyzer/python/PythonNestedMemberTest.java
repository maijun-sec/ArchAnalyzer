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
 * A definition that a body declares was not a member of its own.
 *
 * <p>A body may declare a function of its own, and the declaration makes
 * a member of the model: the name of that member carries the name of the
 * member that holds it, so the definition "add_line" of the body of
 * "total" is the member "total.add_line" of the class. The extractor read
 * the body of a member and walked past the definition that the body
 * declares, so the body of the definition was never walked: the calls and
 * the decisions of it were nowhere in the model.
 *
 * <p>The body of a definition closes over the names that the body that
 * holds it binds, and the lines of a definition belong to the definition
 * and not to the member that holds it: every line of the file is counted
 * once.
 */
class PythonNestedMemberTest {

    /** The sample: the orders of the shop. */
    private static final Path SAMPLE = Path.of("src", "test", "resources", "nestedmember");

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
    @DisplayName("a definition that the body of a method declares is a member of the class")
    void aDefinitionOfTheBodyOfAMethodIsAMemberOfTheClass() {
        SystemModel model = model();

        // The definition "add_line" of the body of "total" is the member
        // "total.add_line" of the class, and it carries the lines of its
        // own.
        BehaviouralNode addLine = member(model, "shop.Order", "total.add_line");
        assertEquals(4, addLine.loc());
        assertEquals(2, addLine.cyclomaticComplexity());
    }

    @Test
    @DisplayName("the body of a definition is walked and its calls are calls of it")
    void theBodyOfADefinitionIsWalked() {
        SystemModel model = model();

        // "tax()" stands in the body of the definition, and the call is a
        // call of the definition and not of the member that holds it.
        BehaviouralNode addLine = member(model, "shop.Order", "total.add_line");
        BehaviouralNode tax = freeFunction(model, "tax");
        assertEquals(1, edgesBetween(model, RelationKind.CALL,
                addLine.fqn(), tax.fqn()));
    }

    @Test
    @DisplayName("the call of a definition reaches the member that is")
    void theCallOfADefinitionReachesTheMemberThatIs() {
        SystemModel model = model();

        // "add_line(10)" reaches the member of the definition and not a
        // function of the module that carries the same name.
        BehaviouralNode total = member(model, "shop.Order", "total");
        BehaviouralNode addLine = member(model, "shop.Order", "total.add_line");
        assertEquals(1, edgesBetween(model, RelationKind.CALL,
                total.fqn(), addLine.fqn()));
    }

    @Test
    @DisplayName("a definition that the body of a function declares is a function of the module")
    void aDefinitionOfTheBodyOfAFunctionIsAFunctionOfTheModule() {
        SystemModel model = model();

        // The definition "inner" of the body of "helper" is the function
        // "helper.inner" of the module, and the call of it reaches it.
        BehaviouralNode helper = freeFunction(model, "helper");
        BehaviouralNode inner = freeFunction(model, "helper.inner");
        assertEquals(1, edgesBetween(model, RelationKind.CALL,
                helper.fqn(), inner.fqn()));
    }

    @Test
    @DisplayName("the lines of a definition are counted once")
    void theLinesOfADefinitionAreCountedOnce() {
        SystemModel model = model();

        // The lines of the definition belong to the definition and not to
        // the member that holds it.
        BehaviouralNode total = member(model, "shop.Order", "total");
        BehaviouralNode addLine = member(model, "shop.Order", "total.add_line");
        assertEquals(11, total.loc());
        assertEquals(15, total.loc() + addLine.loc());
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
