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
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Tests for the owner of an access or of a call.
 *
 * <p>An object of the standard library, as a list, is not part of the model of
 * the project. A call that is made on one of them is not a reference the model
 * could not resolve: it is a reference to something the model was never meant
 * to hold. Such a reference leaves the completeness of the model alone.
 *
 * <p>An owner that nothing is known about is a third matter. Python does
 * not say what the type of an object is unless the source annotates it, so
 * the frontend cannot tell an undeclared attribute of the project from an
 * attribute of a third party package. Neither of them is a gap in the model:
 * counting them as one would report every unannotated parameter of every
 * method as a missing type and drive the completeness of the model to zero.
 *
 * <p>An attribute that the model does not hold is a fourth matter. The owner
 * of the access is a type of the project, so the frontend looked for the
 * attribute in it and did not find it. An attribute that the class reads and
 * never writes is created at run time - by a library, by a helper that
 * builds the class, or by a base class that the model does not hold - and
 * the class holds it all the same, so the model holds it too. An attribute
 * of another object is another thing: the model holds no such attribute, and
 * the frontend says that the name is not one of the attributes of the
 * project and not that anything is wrong.
 */
class PythonBuiltinOwnerTest {

    private static final Path BUILTINS = Path.of("src", "test", "resources", "builtins");
    private static final Path UNKNOWN = Path.of("src", "test", "resources", "unknown");

    private SystemModel model(Path root) {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(root)));
    }

    @Test
    @DisplayName("a container of the standard library is not a gap in the model")
    void theBuiltinContainersAreNotGaps() {
        SystemModel model = model(BUILTINS);

        // The three annotations of the project and the six attribute
        // accesses that bind to an attribute of the model are the only
        // references the sample holds. Every call of the sample is made on a
        // container of the standard library, and a call on it is not an
        // attempt against the project at all.
        assertEquals(9, model.totalReferences());
        assertEquals(0, model.unresolvedReferences());
        assertEquals(1.0, model.resolutionRatio(), 1e-9);

        // The call of a builtin container is not a call of the model.
        assertEquals(0, model.referenceCounts(ReferenceKind.CALL).total());
        assertEquals(0, model.relations().stream()
                .filter(relation -> relation.kind() == RelationKind.CALL)
                .count());

        // The containers are still attributes of the class: they are part of
        // the state of the class, and the model holds them.
        TypeNode basket = model.typeByFqn("_root.Basket").orElseThrow();
        assertEquals(List.of("items", "known"), basket.fields().stream()
                .map(StructuralNode::simpleName).toList());
    }

    @Test
    @DisplayName("an owner that nothing is known about is not a gap in the model")
    void anUnknownOwnerIsNotAGap() {
        SystemModel model = model(UNKNOWN);

        // The sample holds one call, and it is made on an object the project
        // says nothing about. The call cannot be linked, and it is not
        // counted: a limit of the language is not a gap in the model.
        assertEquals(0, model.referenceCounts(ReferenceKind.CALL).total());

        // The call is not a call of the model either.
        assertEquals(0, model.relations().stream()
                .filter(relation -> relation.kind() == RelationKind.CALL)
                .count());

        // The two reads are the reads of an attribute that the class holds
        // at run time: the class never writes it, and the model holds it
        // all the same. The reads are resolved, and the sample holds no gap.
        assertEquals(2, model.referenceCounts(ReferenceKind.FIELD).total());
        assertEquals(0, model.referenceCounts(ReferenceKind.FIELD).unresolved());
        assertEquals(0, model.unresolvedReferences());
        assertEquals(1.0, model.resolutionRatio(), 1e-9);
    }
}
