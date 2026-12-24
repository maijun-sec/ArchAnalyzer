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
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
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
import io.github.maijunsec.archanalyzer.core.model.TypeKind;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for the type alias.
 *
 * <p>An alias is not a class of its own: the language gives a second name to
 * a type that already exists. The name the code wrote has to be in the model,
 * and the dependency of the code on the type the alias names has to be there
 * as well.
 *
 * <p>The file stands in the root of the sample, so its types belong to the
 * root package of the model.
 */
class KotlinTypeAliasTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "aliases");

    /** The model of the sample. Reading it again and again is expensive. */
    private static SystemModel model;

    private static synchronized SystemModel model() {
        if (model == null) {
            model = new KotlinFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
        }
        return model;
    }

    @Test
    @DisplayName("the alias of the sample is a type of the model")
    void keepsTheAlias() {
        SystemModel model = model();
        assertTrue(model.typeByFqn("_root.OrderAlias").isPresent(), "the alias is not in the model");
        assertEquals(TypeKind.ALIAS, model.typeByFqn("_root.OrderAlias").orElseThrow().kind());
    }

    @Test
    @DisplayName("the alias names the type it was written for")
    void recordsTheTargetOfTheAlias() {
        SystemModel model = model();
        assertTrue(hasRelation(model, RelationKind.REFER, "_root.OrderAlias", "_root.Order"),
                "the alias does not refer to the type it names");
    }

    @Test
    @DisplayName("the alias holds no member of its own")
    void holdsNoMemberOfItsOwn() {
        SystemModel model = model();
        TypeNode alias = model.typeByFqn("_root.OrderAlias").orElseThrow();
        assertTrue(alias.members().isEmpty(), "the alias has members of its own");
        assertTrue(alias.fields().isEmpty(), "the alias has fields of its own");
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
