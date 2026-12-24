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
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A name that carries the module of a module outside the project was taken
 * for the class of the project that carries the same simple name.
 *
 * <p>The name in front of a class says which module the class comes from:
 * "typing.TypeVar" is the "TypeVar" of the module "typing". A module
 * outside the project holds no class of the project, and the class of the
 * project that carries the same simple name is a different class: the
 * backport "TypeVar" of the module "typing_extensions", the "BytesIO" of
 * the module "msgpack", the "OrderedDict" of the module "distlib".
 *
 * <p>The frontend looked the name up by its simple name when the qualified
 * name named no class, and the type variables, the file objects and the
 * containers of the standard library were given the class of the project
 * that carries the same simple name. The members read on them were then
 * looked up in that class, and their absence was counted as a gap in the
 * model - and the model does not miss them: the member belongs to the
 * standard library, and the model holds no member of it.
 */
class PythonForeignQualifierTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "foreignqual");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the name of a module outside the project names no class of the project")
    void theNameOfAModuleOutsideTheProjectNamesNoClassOfTheProject() {
        SystemModel model = model();

        // "typing.TypeVar" names the type variable of the standard library,
        // and the class of the project that carries the same simple name is
        // a different class. The writes on the type variable are not gaps
        // in the model.
        assertEquals(Set.of(),
                model.unresolvedSamples().stream()
                        .filter(sample -> sample.kind() == ReferenceKind.FIELD)
                        .map(sample -> sample.symbol())
                        .collect(Collectors.toSet()));
    }

    @Test
    @DisplayName("the class of the project that carries the same simple name is reached by nothing")
    void theClassOfTheProjectThatCarriesTheSameSimpleNameIsReachedByNothing() {
        SystemModel model = model();

        // The class "TypeVar" of the project is held, and nothing reaches
        // it: the code means the type variable of the standard library.
        TypeNode typeVar = model.typesBySimpleName("TypeVar").stream()
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("the class TypeVar"));
        for (Relation relation : model.relations()) {
            assertFalse(typeVar.fqn().equals(relation.target().fqn()),
                    "a relation to the class of the project: " + relation.kind()
                            + " " + relation.source().fqn() + " -> "
                            + relation.target().fqn());
        }
    }

    @Test
    @DisplayName("the name of a module of the project still names its class")
    void theNameOfAModuleOfTheProjectStillNamesItsClass() {
        SystemModel model = model();

        // "other.Widget" names the class of the project, and the read of
        // the member of the widget is not a gap.
        TypeNode widget = model.typesBySimpleName("Widget").stream()
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("the class Widget"));
        boolean read = false;
        for (Relation relation : model.relations()) {
            if (relation.kind() == RelationKind.ACCESS
                    && relation.target().fqn().equals(widget.fqn() + ".name")) {
                read = true;
            }
        }
        assertTrue(read, "the read of the name of the widget: " + model.relations());
    }
}
