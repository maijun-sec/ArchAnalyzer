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
import io.github.maijunsec.archanalyzer.core.model.ReferenceKind;
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The call of the constructor of the language on a class was counted as a
 * gap in the model.
 *
 * <p>"__new__" is the constructor of a class in the language:
 * "Marker.__new__(Marker)" builds an object of the class, and the model
 * holds the class. The frontend looked the name up among the members of
 * the class, found none, and counted the call as a gap in the model - and
 * the model does not miss it: the project writes no "__new__", and the
 * model holds the constructor of the class under the name "__init__".
 */
class PythonConstructorOnClassTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "newonclass");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the call of the constructor of the language on a class is not a gap")
    void theCallOfTheConstructorOfTheLanguageOnAClassIsNotAGap() {
        SystemModel model = model();

        // The class "Marker" declares no "__new__", and the call is not a
        // gap in the model all the same.
        assertEquals(Set.of(),
                model.unresolvedSamples().stream()
                        .filter(sample -> sample.kind() == ReferenceKind.CALL)
                        .map(sample -> sample.symbol())
                        .collect(Collectors.toSet()));
    }

    @Test
    @DisplayName("the call of the constructor of the language reaches the constructor")
    void theCallOfTheConstructorOfTheLanguageReachesTheConstructor() {
        SystemModel model = model();

        // The model holds the constructor of the marker under the name
        // "__init__", and the call reaches it.
        TypeNode marker = model.typesBySimpleName("Marker").stream()
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("the class Marker"));
        BehaviouralNode constructor = marker.members().stream()
                .filter(member -> member.isConstructor())
                .findFirst()
                .orElseThrow(() -> new IllegalStateException(
                        "the constructor of " + marker.fqn()));
        boolean called = false;
        for (Relation relation : model.relations()) {
            if (relation.kind() == RelationKind.CALL
                    && relation.target().fqn().equals(constructor.fqn())) {
                called = true;
            }
        }
        assertTrue(called, "the call of the constructor: " + model.relations());
    }
}
