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
 * The type arguments of a generic type.
 *
 * <p>A generic type names more than one type: a box of orders names the box
 * and the order it holds. A member that takes one of them depends on both,
 * and the model has to know both of them.
 */
class TypeScriptGenericTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "generics");

    private SystemModel model() {
        return new TypeScriptFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("a member that takes a generic type depends on every type it names")
    void couplesEveryTypeArgument() {
        SystemModel model = model();
        BehaviouralNode describe = member(model, "sample.Report.describe(1)");
        assertEquals(List.of("sample.Box", "sample.Order"),
                List.copyOf(describe.referencedTypes()));
    }

    @Test
    @DisplayName("the edges of the model point at every type the generic names")
    void drawsTheEdges() {
        SystemModel model = model();
        assertTrue(hasRelation(model, RelationKind.REFER,
                "sample.Report.describe(1)", "sample.Box"),
                "the member does not depend on the box: " + model.relations());
        assertTrue(hasRelation(model, RelationKind.REFER,
                "sample.Report.describe(1)", "sample.Order"),
                "the member does not depend on the order: " + model.relations());
    }

    // ---- helpers -------------------------------------------------------------

    private static BehaviouralNode member(SystemModel model, String fqn) {
        for (TypeNode type : model.types()) {
            BehaviouralNode found = type.memberByFqn(fqn);
            if (found != null) {
                return found;
            }
        }
        throw new AssertionError("the model has no member " + fqn);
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
