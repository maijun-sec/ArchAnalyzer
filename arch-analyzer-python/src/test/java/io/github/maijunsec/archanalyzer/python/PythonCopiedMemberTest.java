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
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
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
 * The members that a decorator copies onto the class it decorates
 *
 * <p>A decorator may copy the members of a class onto the class it
 * decorates: "copy_tests(ShopTests)" writes the members of the class it
 * names onto the class it decorates. The class that is decorated holds
 * those members at run time, and the body of a member that is copied runs
 * on the class that is decorated: the member it calls is the one of that
 * class.
 */
class PythonCopiedMemberTest {

    /** The sample: the shop whose tests are copied onto the class of them. */
    private static final Path SAMPLE = Path.of("src", "test", "resources",
            "decorators");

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

    private static long edgesBetween(SystemModel model, RelationKind kind,
                                      String sourceFqn, String targetFqn) {
        return model.relations().stream()
                .filter(relation -> relation.kind() == kind)
                .filter(relation -> relation.source().fqn().equals(sourceFqn))
                .filter(relation -> relation.target().fqn().equals(targetFqn))
                .count();
    }

    @Test
    @DisplayName("the body of a copied member calls the members of the class")
    void theBodyOfACopiedMemberCallsTheMembersOfTheClass() {
        SystemModel model = model();

        // The mixin holds no member that reads the total of the order:
        // the member it calls is the one of the class that the decorator
        // copies it onto.
        BehaviouralNode check = member(model, "_root.ShopTests",
                "check_total");
        BehaviouralNode total = member(model, "_root.OrderTests",
                "total_of");
        assertEquals(1, edgesBetween(model, RelationKind.CALL,
                check.fqn(), total.fqn()));
    }

    @Test
    @DisplayName("the call of a copied member is no gap of the model")
    void theCallOfACopiedMemberIsNoGapOfTheModel() {
        SystemModel model = model();

        // The model holds the member that the body of the mixin calls, and
        // the reading of it is no gap of the model.
        assertTrue(model.unresolvedSamples().stream()
                .noneMatch(gap -> gap.kind() == ReferenceKind.CALL
                        && gap.symbol().equals("total_of")),
                "the call of the mixin is a gap of the model: "
                        + model.unresolvedSamples());
    }
}
