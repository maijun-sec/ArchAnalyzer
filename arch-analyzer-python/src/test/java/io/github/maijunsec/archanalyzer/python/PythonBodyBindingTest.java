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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The names that a body binds are the truth about them
 *
 * <p>A body binds the names it uses: a parameter, a variable, a class
 * that it declares and a definition that it declares. The body is what
 * says what such a name stands for, and the model has to read it there.
 *
 * <p>The body of a member of a class closes over the names that the
 * bodies that hold it bind: the constructor of the class "Product"
 * writes "Product.ready = False", and the name stands for the class
 * that the body which holds the class declares. The model looked the
 * name up among the classes of the project, and it found either no
 * class at all or a class of another module that carries the same
 * simple name: the attribute was a gap, and the edge that was drawn
 * was a wrong one.
 *
 */
class PythonBodyBindingTest {

    /** The sample: the names that the bodies bind. */
    private static final Path SAMPLE = Path.of("src", "test", "resources",
            "r80bodybind");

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

    private List<String> gaps(SystemModel model) {
        return model.unresolvedSamples().stream()
                .map(gap -> gap.kind() + ":" + gap.symbol())
                .toList();
    }

    @Test
    @DisplayName("the class that the body declares holds the attribute it writes on its name")
    void theClassThatTheBodyDeclaresHoldsTheAttribute() {
        SystemModel model = model();

        // The class "Product" that the body of "build" declares is a type
        // of the model, and the attribute that the constructor writes on
        // the name of the class belongs to it.
        TypeNode product = model.typeByFqn("use.Factory.build.Product")
                .orElseThrow(() -> new AssertionError(
                        "the model holds no class of the body"));
        assertTrue(product.fields().stream()
                        .anyMatch(field -> field.simpleName().equals("ready")),
                "the attributes of the class: " + product.fields());
        assertTrue(hasRelation(model, RelationKind.ACCESS,
                        "use.Factory.build.Product.__init__(0)",
                        "use.Factory.build.Product.ready"),
                "the write of the attribute: " + relations(model));
        assertTrue(hasRelation(model, RelationKind.ACCESS,
                        "use.Factory.build.Product.is_ready(0)",
                        "use.Factory.build.Product.ready"),
                "the read of the attribute: " + relations(model));
        assertEquals(List.of(), gaps(model), "gaps: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the class that the body declares shadows the class of the project of the same name")
    void theClassThatTheBodyDeclaresShadowsTheClassOfTheProject() {
        SystemModel model = model();

        // The module "base" declares a class "Product" as well, and it
        // carries an attribute "ready": the write of the constructor of
        // the class that the body declares belongs to that class, and to
        // no other one.
        assertFalse(hasRelation(model, RelationKind.ACCESS,
                        "use.Factory.build.Product.__init__(0)",
                        "base.Product.ready"),
                "the write of the attribute: " + relations(model));
        assertFalse(hasRelation(model, RelationKind.ACCESS,
                        "use.Factory.build.Product.is_ready(0)",
                        "base.Product.ready"),
                "the read of the attribute: " + relations(model));
    }
}
