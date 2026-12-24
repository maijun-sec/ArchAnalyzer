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
 * A class whose base class the model does not hold has an ancestor the model
 * does not hold.
 *
 * <p>A base class may name a class that the project does not hold: the class
 * of a compiled extension of a package of the project is the commonest
 * case. "from lxml import etree" binds the name of a module that has no
 * file of its own, and "class BaseOxmlElement(etree.ElementBase)" derives
 * from a class that no model can hold.
 *
 * <p>The frontend reported the base class as a gap of the model, and it did
 * so rightly: the model does not hold that class. But the members the class
 * inherits were reported as gaps as well, and that is wrong: the model does
 * not hold the base class, so it cannot miss the members of it.
 */
class PythonUnheldBaseTest {

    private static final Path UNHELD = Path.of("src", "test", "resources", "unheldbase");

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
    @DisplayName("the member the class inherits from a base the model does not hold is not a gap")
    void theMemberTheClassInheritsFromABaseTheModelDoesNotHoldIsNotAGap() {
        SystemModel model = model();

        // "holder.value()" calls a member that the class inherits from a
        // base class that no model holds: the model does not miss it.
        assertEquals(Set.of("missing"),
                model.unresolvedSamples().stream()
                        .filter(sample -> sample.kind() == ReferenceKind.CALL)
                        .map(sample -> sample.symbol())
                        .collect(Collectors.toSet()));
    }

    @Test
    @DisplayName("the base class the model does not hold is a gap")
    void theBaseClassTheModelDoesNotHoldIsAGap() {
        SystemModel model = model();

        // The model does not hold the base class "thing.Base", and the
        // sample says where the name stands.
        assertEquals(1, model.referenceCounts(ReferenceKind.INHERIT).unresolved(),
                "unresolved: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the class that derives from a base the model does not hold is held")
    void theClassThatDerivesFromABaseTheModelDoesNotHoldIsHeld() {
        SystemModel model = model();

        // The class "Holder" is a class of the project: it is held, and the
        // method it declares is a member of the model.
        TypeNode holder = model.typeByFqn("_root.Holder").orElseThrow();
        assertEquals(List.of("use(0)"),
                holder.members().stream()
                        .map(member -> member.simpleName()
                                + "(" + member.parameterTypes().size() + ")")
                        .toList());
    }

    @Test
    @DisplayName("the member the class does not declare is a gap")
    void theMemberTheClassDoesNotDeclareIsAGap() {
        SystemModel model = model();

        // "plain.missing()" calls a method that neither the class nor a
        // base class declares: the model misses it.
        assertEquals(1, model.referenceCounts(ReferenceKind.CALL).unresolved(),
                "unresolved: " + model.unresolvedSamples());
    }
}