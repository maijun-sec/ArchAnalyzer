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
 * An attribute that the class reads and never writes is an attribute of it.
 *
 * <p>Python creates an attribute when the code writes it, and a class may
 * read an attribute that it never writes: the machinery of a framework, a
 * helper that builds the class, or a base class that the model does not
 * hold writes it at run time. The frontend made a field only of the
 * attributes that the source writes, so the read of such an attribute was
 * reported as a gap of the model, although the class holds the attribute
 * all the same.
 *
 * <p>The read of an attribute of another object is another thing: the model
 * holds no such attribute, and the gap stays a gap.
 */
class PythonReadOnlyAttributeTest {

    /** The sample: the orders of the shop. */
    private static final Path SAMPLE = Path.of("src", "test", "resources", "readonly");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    private StructuralNode field(SystemModel model, String fqn) {
        for (TypeNode candidate : model.types()) {
            for (StructuralNode attribute : candidate.fields()) {
                if (attribute.fqn().equals(fqn)) {
                    return attribute;
                }
            }
        }
        throw new AssertionError("the model holds no field " + fqn);
    }

    @Test
    @DisplayName("the attribute that the class never writes is an attribute of the class")
    void theAttributeThatTheClassNeverWritesIsAnAttributeOfTheClass() {
        SystemModel model = model();

        // "self.tax" is never written in the class, and the class holds it
        // all the same: the model holds the attribute of the instance.
        StructuralNode tax = field(model, "shop.Registry.tax");
        assertFalse(tax.isStatic(),
                "the attribute of the instance is an attribute of the class");
        for (UnresolvedReference gap : model.unresolvedSamples()) {
            assertFalse("tax".equals(gap.symbol()),
                    "the read of the attribute is a gap: "
                            + model.unresolvedSamples());
        }
    }

    @Test
    @DisplayName("the attribute of another object stays a gap")
    void theAttributeOfAnotherObjectStaysAGap() {
        SystemModel model = model();

        // "order.label" reads an attribute of another object: the model
        // holds no such attribute, and the gap stays a gap.
        assertEquals(1, model.referenceCounts(ReferenceKind.FIELD).unresolved());
        assertEquals(List.of("label"), model.unresolvedSamples().stream()
                .map(UnresolvedReference::symbol).toList());
    }
}
