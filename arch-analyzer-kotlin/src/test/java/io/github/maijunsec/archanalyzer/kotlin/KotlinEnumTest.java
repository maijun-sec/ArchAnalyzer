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

package io.github.maijunsec.archanalyzer.kotlin;

import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeKind;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for the entries of an enum.
 *
 * <p>An entry of an enum is a constant of the enum. The language has no
 * class behind it, so the model holds no type for it and no constructor
 * either.
 *
 * <p>The file stands in the root of the sample, so its types belong to the
 * root package of the model.
 */
class KotlinEnumTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "enums");

    /** The model of the sample. Reading it again and again is expensive. */
    private static SystemModel model;

    private static synchronized SystemModel model() {
        if (model == null) {
            model = new KotlinFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
        }
        return model;
    }

    @Test
    @DisplayName("the enum of the sample is a type of the model")
    void keepsTheEnum() {
        SystemModel model = model();
        assertTrue(model.typeByFqn("_root.Color").isPresent(), "the enum is not in the model");
        assertEquals(TypeKind.ENUM, model.typeByFqn("_root.Color").orElseThrow().kind());
    }

    @Test
    @DisplayName("the entries of the enum are constants of it")
    void keepsTheEntriesAsConstants() {
        SystemModel model = model();
        List<String> names = model.typeByFqn("_root.Color").orElseThrow().fields().stream()
                .map(StructuralNode::simpleName).toList();
        assertEquals(List.of("RED", "GREEN", "BLUE"), names);
    }

    @Test
    @DisplayName("the entries of the enum are no types of the model")
    void holdsNoTypeForTheEntries() {
        SystemModel model = model();
        assertTrue(model.typeByFqn("_root.Color.RED").isEmpty(), "an entry became a type");
        assertTrue(model.typeByFqn("_root.Color.GREEN").isEmpty(), "an entry became a type");
        // The enum is the only type of the sample: the entries do not add
        // any, and the constructor that the compiler writes for them does
        // not either.
        assertEquals(1, model.types().size(),
                "the model holds " + model.types().stream()
                        .map(t -> t.fqn()).toList());
    }

    @Test
    @DisplayName("the entries of the enum hold no constructor")
    void holdsNoConstructorForTheEntries() {
        SystemModel model = model();
        // The enum is created through its entries, so it has no constructor
        // of its own, and the entries have none either: the language has
        // no class behind them.
        for (TypeNode type : model.types()) {
            assertNull(type.memberByFqn(type.fqn() + ".RED(0)"), "an entry got a constructor");
        }
        assertTrue(model.typeByFqn("_root.Color").orElseThrow().members().isEmpty(),
                "the enum has members of its own");
    }
}
