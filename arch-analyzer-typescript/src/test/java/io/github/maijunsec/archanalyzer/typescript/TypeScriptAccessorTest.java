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

package io.github.maijunsec.archanalyzer.typescript;

import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The accessors of a type of TypeScript.
 *
 * <p>An accessor carries the name of the property it serves, and the
 * property is the way the code reaches it. The frontend has to keep that
 * name: a getter that is renamed after its property cannot be found by the
 * code that reads the property, and the read is then a gap in the model that
 * the source does not hold.
 *
 * <p>A getter and a setter of the same property are two members, and the
 * number of their parameters tells them apart.
 */
class TypeScriptAccessorTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "accessors");

    private SystemModel model() {
        return new TypeScriptFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("an accessor keeps the name of the property it serves")
    void keepsTheNameOfTheProperty() {
        TypeNode counter = model().typeByFqn("sample.Counter").orElseThrow();
        assertEquals(List.of("size(0)", "size(1)", "read(0)", "write(1)"),
                counter.members().stream()
                        .map(member -> member.simpleName() + "(" + member.parameterTypes().size() + ")")
                        .toList());
    }

    @Test
    @DisplayName("the getter and the setter are accessors of their type")
    void marksTheAccessors() {
        TypeNode counter = model().typeByFqn("sample.Counter").orElseThrow();
        assertTrue(member(counter, "sample.Counter.size(0)").isAccessor(),
                "the getter is not an accessor");
        assertTrue(member(counter, "sample.Counter.size(1)").isAccessor(),
                "the setter is not an accessor");
    }

    @Test
    @DisplayName("the read and the write of a property reach the accessor that serves it")
    void resolvesTheAccessors() {
        SystemModel model = model();
        // The read of the property reaches the getter.
        assertTrue(hasRelation(model, RelationKind.CALL,
                "sample.Counter.read(0)", "sample.Counter.size(0)"),
                "the read of the property does not reach the getter: " + model.relations());
        // The write of the property reaches the setter.
        assertTrue(hasRelation(model, RelationKind.CALL,
                "sample.Counter.write(1)", "sample.Counter.size(1)"),
                "the write of the property does not reach the setter: " + model.relations());
    }

    @Test
    @DisplayName("the read and the write of an accessor are not a gap in the model")
    void hasNoUnresolvedReference() {
        SystemModel model = model();
        assertEquals(0, model.unresolvedReferences(),
                "the model holds gaps: " + model.unresolvedSamples());
        assertEquals(1.0, model.resolutionRatio(), 1e-9);
    }

    // ---- helpers -------------------------------------------------------------

    private static BehaviouralNode member(TypeNode type, String fqn) {
        BehaviouralNode member = type.memberByFqn(fqn);
        if (member == null) {
            throw new AssertionError("the type " + type.fqn() + " has no member " + fqn);
        }
        return member;
    }

    private static boolean hasRelation(SystemModel model, RelationKind kind,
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
}
