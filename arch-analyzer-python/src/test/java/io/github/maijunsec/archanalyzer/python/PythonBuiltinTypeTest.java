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
import io.github.maijunsec.archanalyzer.core.model.ReferenceKind;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The names of the language are not the names of the project.
 *
 * <p>Python keeps its exceptions in the interpreter itself: there is no
 * Python source for {@code Exception} and {@code ValueError}, so a class
 * that derives from one of them names a type that no model of a project can
 * hold. The frontend used to look for the name in the project, fail, and
 * count the base class as a gap of the model.
 *
 * <p>A container of the standard library is the same kind of name. The
 * annotation {@code list[Item]} names the list of the standard library and
 * not the item: the element type is what the list holds, and not what the
 * object is. The frontend used to read it as the item, so a call on the
 * list was counted as a call of the project that it could not resolve.
 *
 * <p>The name of the language is the name of the project when the module
 * binds it itself: a module that declares a class of that name, or that
 * imports one, means that class.
 */
class PythonBuiltinTypeTest {

    private static final Path TYPES = Path.of("src", "test", "resources", "builtin_types");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(TYPES)));
    }

    private BehaviouralNode member(SystemModel model, String fqn) {
        return model.typeByFqn("data.Basket").orElseThrow().memberByFqn(fqn);
    }

    @Test
    @DisplayName("the exceptions of the language are not a base class of the project")
    void theExceptionsOfTheLanguageAreNotABaseClass() {
        SystemModel model = model();

        // "class OrderError(ValueError)" derives from the exception of the
        // language. The frontend knows it before it looks, so the base class
        // is neither counted nor recorded as a gap.
        //
        // "class Failing(ValueError)" derives from the class of the project,
        // because its module binds the name itself. That one is counted.
        assertEquals(1, model.referenceCounts(ReferenceKind.INHERIT).total());
        assertEquals(0, model.referenceCounts(ReferenceKind.INHERIT).unresolved());
        assertEquals(0, model.unresolvedReferences(),
                "unresolved: " + model.unresolvedSamples());

        // The base class of the project is recorded as the relation it is.
        assertTrue(model.typeByFqn("data.Failing").orElseThrow()
                        .superTypes().stream()
                        .anyMatch(type -> type.fqn().equals("data.ValueError")),
                "the class does not derive from the class of the project");
    }

    @Test
    @DisplayName("a container of the standard library is not the type of its elements")
    void aContainerIsNotTheTypeOfItsElements() {
        SystemModel model = model();

        // "self.items: list[Item]" holds a list of the standard library and
        // not an item: the attribute has no type of the project.
        TypeNode basket = model.typeByFqn("data.Basket").orElseThrow();
        StructuralNode items = basket.fields().stream()
                .filter(field -> field.simpleName().equals("items"))
                .findFirst().orElseThrow();
        assertNull(items.typeFqn());

        // "self.items.append(item)" is a call on the list of the standard
        // library and not a call of the project.
        assertEquals(0, model.referenceCounts(ReferenceKind.CALL).total());
        assertEquals(0, model.relations().stream()
                .filter(relation -> relation.kind() == RelationKind.CALL)
                .count());

        // A function that returns a list does not return an item.
        assertNull(member(model, "data.Basket.items_of(0)").returnTypeFqn());
    }

    @Test
    @DisplayName("the element of a container keeps its attributes")
    void theElementOfAContainerKeepsItsAttributes() {
        SystemModel model = model();

        // "self.items[0].sku" reads the number of an item: the subscript
        // reaches into the element of the list, and the element is of the
        // type the annotation gives the container.
        BehaviouralNode first = member(model, "data.Basket.first_sku(0)");
        assertEquals(Set.of("data.Item#sku"), first.accessesForeignData());
        assertEquals(Set.of("data.Item"), first.foreignDataProviders());

        // "others[0].sku" reads the same attribute through a parameter that
        // holds a list of items.
        BehaviouralNode other = member(model, "data.Basket.sku_of(1)");
        assertEquals(Set.of("data.Item#sku"), other.accessesForeignData());
        assertEquals(Set.of("data.Item"), other.foreignDataProviders());
    }
}
