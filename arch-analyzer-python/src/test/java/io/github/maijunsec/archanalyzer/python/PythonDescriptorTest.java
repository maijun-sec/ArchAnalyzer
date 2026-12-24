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
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The value of a descriptor was taken for the descriptor itself.
 *
 * <p>A class may keep a descriptor as the value of one of its attributes:
 * "pattern = _Pattern" makes the attribute hold the pattern that the
 * "__get__" of the descriptor builds, and not the descriptor. The frontend
 * took the type of the attribute for the type of its value, and the call on
 * the attribute - "self.pattern.replace(text)" - was a call of a member that
 * the descriptor does not have. The call was then a gap in the model, and the
 * model does not miss it: the model holds no member of the value that the
 * descriptor builds.
 */
class PythonDescriptorTest {

    /** The sample: the templates of the shop. */
    private static final Path SAMPLE = Path.of("src", "test", "resources", "descriptor");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the value of a descriptor is not a gap in the model")
    void theValueOfADescriptorIsNotAGapInTheModel() {
        SystemModel model = model();

        assertEquals(0, model.unresolvedReferences(),
                "unresolved: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the model holds the descriptor and the attribute that holds it")
    void theModelHoldsTheDescriptorAndTheAttributeThatHoldsIt() {
        SystemModel model = model();

        // The class of the descriptor is a class of the project, and it holds
        // the "__get__" that makes it one.
        assertTrue(hasMember(model, "Pattern", "__get__"),
                "the descriptor: " + model.types());
        // The attribute that holds the descriptor is an attribute of the
        // class that declares it.
        assertTrue(hasField(model, "Template", "pattern"),
                "the attribute: " + model.types());
    }

    /** Whether a class of the project holds a member of that name. */
    private boolean hasMember(SystemModel model, String type, String member) {
        for (TypeNode candidate : model.types()) {
            if (!candidate.simpleName().equals(type)) {
                continue;
            }
            for (BehaviouralNode held : candidate.members()) {
                if (held.simpleName().equals(member)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Whether a class of the project holds an attribute of that name. */
    private boolean hasField(SystemModel model, String type, String field) {
        for (TypeNode candidate : model.types()) {
            if (!candidate.simpleName().equals(type)) {
                continue;
            }
            for (StructuralNode held : candidate.fields()) {
                if (held.simpleName().equals(field)) {
                    return true;
                }
            }
        }
        return false;
    }
}
