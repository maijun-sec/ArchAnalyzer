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
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A member gives its parameter to an attribute of the receiver
 *
 * <p>A member that writes a parameter to an attribute of the receiver says
 * what the attribute holds: "self.parent = parent" gives the attribute
 * "parent" what the parameter holds. The type of the parameter may be the
 * one that the call sites give it, and the attribute then holds that type.
 * A write that reaches through the attribute lands on the type that the
 * attribute holds: "self.parent.calls = []" writes an attribute of the
 * opener, and the opener holds it all the same.
 *
 * <p>The frontend looked for the type of the attribute in the constructor
 * alone, and a member that is not the constructor said nothing about it.
 */
class PythonHeldAttributeTest {

    /** The sample: a member that gives its parameter to an attribute. */
    private static final Path SAMPLE = Path.of("src", "test", "resources",
            "r87heldattr");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    private boolean hasRelation(SystemModel model, RelationKind kind,
                                String source, String target) {
        for (Relation relation : model.relations()) {
            if (relation.kind() == kind
                    && relation.source().fqn().equals(source)
                    && relation.target().fqn().equals(target)) {
                return true;
            }
        }
        return false;
    }

    @Test
    @DisplayName("a member that gives its parameter to an attribute gives the attribute its type")
    void aMemberThatGivesItsParameterToAnAttributeGivesTheAttributeItsType() {
        SystemModel model = model();

        // The write that reaches through the attribute lands on the type
        // that the attribute holds.
        assertTrue(hasRelation(model, RelationKind.ACCESS,
                        "pkg.MockHandler.add_parent(1)", "pkg.OpenerDirector.calls"),
                "the write that reaches through the attribute does not land on the type of the attribute");

        // The read of the attribute of the opener finds it.
        assertTrue(hasRelation(model, RelationKind.ACCESS,
                        "pkg.use::test_handled(0)", "pkg.OpenerDirector.calls"),
                "the attribute that the member writes through the attribute of the receiver is not one of the model");

        assertEquals(List.of(), model.unresolvedSamples().stream()
                .map(gap -> gap.kind() + ":" + gap.symbol()).toList(),
                "gaps: " + model.unresolvedSamples());
    }
}
