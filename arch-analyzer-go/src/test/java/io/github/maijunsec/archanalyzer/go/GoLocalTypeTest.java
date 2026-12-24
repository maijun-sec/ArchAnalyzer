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

package io.github.maijunsec.archanalyzer.go;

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
 * The type of a local variable that was given a value instead of a type.
 *
 * <p>Go writes the type of a local down in two idiomatic shapes: the
 * address of a composite literal, {@code x := &T{}}, and the conversion
 * {@code x := new(T)}. Both name their type, so the local has one, and every
 * access and every call that goes through it can be resolved.
 */
class GoLocalTypeTest {

    private static final Path IDIOMS = Path.of("src", "test", "resources", "idioms");

    private SystemModel model() {
        return new GoFrontend().parse(ParseRequest.ofSources(List.of(IDIOMS)));
    }

    @Test
    @DisplayName("a local that takes the address of a literal has the type of the literal")
    void theAddressOfALiteralGivesTheType() {
        SystemModel model = model();
        assertTrue(hasRelation(model, RelationKind.ACCESS,
                        "idioms.TotalOf(0)", "idioms.Counter.total"),
                "the read of the field through the local is missing");
    }

    @Test
    @DisplayName("a local that is built with new has the type it names")
    void newGivesTheType() {
        SystemModel model = model();
        assertTrue(hasRelation(model, RelationKind.ACCESS,
                        "idioms.TotalOfNew(0)", "idioms.Counter.total"),
                "the read of the field through the local is missing");
    }

    @Test
    @DisplayName("a call through such a local reaches the method of the type")
    void theCallThroughTheLocalIsResolved() {
        SystemModel model = model();
        assertTrue(hasRelation(model, RelationKind.CALL,
                        "idioms.AddTo(0)", "idioms.Counter.Add(1)"),
                "the call through the local is missing");
    }

    @Test
    @DisplayName("nothing of the sample is left unresolved")
    void nothingIsUnresolved() {
        SystemModel model = model();
        assertEquals(0, model.unresolvedReferences(),
                "unresolved: " + model.unresolvedSamples());
        assertEquals(1.0, model.resolutionRatio(), 1e-9);
    }

    /** Whether the model holds an edge of a kind between two entities. */
    private static boolean hasRelation(SystemModel model,
                                       RelationKind kind,
                                       String source,
                                       String target) {
        for (Relation relation : model.relations()) {
            if (relation.kind() == kind
                    && relation.source().fqn().equals(source)
                    && relation.target().fqn().equals(target)) {
                return true;
            }
        }
        return false;
    }
}
