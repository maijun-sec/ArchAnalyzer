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

package io.github.maijunsec.archanalyzer.typescript;

import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeKind;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A type alias is a name that the code gives to a type.
 *
 * <p>An alias that writes the type out - an object type, a union, a
 * collection - names a type that the project holds nowhere else, and the
 * alias is the name of that type. An alias that names a type by its name
 * stands for that type, and it is expanded into it, the way a typedef of C
 * is expanded.
 *
 * <p>The name of an alias is a name of a type of the project in either
 * case: an import of it is an import of a type, and a reference to it is
 * resolved.
 */
class TypeScriptTypeAliasTest {

    private static final Path ALIASES = Path.of("src", "test", "resources", "aliases");

    private SystemModel model() {
        return new TypeScriptFrontend().parse(ParseRequest.ofSources(List.of(ALIASES)));
    }

    @Test
    @DisplayName("an alias that writes out a shape is a type of the model")
    void theShapeIsAType() {
        SystemModel model = model();

        TypeNode dto = model.typeByFqn("sample.UserDto").orElseThrow();
        assertEquals(TypeKind.STRUCT, dto.kind());
        assertEquals(Set.of("sample.UserDto.id", "sample.UserDto.label"),
                dto.fields().stream().map(StructuralNode::fqn).collect(Collectors.toSet()));
    }

    @Test
    @DisplayName("an alias of a type that is named elsewhere is expanded into it")
    void theAliasIsExpanded() {
        SystemModel model = model();

        // The alias of a class does not make a second type of the class.
        assertTrue(model.typeByFqn("sample.UserAlias").isEmpty());
        // The alias of another alias stands for the type that alias names.
        assertTrue(model.typeByFqn("sample.UserRef").isEmpty());

        // The reference to the alias of the class reaches the class.
        assertEquals("sample.User", typeOf(model, "sample.Service", "alias"));
        // The reference to the alias of the alias reaches the shape.
        assertEquals("sample.UserDto", typeOf(model, "sample.Service", "ref"));
    }

    @Test
    @DisplayName("a type that only an alias names is coupled to the types it is made of")
    void thePartsAreCoupled() {
        SystemModel model = model();

        assertTrue(hasRelation(model, RelationKind.REFER, "sample.UserOrShape", "sample.User"));
        assertTrue(hasRelation(model, RelationKind.REFER, "sample.UserOrShape", "sample.Shape"));
        assertTrue(hasRelation(model, RelationKind.REFER, "sample.UserList", "sample.User"));
    }

    @Test
    @DisplayName("the name of an alias is a name of a type of the project")
    void theNameIsATypeName() {
        SystemModel model = model();

        // The import of an alias is an import of a type, and not an import
        // of a value that nobody uses.
        TypeNode service = model.typeByFqn("sample.Service").orElseThrow();
        assertTrue(service.unusedImports().isEmpty(),
                "the imports of the file are unused: " + service.unusedImports());

        // The model misses nothing: every name of the code was resolved.
        assertEquals(0, model.unresolvedReferences());
        assertEquals(1.0, model.resolutionRatio(), 1e-9);
    }

    // ---- helpers -------------------------------------------------------------

    private static String typeOf(SystemModel model, String owner, String attribute) {
        return model.typeByFqn(owner).orElseThrow().fields().stream()
                .filter(field -> field.simpleName().equals(attribute))
                .findFirst().orElseThrow().typeFqn();
    }

    private static boolean hasRelation(SystemModel model, RelationKind kind,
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
}
