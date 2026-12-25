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
 * The slots of a class may be written as a mapping
 *
 * <p>A class declares its slots as a tuple or as a list, and it may
 * declare them as a mapping as well: "__slots__ = {'power': 'measured
 * in kilowatts'}" declares the attribute "power" and holds its
 * docstring. The extractor did not know the mapping, so the class held
 * no such attribute, and the read of one was a gap of the model.
 *
 */
class PythonSlotsMappingTest {

    /** The sample: the slots of a class, written as a mapping. */
    private static final Path SAMPLE = Path.of("src", "test", "resources",
            "r84slots");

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
    @DisplayName("the slots that a class writes as a mapping are its attributes")
    void theSlotsThatAClassWritesAsAMappingAreItsAttributes() {
        SystemModel model = model();

        // The mapping declares the attribute "power", and the read of
        // it reaches the attribute of the class.
        assertTrue(hasRelation(model, RelationKind.ACCESS,
                        "pkg.Reader.read(0)", "pkg.SlotUser.power"),
                "the slot of the mapping did not become an attribute");

        // The tuple declares the attribute "name" all the same.
        assertTrue(hasRelation(model, RelationKind.ACCESS,
                        "pkg.Reader.read(0)", "pkg.PlainUser.name"),
                "the slot of the tuple did not become an attribute");

        assertEquals(List.of(), model.unresolvedSamples().stream()
                .map(gap -> gap.kind() + ":" + gap.symbol()).toList(),
                "gaps: " + model.unresolvedSamples());
    }
}