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
 * The factory of the standard library builds a class that derives from tuple.
 *
 * <p>A class may take the class that the factory of the standard library
 * builds as its base: "class Point(namedtuple('Point', 'x y'))". The
 * factory builds a class that derives from "tuple" and that holds one
 * attribute for every name it is given. The frontend read the whole call
 * as the name of the base class, and it held no class of that name: the
 * base class was a gap of the model, and the attributes that the factory
 * names were missing from the class.
 */
class PythonNamedTupleTest {

    /** The sample: the classes that the factory builds. */
    private static final Path SAMPLE = Path.of("src", "test", "resources", "tuplebase");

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

    /** The field of the class that has the given qualified name. */
    private StructuralNode field(SystemModel model, String fqn) {
        for (TypeNode type : model.types()) {
            for (StructuralNode candidate : type.fields()) {
                if (candidate.fqn().equals(fqn)) {
                    return candidate;
                }
            }
        }
        throw new AssertionError("the model holds no field " + fqn);
    }

    @Test
    @DisplayName("the class holds the attributes that the factory names")
    void theClassHoldsTheAttributesThatTheFactoryNames() {
        SystemModel model = model();

        // The factory is given the names "x" and "y", and the class holds
        // an attribute for each of them.
        field(model, "shop.Point.x");
        field(model, "shop.Point.y");
    }

    @Test
    @DisplayName("the read of the attribute that the factory names reaches the class")
    void theReadOfTheAttributeThatTheFactoryNamesReachesTheClass() {
        SystemModel model = model();

        // "self.x" reads the attribute that the factory names, and the read
        // reaches it.
        assertTrue(hasRelation(model, RelationKind.ACCESS,
                        "shop.Point.total(0)", "shop.Point.x"),
                "the read did not reach the attribute: " + relations(model));
    }

    @Test
    @DisplayName("the class that takes the built class as its base holds its attributes")
    void theClassThatTakesTheBuiltClassAsItsBaseHoldsItsAttributes() {
        SystemModel model = model();

        // The module binds the class that the factory builds to the name
        // "Record", and the class that takes that name as its base holds
        // the attributes that the factory names.
        field(model, "shop.Row.name");
        field(model, "shop.Row.value");
        assertTrue(hasRelation(model, RelationKind.ACCESS,
                        "shop.Row.label(0)", "shop.Row.name"),
                "the read did not reach the attribute: " + relations(model));
    }

    @Test
    @DisplayName("the sample holds no gap at all")
    void theSampleHoldsNoGapAtAll() {
        SystemModel model = model();

        assertEquals(0, model.unresolvedReferences(),
                "unresolved: " + model.unresolvedSamples());
    }
}
