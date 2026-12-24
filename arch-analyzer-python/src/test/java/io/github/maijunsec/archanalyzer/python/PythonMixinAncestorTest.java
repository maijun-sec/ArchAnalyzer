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
 * A member that a mixin reads may be the member of another base class.
 *
 * <p>A mixin names no base class at all: "class ShapeMixin" stands on its
 * own, and the classes that use it name a base class as well:
 * "class Widget(ShapeMixin, thing.Base)". The mixin reads the members of
 * the receiver, and the receiver is a widget at run time, so the members
 * it reads are the ones of the base class the widget names as well.
 *
 * <p>The base class may be one the model does not hold: "thing.Base" is a
 * class of a module outside the project, and the model holds no member of
 * it. The frontend looked for the member among the members of the mixin
 * alone, found none, and counted the access as a gap in the model: the
 * model does not miss the member, because it never held the base class.
 */
class PythonMixinAncestorTest {

    private static final Path MIXIN = Path.of("src", "test", "resources", "mixinbase");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(MIXIN)));
    }

    @Test
    @DisplayName("the member the mixin reads is not a gap")
    void theMemberTheMixinReadsIsNotAGap() {
        SystemModel model = model();

        // "self.label" reads an attribute of the base class the widget
        // names: the model does not hold that base class, so it does not
        // miss the attribute.
        assertEquals(0, model.referenceCounts(ReferenceKind.FIELD).unresolved(),
                "unresolved: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the method the mixin calls is not a gap")
    void theMethodTheMixinCallsIsNotAGap() {
        SystemModel model = model();

        // "self.render()" calls a method of the base class the widget
        // names: the model does not hold that base class, so it does not
        // miss the method. The call on the plain thing is a gap all the
        // same: no class derives from it.
        assertEquals(Set.of("missing"),
                model.unresolvedSamples().stream()
                        .filter(sample -> sample.kind() == ReferenceKind.CALL)
                        .map(sample -> sample.symbol())
                        .collect(Collectors.toSet()));
    }

    @Test
    @DisplayName("the base class the model does not hold is still a gap")
    void theBaseClassTheModelDoesNotHoldIsStillAGap() {
        SystemModel model = model();

        // The model does not hold the base class "thing.Base", and the
        // sample says where the name stands.
        assertEquals(1, model.referenceCounts(ReferenceKind.INHERIT).unresolved(),
                "unresolved: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the widget derives from the mixin")
    void theWidgetDerivesFromTheMixin() {
        SystemModel model = model();

        // The mixin is a class of the project, and the widget derives from
        // it: the model holds the edge between the two.
        TypeNode widget = model.typeByFqn("data.Widget").orElseThrow();
        assertEquals(List.of("data.ShapeMixin"),
                widget.superTypes().stream().map(TypeNode::fqn).toList(),
                "the base classes of the widget");
    }

    @Test
    @DisplayName("the mixin is held and declares the methods it writes")
    void theMixinIsHeldAndDeclaresTheMethodsItWrites() {
        SystemModel model = model();

        // The mixin is a class of the project: it is held, and the methods
        // it writes are members of the model.
        TypeNode mixin = model.typeByFqn("data.ShapeMixin").orElseThrow();
        assertEquals(List.of("paint(0)", "size(0)"),
                mixin.members().stream()
                        .map(member -> member.simpleName()
                                + "(" + member.parameterTypes().size() + ")")
                        .sorted()
                        .toList());
    }
}
