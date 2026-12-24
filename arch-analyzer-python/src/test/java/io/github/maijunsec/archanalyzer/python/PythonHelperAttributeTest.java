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
 * A helper of the module may give an attribute to a class of the module.
 *
 * <p>A module may hand a class of its own to a helper that gives the
 * class an attribute at run time: {@code defproperty(cls, name, doc)}
 * gives the attribute {@code name} to the class {@code cls}, and the
 * module calls it with {@code defproperty(Node, "name", ...)}. The
 * attribute is a class attribute, and the class holds it all the same.
 *
 * <p>The fact extractor did not follow the helper, so the model held no
 * field for the attribute, and every read of it was a gap of the model.
 *
 * <p>A class may also take its constructor from a function of the module:
 * {@code partialmethod.__new__ = _partial_new}. The function builds the
 * object of the class, and the attributes it writes on the object are the
 * instance attributes of the class.
 */
class PythonHelperAttributeTest {

    /** The sample: the helper that gives an attribute to a class. */
    private static final Path SAMPLE = Path.of("src", "test", "resources", "attrhelper");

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
    @DisplayName("the class holds the attribute that the helper gives it")
    void theClassHoldsTheAttributeThatTheHelperGivesIt() {
        SystemModel model = model();

        // The helper gives the attribute "name" to the class "Node", and
        // the class holds it all the same.
        TypeNode node = model.typeByFqn("shop.Node").orElseThrow();
        assertTrue(node.fields().stream()
                        .anyMatch(field -> field.simpleName().equals("name")),
                "the attributes of the node: " + node.fields());
    }

    @Test
    @DisplayName("the read of the attribute reaches the class")
    void theReadOfTheAttributeReachesTheClass() {
        SystemModel model = model();

        // "self.name" reads the attribute that the helper gave to the
        // class, and the read reaches it.
        assertTrue(hasRelation(model, RelationKind.ACCESS,
                        "shop.Node.label(0)", "shop.Node.name"),
                "the read of the name: " + relations(model));
    }

    @Test
    @DisplayName("the class holds the attributes that its constructor writes")
    void theClassHoldsTheAttributesThatItsConstructorWrites() {
        SystemModel model = model();

        // The class takes its constructor from the function of the module,
        // and the function writes the attributes on the object it builds.
        TypeNode partial = model.typeByFqn("shop.Partial").orElseThrow();
        for (String name : List.of("func", "args", "keywords")) {
            assertTrue(partial.fields().stream()
                            .anyMatch(field -> field.simpleName().equals(name)),
                    "the attribute " + name + " of the partial call: "
                            + partial.fields());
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
