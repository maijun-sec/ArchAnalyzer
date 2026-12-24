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
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The write that names the object it writes on by an attribute
 *
 * <p>A write may name the object it writes on by an attribute:
 * {@code self._policy._now = 1} writes the attribute "_now" on the object
 * that {@code self._policy} holds. The frontend writes the attribute down on
 * the type of that object, and the class that reads the attribute reads one
 * that the model holds.
 *
 * <p>The type of the object is the type of the attribute that holds it, and
 * the constructor that builds the object for a parameter gives the attribute
 * that holds it that type.
 */
class PythonReceiverWriteTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "r89receiver");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the sample holds no gap at all")
    void theSampleHoldsNoGapAtAll() {
        SystemModel model = model();

        // "self._now" is read by the policy, and the jar writes it on the
        // policy: the model holds the attribute.
        assertEquals(0, model.unresolvedReferences(),
                "unresolved: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the write through a receiver lands on the type of the receiver")
    void theWriteThroughAReceiverLandsOnTheTypeOfTheReceiver() {
        SystemModel model = model();

        // "self._policy._now = 1" writes the attribute on the policy that the
        // jar holds, and the class of the policy holds it.
        List<String> attributes = model.typeByFqn("store.DefaultPolicy")
                .orElseThrow().fields().stream()
                .map(field -> field.simpleName())
                .toList();
        assertTrue(attributes.contains("_now"),
                "the attributes of the policy: " + attributes);
    }

    @Test
    @DisplayName("the attribute that holds the receiver knows its type")
    void theAttributeThatHoldsTheReceiverKnowsItsType() {
        SystemModel model = model();

        // The constructor builds the policy for the parameter, and the
        // attribute that holds the policy holds that object.
        String type = model.typeByFqn("store.Jar").orElseThrow()
                .fields().stream()
                .filter(field -> field.simpleName().equals("_policy"))
                .map(field -> field.typeFqn())
                .findFirst()
                .orElse(null);
        assertEquals("store.DefaultPolicy", type,
                "the type of the attribute that holds the policy");
    }

    @Test
    @DisplayName("the call on the receiver reaches the member of the policy")
    void theCallOnTheReceiverReachesTheMemberOfThePolicy() {
        SystemModel model = model();

        // "self._policy.check(item)" calls the member of the policy, and the
        // model holds it.
        assertTrue(hasRelation(model, RelationKind.CALL,
                        "store.Jar.check(1)", "store.Policy.check(1)"),
                "the call did not reach the member of the policy: "
                        + relations(model));
    }

    @Test
    @DisplayName("the member that the built object may not have is not a gap")
    void theMemberThatTheBuiltObjectMayNotHaveIsNotAGap() {
        SystemModel model = model();

        // The caller may hand another policy to the constructor, and that
        // policy may have the member: the model holds no member of it, and
        // its absence is not a gap in the model.
        assertEquals(0, model.referenceCounts(ReferenceKind.CALL).unresolved(),
                "unresolved calls: " + model.unresolvedSamples());
        assertEquals(0, model.referenceCounts(ReferenceKind.FIELD).unresolved(),
                "unresolved fields: " + model.unresolvedSamples());
    }

    /** Whether the model holds the edge. */
    private static boolean hasRelation(SystemModel model,
                                       RelationKind kind,
                                       String source,
                                       String target) {
        for (var relation : model.relations()) {
            if (relation.kind() == kind
                    && relation.source().fqn().equals(source)
                    && relation.target().fqn().equals(target)) {
                return true;
            }
        }
        return false;
    }

    /** The edges of the model. */
    private static List<String> relations(SystemModel model) {
        return model.relations().stream()
                .map(relation -> relation.kind() + " "
                        + relation.source().fqn() + " -> "
                        + relation.target().fqn())
                .toList();
    }
}
