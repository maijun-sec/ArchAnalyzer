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
 * A call of an attribute that the language writes was counted as a gap.
 *
 * <p>Python writes a few attributes on every object:
 * "self.__class__(...)" builds an object of the class of the receiver, and
 * "self.__getattribute__(\"name\")" reads an attribute the way the
 * language does it. The frontend looked the name up among the members of
 * the class, found none, and counted the call as a gap in the model.
 *
 * <p>The model does not miss them: the project writes neither of them.
 * The call of the class of the receiver reaches the constructor of that
 * class, which the model holds under the name "__init__", and the call of
 * the machinery of the language is not a call of the model at all.
 */
class PythonBuiltinCallTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "dundercall");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the call of an attribute of the language is not a gap")
    void theCallOfAnAttributeOfTheLanguageIsNotAGap() {
        SystemModel model = model();

        // "self.__class__(...)" builds an object of the class of the
        // receiver, and "self.__getattribute__(...)" reads an attribute
        // the way the language does it. The project writes neither of
        // them, so the model does not miss them. The member that no
        // class holds is a gap all the same.
        assertEquals(Set.of("missing"),
                model.unresolvedSamples().stream()
                        .filter(sample -> sample.kind() == ReferenceKind.CALL)
                        .map(sample -> sample.symbol())
                        .collect(Collectors.toSet()));
    }

    @Test
    @DisplayName("the call of the class of the receiver reaches the constructor")
    void theCallOfTheClassOfTheReceiverReachesTheConstructor() {
        SystemModel model = model();

        // "self.__class__(self.total)" builds an order, and the model
        // holds the constructor of the order under the name "__init__".
        TypeNode order = model.typeByFqn("data.Order").orElseThrow();
        BehaviouralNode clone = member(order, "clone");
        BehaviouralNode constructor = member(order, "__init__");
        assertTrue(hasRelation(model, RelationKind.CALL,
                        clone.fqn(), constructor.fqn()),
                "the call of the constructor: " + model.relations());
    }

    @Test
    @DisplayName("the call of the machinery of the language is not counted")
    void theCallOfTheMachineryOfTheLanguageIsNotCounted() {
        SystemModel model = model();

        // The call of "__getattribute__" is a call of the language and
        // not of the model: it is neither resolved nor a gap. The two
        // calls of the model are the one of the constructor and the one
        // of the member that no class holds.
        assertEquals(2, model.referenceCounts(ReferenceKind.CALL).total());
        assertEquals(1, model.referenceCounts(ReferenceKind.CALL).unresolved());
    }

    /** The member of the class that carries the name. */
    private static BehaviouralNode member(TypeNode type, String name) {
        return type.members().stream()
                .filter(member -> member.simpleName().equals(name))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException(
                        "the member " + name + " of " + type.fqn()));
    }

    /** Whether the model holds the relation between the two members. */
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
