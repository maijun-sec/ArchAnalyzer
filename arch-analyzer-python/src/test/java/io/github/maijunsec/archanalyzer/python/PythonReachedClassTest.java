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
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The class that a call reaches
 *
 * <p>A call builds an object of a class, and the class is a class of the
 * project only when the module reaches it: {@code Text()} builds a text
 * when the module imports the class "Text". A name that the module reaches
 * in no other way names no class of the project: the name may stand for a
 * local variable of the body, and the class of another package that
 * carries the same simple name is a different class. The model does not
 * hold that class, and the absence of its members is no gap in the model.
 *
 * <p>The module that the name comes from may be a package that hands the
 * name on: the package {@code box} takes the class {@code Widget} from its
 * own module {@code box.widget}, and the module that imports the class
 * from the package builds an object of that class all the same.
 */
class PythonReachedClassTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "r10reached");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the sample holds no gap at all")
    void theSampleHoldsNoGapAtAll() {
        SystemModel model = model();

        assertEquals(0, model.unresolvedReferences(),
                "unresolved: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the call of a local variable reaches no class of the project")
    void theCallOfALocalVariableReachesNoClassOfTheProject() {
        SystemModel model = model();

        // The body of "report" binds the name "maker" to a helper of its
        // own, and the call of it builds no object of the class "maker" of
        // the package "other".
        String collide = model.types().stream()
                .filter(type -> type.simpleName().equals("maker"))
                .map(type -> type.fqn())
                .findFirst()
                .orElseThrow();
        assertTrue(relations(model).stream().noneMatch(edge -> edge.contains(collide)),
                "the edges of the model: " + relations(model));
    }

    @Test
    @DisplayName("the class that the module imports keeps its type")
    void theClassThatTheModuleImportsKeepsItsType() {
        SystemModel model = model();

        // The module "note.user" imports the class "Text", and the call
        // "Text()" builds an object of it.
        assertEquals("note.Text", typeOfField(model, "note.User", "text"),
                "the type of the attribute that holds the text");
    }

    @Test
    @DisplayName("the class that a star import hands on keeps its type")
    void theClassThatAStarImportHandsOnKeepsItsType() {
        SystemModel model = model();

        // The module "note.all" takes the class "Text" from a star import,
        // and the name reaches the class all the same.
        assertEquals("note.Text", typeOfField(model, "note.all.Builder", "text"),
                "the type of the attribute that holds the text");
    }

    @Test
    @DisplayName("the class that a global names keeps its type")
    void theClassThatAGlobalNamesKeepsItsType() {
        SystemModel model = model();

        // The module "note.alias" binds the name "Alias" to the class
        // "Text", and the call of the name builds an object of it.
        assertEquals("note.Text", typeOfField(model, "note.alias.Builder", "text"),
                "the type of the attribute that holds the text");
    }

    @Test
    @DisplayName("the class that a local import names keeps its type")
    void theClassThatALocalImportNamesKeepsItsType() {
        SystemModel model = model();

        // The body of "build" imports the class "Text", and the call of the
        // name builds an object of that class.
        assertTrue(relations(model).stream()
                        .anyMatch(edge -> edge.endsWith("note.Text.label(0)")),
                "the edges of the model: " + relations(model));
    }

    @Test
    @DisplayName("the class that a package hands on keeps its type")
    void theClassThatAPackageHandsOnKeepsItsType() {
        SystemModel model = model();

        // The package "box" takes the class "Widget" from its own module
        // "box.widget", and the module "boxuse.user" imports the class from
        // the package.
        assertEquals("box.Widget", typeOfField(model, "boxuse.Maker", "widget"),
                "the type of the attribute that holds the widget");
    }

    @Test
    @DisplayName("the class that a local import takes from a package keeps its type")
    void theClassThatALocalImportTakesFromAPackageKeepsItsType() {
        SystemModel model = model();

        // The body of "build" imports the class "Widget" from the package
        // that hands it on, and the call of the name builds an object of
        // that class.
        assertTrue(relations(model).stream()
                        .anyMatch(edge -> edge.endsWith("box.Widget.render(0)")),
                "the edges of the model: " + relations(model));
    }

    @Test
    @DisplayName("the class that a package declares itself keeps its type")
    void theClassThatAPackageDeclaresItselfKeepsItsType() {
        SystemModel model = model();

        // The package "goods" declares the class "Goods" itself, and the
        // module "goodsuse" imports the class from the package.
        assertEquals("goods.Goods", typeOfField(model, "_root.Merchant", "good"),
                "the type of the attribute that holds the good");
    }

    /** The type of an attribute of a class. */
    private static String typeOfField(SystemModel model, String fqn, String name) {
        return model.typeByFqn(fqn).orElseThrow()
                .fields().stream()
                .filter(field -> field.simpleName().equals(name))
                .findFirst()
                .map(field -> field.typeFqn())
                .orElse(null);
    }

    /** The edges of the model. */
    private static List<String> relations(SystemModel model) {
        return model.relations().stream()
                .map(relation -> relation.kind() + " "
                        + relation.source().fqn() + " -> "
                        + relation.target().fqn())
                .toList();
    }
}
