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
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * An assignment that binds several names at once declares them all.
 *
 * <p>An assignment may bind more than one name: "S, T = ' \t'" binds the
 * names "S" and "T", and the class that holds the assignment holds an
 * attribute for each of them. The fact extractor read only the targets
 * that are a plain name, so the model held no field for "S" and every read
 * of it was a gap of the model.
 */
class PythonTupleAssignTest {

    /** The sample: the class whose attributes an assignment binds at once. */
    private static final Path SAMPLE = Path.of("src", "test", "resources", "tupleassign");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    /** The field of the model that has the given qualified name. */
    private StructuralNode field(SystemModel model, String fqn) {
        for (TypeNode type : model.types()) {
            for (StructuralNode candidate : type.fields()) {
                if (candidate.fqn().equals(fqn)) {
                    return candidate;
                }
            }
        }
        throw new AssertionError("the model holds no field " + fqn);
    }

    @Test
    @DisplayName("the class holds the attributes that the assignment binds at once")
    void theClassHoldsTheAttributesThatTheAssignmentBindsAtOnce() {
        SystemModel model = model();

        // The assignment binds the names "S" and "T", and the class holds
        // an attribute for each of them.
        field(model, "shop.Whitespace.S");
        field(model, "shop.Whitespace.T");
    }

    @Test
    @DisplayName("the sample holds no gap at all")
    void theSampleHoldsNoGapAtAll() {
        SystemModel model = model();

        assertEquals(0, model.unresolvedReferences(),
                "unresolved: " + model.unresolvedSamples());
    }
}
