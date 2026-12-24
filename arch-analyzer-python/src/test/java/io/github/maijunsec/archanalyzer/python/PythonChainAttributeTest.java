/*
 * Copyright (c) 2026 maijun
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to
 * deal in the Software without restriction, including without limitation the
 * rights to use, copy, modify, merge, publish, distribute, sublicense, and/or
 * sell copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 * THE SOFTWARE.
 */
package io.github.maijunsec.archanalyzer.python;

import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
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
 * The chain of a call holds what the attribute behind the call holds.
 *
 * <p>A value may reach an attribute of the result of a call:
 * {@code colours = get_theme().palette} holds what the attribute
 * "palette" of the theme holds, and not what the call returns. The
 * frontend took the name in front of the parenthesis and asked what the
 * call returns, so the variable was given the type of the theme, and the
 * read of {@code colours.reset} was looked up in the wrong type: the
 * model does not hold the attribute of the palette there, and the read
 * was counted as a gap in the model.
 *
 * <p>A loop may go over a literal that the class holds:
 * {@code for attr in self.ATTRS: setattr(self, attr, value)} writes the
 * attributes that the literal names, and the source writes the names
 * down. The frontend did not follow the literal, so it did not know
 * which attributes the class holds, and every read of one of them was
 * counted as a gap in the model.
 */
class PythonChainAttributeTest {

    /** The sample: the chains of the calls and the literals of the classes. */
    private static final Path SAMPLE = Path.of("src", "test", "resources", "chainattr");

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

    private List<String> relations(SystemModel model) {
        return model.relations().stream()
                .map(relation -> relation.kind() + " " + relation.source().fqn()
                        + " -> " + relation.target().fqn())
                .toList();
    }

    @Test
    @DisplayName("the read behind the call reaches the class of the attribute")
    void theReadBehindTheCallReachesTheClassOfTheAttribute() {
        SystemModel model = model();

        // "get_theme().palette" holds a palette, and the read of
        // "colours.reset" reaches the attribute of the palette.
        assertTrue(hasRelation(model, RelationKind.ACCESS,
                        "shop.reader::show(1)", "shop.Palette.reset"),
                "the read of the palette: " + relations(model));
    }

    @Test
    @DisplayName("the read of the chain reaches the class of the attribute")
    void theReadOfTheChainReachesTheClassOfTheAttribute() {
        SystemModel model = model();

        // "get_theme().palette.reset" reads the attribute of the palette,
        // and the read reaches it.
        assertTrue(hasRelation(model, RelationKind.ACCESS,
                        "shop.reader::show_inline(1)", "shop.Palette.reset"),
                "the read of the chain: " + relations(model));
    }

    @Test
    @DisplayName("the call of the chain reaches the function it calls")
    void theCallOfTheChainReachesTheFunctionItCalls() {
        SystemModel model = model();

        // The call of the chain is the call of "get_theme".
        assertTrue(hasRelation(model, RelationKind.CALL,
                        "shop.reader::show(1)", "shop.theme::get_theme(0)"),
                "the call of the chain: " + relations(model));
    }

    @Test
    @DisplayName("the class holds the attributes that the loop writes by their names")
    void theClassHoldsTheAttributesThatTheLoopWritesByTheirNames() {
        SystemModel model = model();

        // The literal of the class names the attributes that the loop
        // writes, and the class holds them all the same.
        TypeNode option = model.typeByFqn("shop.Option").orElseThrow();
        for (String name : List.of("action", "const", "callback")) {
            assertTrue(option.fields().stream()
                            .anyMatch(field -> field.simpleName().equals(name)),
                    "the attribute " + name + " of the option: "
                            + option.fields());
        }
    }

    @Test
    @DisplayName("the read of an attribute that the loop wrote reaches the class")
    void theReadOfAnAttributeThatTheLoopWroteReachesTheClass() {
        SystemModel model = model();

        // "self.const" and "self.callback" are attributes of the option,
        // and the reads reach them.
        assertTrue(hasRelation(model, RelationKind.ACCESS,
                        "shop.Option.check(0)", "shop.Option.const"),
                "the read of the constant: " + relations(model));
        assertTrue(hasRelation(model, RelationKind.ACCESS,
                        "shop.Option.check(0)", "shop.Option.callback"),
                "the read of the callback: " + relations(model));
    }

    @Test
    @DisplayName("the class holds the attributes that the method writes on the instance it builds")
    void theClassHoldsTheAttributesThatTheMethodWritesOnTheInstanceItBuilds() {
        SystemModel model = model();

        // "__new__" builds the object that it hands back, and the factory
        // builds the object of the class: the attributes written on them
        // are the instance attributes of the class.
        TypeNode zone = model.typeByFqn("shop.Zone").orElseThrow();
        for (String name : List.of("_key", "_file")) {
            assertTrue(zone.fields().stream()
                            .anyMatch(field -> field.simpleName().equals(name)),
                    "the attribute " + name + " of the zone: "
                            + zone.fields());
        }
    }

    @Test
    @DisplayName("the sample holds no gap at all")
    void theSampleHoldsNoGapAtAll() {
        SystemModel model = model();

        assertEquals(0, model.unresolvedReferences(),
                "unresolved: " + model.unresolvedSamples());
    }
}
