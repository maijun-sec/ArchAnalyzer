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
 * The classes that stand in the same place of the tuple of the bases.
 *
 * <p>A body may build a class at run time: "type(name, bases, ns)" builds
 * one. The bases of that class are put together at run time, and every one
 * of them has, at run time, the members of the other ones. The bases are
 * written as a tuple, and every place of the tuple holds one class. A
 * helper that is called with several classes gives its parameter one class
 * at a time, and the classes it is called with are the bases of classes
 * that are built one after the other: they are not put together with each
 * other.
 */
class PythonRuntimeBasesTest {

    /** The sample: the canvas that closes a shape. */
    private static final Path SAMPLE = Path.of("src", "test", "resources",
            "runtimebases");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    private static TypeNode type(SystemModel model, String fqn) {
        return model.typeByFqn(fqn).orElseThrow(
                () -> new AssertionError("the model holds no type " + fqn));
    }

    private static long edgesBetween(SystemModel model, RelationKind kind,
                                      String sourceFqn, String targetFqn) {
        return model.relations().stream()
                .filter(relation -> relation.kind() == kind)
                .filter(relation -> relation.source().fqn().equals(sourceFqn))
                .filter(relation -> relation.target().fqn().equals(targetFqn))
                .count();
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

    @Test
    @DisplayName("the classes of one place are not put together with each other")
    void theClassesOfOnePlaceAreNotPutTogetherWithEachOther() {
        SystemModel model = model();

        // The helper "build" is called with the circle and with the
        // square, and the class it builds has the shape as its only base.
        // The circle and the square are the bases of two classes that are
        // built one after the other, and they are not put together with
        // each other: the call of the canvas is not the one of the circle.
        BehaviouralNode test = member(model, "gallery.SquareCanvas",
                "test_close");
        BehaviouralNode close = member(model, "gallery.Circle", "close");
        assertEquals(0, edgesBetween(model, RelationKind.CALL,
                test.fqn(), close.fqn()));
    }

    @Test
    @DisplayName("the call of the canvas is a gap of the model")
    void theCallOfTheCanvasIsAGapOfTheModel() {
        SystemModel model = model();

        // The canvas holds no member that closes the shape, and the model
        // says so: the frontend does not say that the circle closes it.
        assertTrue(model.unresolvedSamples().stream()
                .anyMatch(gap -> gap.kind() == ReferenceKind.CALL
                        && gap.symbol().equals("close")
                        && gap.file().endsWith("canvas.py")),
                "the call of the canvas is no gap of the model: "
                        + model.unresolvedSamples());
    }
}
