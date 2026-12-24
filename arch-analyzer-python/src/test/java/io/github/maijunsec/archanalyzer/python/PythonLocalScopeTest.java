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
package io.github.maijunsec.archanalyzer.python;

import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.UnresolvedReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The scope of a name and the base of a class are read from the source.
 *
 * <p>An import inside the body of a member binds a name in that body: "from
 * . import Image" binds the name "Image" to the module of the package that
 * carries that name. The frontend ignored those imports, so the name was
 * looked for in the module and in the classes of the project - and the name
 * of a class that carries the same name was found instead of the module,
 * and the read of a member of the module was counted as a gap in the model.
 *
 * <p>The metaclass of a class is a base of the class in the type system of
 * Python - "issubclass(Foo, Meta)" is true - and the attributes that the
 * methods of the metaclass write on the class belong to the class. The
 * frontend did not know the metaclass, so those attributes were not in the
 * model and the read of one of them was counted as a gap in the model.
 */
class PythonLocalScopeTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "localscope");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the import that the body holds binds the name in the body")
    void theImportThatTheBodyHoldsBindsTheNameInTheBody() {
        SystemModel model = model();

        // The name "Image" stands for the module of the package, and the
        // read of the resampling reaches the class of that module.
        assertNoGap(model, "Resampling", 10);
        boolean reference = false;
        for (var relation : model.relations()) {
            if (relation.kind() == RelationKind.REFER
                    && relation.source().fqn().equals("shop.filter::resampling_of(0)")
                    && relation.target().fqn().equals("shop.Resampling")) {
                reference = true;
            }
        }
        assertTrue(reference, "the reference to the resampling: "
                + model.relations());
    }

    @Test
    @DisplayName("the metaclass of a class is a base of the class")
    void theMetaclassOfAClassIsABaseOfTheClass() {
        SystemModel model = model();

        // The metaclass writes the kind on the class, and the class holds
        // the kind.
        assertNoGap(model, "kind", 17);
        boolean inheritance = false;
        for (var relation : model.relations()) {
            if (relation.kind() == RelationKind.INHERIT
                    && relation.source().fqn().equals("shop.Shape")
                    && relation.target().fqn().equals("shop.ShapeMeta")) {
                inheritance = true;
            }
        }
        assertTrue(inheritance, "the base of the shape: " + model.relations());
    }

    @Test
    @DisplayName("the sample holds no gap at all")
    void theSampleHoldsNoGapAtAll() {
        SystemModel model = model();

        assertEquals(0, model.unresolvedReferences(),
                "unresolved: " + model.unresolvedSamples());
    }

    /** Whether the model has a gap for the name on the line. */
    private static void assertNoGap(SystemModel model, String symbol, int line) {
        for (UnresolvedReference unresolved : model.unresolvedSamples()) {
            assertTrue(!(unresolved.symbol().equals(symbol)
                            && unresolved.line() == line),
                    "the gap of " + symbol + " on line " + line + ": "
                            + model.unresolvedSamples());
        }
    }
}
