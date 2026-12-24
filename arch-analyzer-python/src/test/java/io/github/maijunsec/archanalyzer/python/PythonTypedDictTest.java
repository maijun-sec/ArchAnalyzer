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
import io.github.maijunsec.archanalyzer.core.model.ReferenceKind;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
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
 * The fields of a typed dictionary are the attributes of its instances.
 *
 * <p>A typed dictionary of the standard library declares the keys of a
 * dictionary: "class Movie(TypedDict): name: str" declares the key
 * "name". The extractor read the annotated names of the class body as
 * the attributes of the class itself, and the base it derives from is
 * not a type at all - the factory of typing builds the class - so the
 * base was a gap of the model as well.
 *
 * <p>A class that the machinery of typing does not touch keeps its
 * attributes where they were.
 */
class PythonTypedDictTest {

    /** The sample: the movies of the shop. */
    private static final Path SAMPLE = Path.of("src", "test", "resources", "typeddict");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    private StructuralNode field(SystemModel model, String fqn) {
        for (TypeNode candidate : model.types()) {
            for (StructuralNode attribute : candidate.fields()) {
                if (attribute.fqn().equals(fqn)) {
                    return attribute;
                }
            }
        }
        throw new AssertionError("the model holds no field " + fqn);
    }

    @Test
    @DisplayName("the fields of a typed dictionary are the attributes of its instances")
    void theFieldsOfATypedDictionaryAreTheAttributesOfItsInstances() {
        SystemModel model = model();

        // The keys of the dictionary are the attributes of the instances
        // of the class, and not the attributes of the class itself.
        assertFalse(field(model, "shop.Movie.name").isStatic(),
                "the key of the dictionary is an attribute of the class");
        assertFalse(field(model, "shop.Movie.year").isStatic(),
                "the key of the dictionary is an attribute of the class");
        assertFalse(field(model, "shop.Cart.movie").isStatic(),
                "the key of the dictionary is an attribute of the class");
    }

    @Test
    @DisplayName("the typed dictionary derives from the dictionary of the language")
    void theTypedDictionaryDerivesFromTheDictionaryOfTheLanguage() {
        SystemModel model = model();

        // The factory of typing builds a dictionary, and the dictionary
        // is a class of the language: the base is no gap of the model.
        assertEquals(0, model.referenceCounts(ReferenceKind.INHERIT).unresolved(),
                "unresolved: " + model.unresolvedSamples());
        assertEquals(0, model.relations().stream()
                .filter(relation -> relation.kind() == RelationKind.INHERIT)
                .count());
    }

    @Test
    @DisplayName("a class that the machinery of typing does not touch keeps its attributes")
    void aClassThatTheMachineryOfTypingDoesNotTouchKeepsItsAttributes() {
        SystemModel model = model();

        // The name of the class body of a plain class is an attribute of
        // the class, and the class has no ancestor that the model holds.
        assertTrue(field(model, "shop.Shelf.owner").isStatic(),
                "the attribute of the plain class is not an attribute of the class");
    }

    @Test
    @DisplayName("the sample holds no gap at all")
    void theSampleHoldsNoGapAtAll() {
        SystemModel model = model();

        assertEquals(0, model.unresolvedReferences(),
                "unresolved: " + model.unresolvedSamples());
    }
}
