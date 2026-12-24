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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A class that another class declares is a class of the project.
 *
 * <p>A class may declare another class inside it: "class Outer: class
 * Inner: ..." makes "Inner" a class, and the name of the class carries the
 * name of the class that declares it. The extractor walked the body of the
 * classes and the body of the functions, and the class it found there was
 * never written down: the model held no class of it, and every call of it
 * and every read of it was a gap of the model.
 *
 * <p>The body of a class sees the classes that it declares, so a class that
 * derives from one of them finds it as well.
 */
class PythonNestedClassTest {

    /** The sample: the orders of the shop. */
    private static final Path SAMPLE = Path.of("src", "test", "resources", "nestedcls");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the sample holds no gap at all")
    void theSampleHoldsNoGapAtAll() {
        SystemModel model = model();

        assertEquals(0, model.unresolvedReferences(),
                "unresolved: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the class that another class declares is a class of the project")
    void theClassThatAnotherClassDeclaresIsAClassOfTheProject() {
        SystemModel model = model();

        // "Order.Line" is a class of the project, and the model holds it
        // under the name of the class that declares it.
        TypeNode line = model.typeByFqn("shop.Order.Line").orElseThrow();
        assertEquals("Order.Line", line.simpleName());
        assertEquals(2, line.members().size(),
                "the members of the line: " + line.members());
    }

    @Test
    @DisplayName("the base that names a class of the body is the class of the body")
    void theBaseThatNamesAClassOfTheBodyIsTheClassOfTheBody() {
        SystemModel model = model();

        // "class BulkLine(Line)" derives from the class that the body of
        // "Order" declares, and the model holds that base.
        assertEquals(0, model.referenceCounts(ReferenceKind.INHERIT).unresolved(),
                "the bases that were not found: "
                        + model.referenceCounts(ReferenceKind.INHERIT));
        TypeNode bulk = model.typeByFqn("shop.Order.BulkLine").orElseThrow();
        assertTrue(bulk.superTypes().stream()
                        .anyMatch(type -> type.fqn().equals("shop.Order.Line")),
                "the base of the bulk line: " + bulk.superTypes());
    }

    @Test
    @DisplayName("the call of the class and the read of it are counted")
    void theCallOfTheClassAndTheReadOfItAreCounted() {
        SystemModel model = model();

        // "self.Line(...)" builds a line, and "Order.Line" reads the class.
        assertEquals(0, model.referenceCounts(ReferenceKind.CALL).unresolved(),
                "the calls that were not found: "
                        + model.referenceCounts(ReferenceKind.CALL));
        assertEquals(0, model.referenceCounts(ReferenceKind.FIELD).unresolved(),
                "the attributes that were not found: "
                        + model.referenceCounts(ReferenceKind.FIELD));
        assertTrue(model.referenceCounts(ReferenceKind.CALL).total() >= 1,
                "the call of the class was not counted: "
                        + model.referenceCounts(ReferenceKind.CALL));
    }
}
