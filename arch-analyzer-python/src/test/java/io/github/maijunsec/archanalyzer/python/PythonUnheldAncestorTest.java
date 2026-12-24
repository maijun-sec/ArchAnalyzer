/*
 * Copyright (c) 2026 maijun
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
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
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * A member that a class inherits from a base class the model does not hold
 * is not a gap in the model.
 *
 * <p>A class of the project may derive from a class of the standard
 * library, or from a class of a package outside the project: "class Bag
 * (dict)". The model holds the project, not the standard library, so the
 * members of such a base class are not part of it.
 *
 * <p>The frontend used to look for the member among the members of the
 * class alone: "bag.get(\"a\")" calls the method "get" of the
 * dictionary, and the model does not hold it, so the call was counted as a
 * gap in the model. The model does not miss the member: it never held the
 * base class. A class that derives from such a base class, directly or
 * through another class, has the same members to account for.
 *
 * <p>The member is not counted at all: the frontend cannot say whether the
 * base class holds it, so it does not draw an edge, and it does not count
 * the reference as resolved either.
 */
class PythonUnheldAncestorTest {

    private static final Path UNHELD = Path.of("src", "test", "resources", "unheld");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(UNHELD)));
    }

    /** The member of the model that has the given qualified name. */
    private BehaviouralNode member(SystemModel model, String fqn) {
        for (PackageNode pkg : model.packages()) {
            for (BehaviouralNode candidate : pkg.members()) {
                if (candidate.fqn().equals(fqn)) {
                    return candidate;
                }
            }
        }
        throw new AssertionError("the model holds no member " + fqn);
    }

    @Test
    @DisplayName("the member of a base class the model does not hold is not a gap")
    void theMemberOfABaseClassTheModelDoesNotHoldIsNotAGap() {
        SystemModel model = model();

        // "bag.get(\"a\")" calls the method "get" of the dictionary:
        // the model does not hold the dictionary, so the method is not
        // counted as a gap.
        assertEquals(1, model.referenceCounts(ReferenceKind.CALL).unresolved(),
                "unresolved: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the member the class does not declare is a gap")
    void theMemberTheClassDoesNotDeclareIsAGap() {
        SystemModel model = model();

        // "plain.missing()" calls a method that neither the class nor a
        // base class the model holds declares: the model misses it.
        assertEquals(Set.of("missing"),
                model.unresolvedSamples().stream()
                        .filter(sample -> sample.kind() == ReferenceKind.CALL)
                        .map(sample -> sample.symbol())
                        .collect(Collectors.toSet()));
    }

    @Test
    @DisplayName("the class that derives from a base class the model does not hold is held")
    void theClassThatDerivesFromABaseClassTheModelDoesNotHoldIsHeld() {
        SystemModel model = model();

        // The class "Bag" is a class of the project: it is held, and the
        // method it declares is a member of the model.
        TypeNode bag = model.typeByFqn("data.Bag").orElseThrow();
        assertEquals(List.of("put(2)"),
                bag.members().stream()
                        .map(member -> member.simpleName()
                                + "(" + member.parameterTypes().size() + ")")
                        .toList());
    }

    @Test
    @DisplayName("the call of a class that derives from a base class the model does not hold is not counted")
    void theCallOfAClassThatDerivesFromABaseClassTheModelDoesNotHoldIsNotCounted() {
        SystemModel model = model();

        // The body of "use" makes two calls: one on the bag, which the
        // model does not count, and one on the plain thing, which it
        // counts as a gap.
        BehaviouralNode caller = member(model, "data.app::use(2)");
        assertEquals(0, caller.calledMethods().size(),
                "the calls of the body: " + caller.calledMethods());
    }
}