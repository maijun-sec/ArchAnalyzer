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
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.ReferenceKind;
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The name that an import binds to a value of a module was taken for a class
 * of the project that carries the same simple name.
 *
 * <p>"from shop.token import Token" binds the name "Token" to the value that
 * the module "shop.token" holds under that name, and the value is an object,
 * not a class. The frontend looked the name up among the classes of the
 * project, found one that carries the same simple name, and took it: the
 * attribute that is read on the value was then looked for in that class, was
 * not found there, and its absence was counted as a gap in the model - and
 * the model does not miss it: the class of the value holds the member.
 */
class PythonImportedValueTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "importvalue");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the read of the attribute of the imported value is not a gap")
    void theReadOfTheAttributeOfTheImportedValueIsNotAGap() {
        SystemModel model = model();

        // "Token.Text" reads an attribute that the class of the value
        // answers at run time, and the model holds no field for it.
        assertEquals(0, model.referenceCounts(ReferenceKind.FIELD).unresolved(),
                "unresolved fields: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the name is not the class that carries the same simple name")
    void theNameIsNotTheClassThatCarriesTheSameSimpleName() {
        SystemModel model = model();

        // The class "Token" of the module "shop.other" is a different
        // class: the name is bound to the value of another module.
        for (Relation relation : model.relations()) {
            assertFalse("shop.Token".equals(relation.target().fqn()),
                    "a relation to the class of the project: " + relation.kind()
                            + " " + relation.source().fqn() + " -> "
                            + relation.target().fqn());
        }
    }

    @Test
    @DisplayName("the read reaches the class of the value")
    void theReadReachesTheClassOfTheValue() {
        SystemModel model = model();

        // The value is an object of the class "_TokenType", and the read
        // belongs to that class: the dependency on it is recorded.
        boolean read = false;
        for (PackageNode pkg : model.packages()) {
            for (BehaviouralNode member : pkg.members()) {
                if (member.accessesForeignData()
                        .contains("shop._TokenType#Text")) {
                    read = true;
                }
            }
        }
        assertTrue(read, "the read of the class of the value: "
                + model.packages());
    }
}
