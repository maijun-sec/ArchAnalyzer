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
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for the code that runs while an object is built.
 *
 * <p>The body of a constructor is the initialiser blocks of the type and
 * the initialisers of its properties. The code of a delegate runs when the
 * property is read, so it hangs on the accessor of the property.
 *
 * <p>The file stands in the root of the sample, so its types belong to the
 * root package of the model.
 */
class KotlinConstructionTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "construction");

    /** The model of the sample. Reading it again and again is expensive. */
    private static SystemModel model;

    private static synchronized SystemModel model() {
        if (model == null) {
            model = new KotlinFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
        }
        return model;
    }

    @Test
    @DisplayName("the initialiser block of a class is the body of its constructor")
    void resolvesTheInitialiserBlock() {
        SystemModel model = model();
        assertTrue(hasRelation(model, RelationKind.CALL, "_root.Holder.Holder(0)",
                        "_root.Service.start(0)"),
                "the call of the initialiser block is not in the model");
    }

    @Test
    @DisplayName("the initialiser of a property runs while the object is built")
    void resolvesTheInitialiserOfAProperty() {
        SystemModel model = model();
        assertTrue(hasRelation(model, RelationKind.CALL, "_root.Holder.Holder(0)",
                        "_root.Service.Service(0)"),
                "the call of the initialiser of the property is not in the model");
    }

    @Test
    @DisplayName("the code of a delegate runs when the property is read")
    void resolvesTheDelegateOfAProperty() {
        SystemModel model = model();
        assertTrue(hasRelation(model, RelationKind.CALL, "_root.Holder.getLazyService(0)",
                        "_root.Service.Service(0)"),
                "the call of the delegate of the property is not in the model");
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
