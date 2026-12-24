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
 * Tests for the operator that overloads an operator of the language.
 *
 * <p>An operator call is a binary expression and not a call expression, so
 * the frontend has to read it the way the compiler binds it: the operation
 * itself is bound to the function that carries the operator. The sample of
 * the test holds a class that overloads the addition and a class that adds
 * two of them, the ordinary way and the infix way.
 *
 * <p>The file stands in the root of the sample, so its types belong to the
 * root package of the model.
 */
class KotlinOperatorTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "operators");

    /** The model of the sample. Reading it again and again is expensive. */
    private static SystemModel model;

    private static synchronized SystemModel model() {
        if (model == null) {
            model = new KotlinFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
        }
        return model;
    }

    @Test
    @DisplayName("the operator of a sum reaches the function that carries it")
    void resolvesTheOperator() {
        SystemModel model = model();
        assertTrue(hasRelation(model, RelationKind.CALL, "_root.Wallet.total(0)",
                        "_root.Money.plus(1)"),
                "the operator call does not reach the function that carries it");
    }

    @Test
    @DisplayName("the infix call reaches the function that carries it")
    void resolvesTheInfixCall() {
        SystemModel model = model();
        assertTrue(hasRelation(model, RelationKind.CALL, "_root.Wallet.totalExtra(0)",
                        "_root.Money.plusExtra(1)"),
                "the infix call does not reach the function that carries it");
    }

    @Test
    @DisplayName("the type that carries the operator is coupled to the one that uses it")
    void couplesTheTypesOfTheOperator() {
        SystemModel model = model();
        // The type that carries the operator is one of the types that the
        // member calls into, which is what the fan-out and the fan-in of
        // the model are computed from.
        BehaviouralNode total = model.typeByFqn("_root.Wallet").orElseThrow()
                .memberByFqn("_root.Wallet.total(0)");
        assertTrue(total.calledTypes().contains("_root.Money"),
                "the types that the member calls into are " + total.calledTypes());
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
