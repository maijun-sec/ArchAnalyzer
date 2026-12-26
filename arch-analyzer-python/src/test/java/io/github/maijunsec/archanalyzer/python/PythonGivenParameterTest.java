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
 * A parameter may hold what another parameter holds
 *
 * <p>A call site says what the parameter it fills holds, and a member may
 * hand that parameter on to another member: "setup(opener)" gives the
 * parameter "opener" the type of the holder, and "mock.add_parent(opener)"
 * gives the parameter "parent" of "add_parent" the same type. The
 * extractor gathered the types of the call sites before the parameters had
 * their types, so the second member knew nothing, and the attribute that
 * the member writes on its parameter was no attribute of the type.
 *
 */
class PythonGivenParameterTest {

    /** The sample: a parameter that hands its type on to another one. */
    private static final Path SAMPLE = Path.of("src", "test", "resources",
            "r86paramprop");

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
    @DisplayName("a parameter that hands its type on to another one gives the attribute of it")
    void aParameterThatHandsItsTypeOnToAnotherOneGivesTheAttributeOfIt() {
        SystemModel model = model();

        // The attribute that the member writes on its parameter is an
        // attribute of the type of the parameter, and the type of the
        // parameter is the type that the call sites gave it.
        assertTrue(hasRelation(model, RelationKind.ACCESS,
                        "pkg.Runner.run(0)", "pkg.Holder.calls"),
                "the attribute that the member writes on its parameter is not one of the model");

        assertEquals(List.of(), model.unresolvedSamples().stream()
                .map(gap -> gap.kind() + ":" + gap.symbol()).toList(),
                "gaps: " + model.unresolvedSamples());
    }
}
