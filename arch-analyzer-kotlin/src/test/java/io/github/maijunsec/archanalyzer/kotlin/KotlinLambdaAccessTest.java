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
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for the data that a lambda reaches.
 *
 * <p>The compiler binds the references of a lambda whose parameter type is
 * inferred in a slice of its own, and the root binding context does not hold
 * them. The frontend therefore recovers the type of the receiver of the
 * access from the elements of the collection the call walks over, the way
 * the language infers the type of the parameter of the lambda.
 *
 * <p>The file stands in the root of the sample, so its types belong to the
 * root package of the model.
 */
class KotlinLambdaAccessTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "lambda");

    /** The model of the sample. Reading it again and again is expensive. */
    private static SystemModel model;

    private static synchronized SystemModel model() {
        if (model == null) {
            model = new KotlinFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
        }
        return model;
    }

    @Test
    @DisplayName("the attribute that a lambda reads is an access of the member")
    void resolvesTheAccessOfAnInferredLambda() {
        SystemModel model = model();
        assertTrue(hasRelation(model, RelationKind.ACCESS, "_root.Basket.ids(0)", "_root.Item.id"),
                "the read of the attribute inside the lambda is not an access");
    }

    @Test
    @DisplayName("the attribute that a lambda reads is foreign data")
    void countsTheAccessOfAnInferredLambda() {
        SystemModel model = model();
        BehaviouralNode ids = model.typeByFqn("_root.Basket").orElseThrow()
                .memberByFqn("_root.Basket.ids(0)");
        assertTrue(ids.accessesForeignData().contains("_root.Item#id"),
                "the foreign data of the method was " + ids.accessesForeignData());
    }

    @Test
    @DisplayName("the attribute that a lambda reads with a written parameter is an access too")
    void resolvesTheAccessOfAWrittenLambda() {
        SystemModel model = model();
        assertTrue(hasRelation(model, RelationKind.ACCESS, "_root.Basket.names(0)", "_root.Item.name"),
                "the read of the attribute inside the lambda is not an access");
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
