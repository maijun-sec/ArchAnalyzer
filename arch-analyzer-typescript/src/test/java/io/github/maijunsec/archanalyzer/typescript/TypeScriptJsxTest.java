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
 * An element of the markup is a call to the component it names.
 *
 * <p>The markup of React is not a call expression, but it is a call: the
 * element {@code <Card order={order} />} builds the component Card. A
 * frontend that does not know it leaves the edges of the model empty, and
 * the measures that are computed over them - the coupling of a type, the
 * members that are not used, the chains of the calls, the envy of the
 * foreign data - say nothing about a project that is written in that
 * markup.
 *
 * <p>The tag names either a type of the project - a component that is a
 * class, which is built by its constructor - or a member of the project - a
 * component that is a function.
 */
class TypeScriptJsxTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "jsx-components");

    private SystemModel model() {
        return new TypeScriptFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("an element that names a class is a call to its constructor")
    void theClassComponentIsBuilt() {
        SystemModel model = model();

        assertTrue(hasRelation(model, RelationKind.CALL,
                        "src.page(0)", "src.components.Card.constructor(1)"),
                "the element of the markup does not build the component");
    }

    @Test
    @DisplayName("the member that builds a component depends on its type")
    void theComponentIsCoupled() {
        SystemModel model = model();

        assertTrue(hasRelation(model, RelationKind.REFER, "src.page(0)", "src.components.Card"),
                "the model does not couple the page to the type of the component");
    }

    @Test
    @DisplayName("an element that names a function is a call to it")
    void theFunctionComponentIsCalled() {
        SystemModel model = model();

        assertTrue(hasRelation(model, RelationKind.CALL, "src.page(0)", "src.components.Badge(1)"),
                "the element of the markup does not call the component");
    }

    @Test
    @DisplayName("the model of a project with markup holds no gap")
    void theModelIsComplete() {
        SystemModel model = model();

        assertEquals(0, model.unresolvedReferences());
        assertEquals(1.0, model.resolutionRatio(), 1e-9);
    }

    // ---- helpers -------------------------------------------------------------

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
