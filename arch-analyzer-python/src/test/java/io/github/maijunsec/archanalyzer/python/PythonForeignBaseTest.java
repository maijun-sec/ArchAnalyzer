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
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.UnresolvedReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A base class that the model cannot hold is not a gap in the model.
 *
 * <p>A base class may name a class that no model of a project holds, and
 * the frontend has to know that the class is not one of the project: the
 * absence of a class of the standard library is not a gap in the model.
 * Three ways of naming such a class were not known.
 *
 * <p>A module may bind a name to a class of the language: "AliasError =
 * ValueError" binds the name to the exception of the language, and a class
 * that derives from the alias derives from it. The frontend looked for the
 * name among the types of the project, did not find it there, and counted
 * the base class as a gap.
 *
 * <p>A base class may be built by a call: "namedtuple(\"Row\", \"name
 * count\")" is the class that the call returns, and the callee says where
 * that class comes from. A callee of another module builds a class of that
 * module, and the frontend counted the base class as a gap.
 *
 * <p>The metaclass of a class is a class as well: "type(X)" is the
 * metaclass of the class X, and the metaclass of a class of another module
 * is a class of another module. The frontend counted the base class as a
 * gap.
 */
class PythonForeignBaseTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "foreignbase");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the base class that stands for a class of the language is not a gap")
    void theBaseClassThatStandsForAClassOfTheLanguageIsNotAGap() {
        SystemModel model = model();

        // "class Boom(AliasError)" derives from the exception of the
        // language that the name "AliasError" stands for.
        assertNoGap(model, "AliasError", 6);
    }

    @Test
    @DisplayName("the base class that a factory of the standard library builds is not a gap")
    void theBaseClassThatAFactoryOfTheStandardLibraryBuildsIsNotAGap() {
        SystemModel model = model();

        // "class Row(namedtuple(\"Row\", \"name count\"))" derives from
        // the class that the factory of the standard library builds.
        assertNoGap(model, "namedtuple('Row', 'name count')", 6);
    }

    @Test
    @DisplayName("the base class that is the metaclass of a class of the standard library is not a gap")
    void theBaseClassThatIsTheMetaclassOfAClassOfTheStandardLibraryIsNotAGap() {
        SystemModel model = model();

        // "class Meta(type(typing.Protocol))" derives from the metaclass
        // of a class of the standard library.
        assertNoGap(model, "type(typing.Protocol)", 6);
    }

    @Test
    @DisplayName("the sample holds no gap at all")
    void theSampleHoldsNoGapAtAll() {
        SystemModel model = model();

        assertEquals(0, model.unresolvedReferences(),
                "unresolved: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the classes of the sample are held")
    void theClassesOfTheSampleAreHeld() {
        SystemModel model = model();

        // The base class is not one of the project, but the classes that
        // derive from it are.
        for (String fqn : List.of("shop.Boom", "shop.Row", "shop.Meta")) {
            assertTrue(model.typeByFqn(fqn).isPresent(),
                    "the model holds no type " + fqn);
        }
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
