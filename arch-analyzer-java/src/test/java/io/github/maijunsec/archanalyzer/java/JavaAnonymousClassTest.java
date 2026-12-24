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
package io.github.maijunsec.archanalyzer.java;

import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.ReferenceKind;
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The field of an anonymous class is not a gap of the model.
 *
 * <p>An anonymous class has no name of its own, and the symbol solver
 * cannot give it one: it reports the type that stands around it as the type
 * that declares the field. The frontend then looked for the name among the
 * attributes of that type, did not find it there, and reported a gap -
 * although the name is declared right there, in the body of the anonymous
 * class the access stands in.
 */
class JavaAnonymousClassTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "anonymous");

    private SystemModel model() {
        return new JavaParserFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the field that an anonymous class declares is not a gap")
    void theFieldOfAnAnonymousClassIsNoGap() {
        SystemModel model = model();

        SystemModel.ReferenceCounts fields = model.referenceCounts(ReferenceKind.FIELD);
        assertEquals(0, fields.unresolved(),
                "the attribute references that were not found");
        assertEquals(0, model.unresolvedReferences(),
                "every reference of the sample was found");
    }

    @Test
    @DisplayName("the field of the type around it is still an attribute with an edge")
    void theFieldOfTheEnclosingTypeIsStillResolved() {
        SystemModel model = model();

        TypeNode counter = model.typeByFqn("com.example.anonymous.Counter").orElseThrow();
        assertEquals(List.of("handed"),
                counter.fields().stream().map(StructuralNode::simpleName).toList());
        // The read of `handed` stands inside the anonymous class, but the
        // attribute belongs to the type that declares the file, and the
        // edge is drawn to it.
        assertTrue(hasRelation(model, RelationKind.ACCESS,
                "com.example.anonymous.Counter.values()",
                "com.example.anonymous.Counter.handed"),
                "the read of the field of the type around it is an access of it");
    }

    // ---- the helpers ---------------------------------------------------------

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
