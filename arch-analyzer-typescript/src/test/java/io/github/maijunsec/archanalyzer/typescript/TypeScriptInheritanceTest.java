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
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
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
 * The data of a type is the data of the types it inherits from.
 *
 * <p>The compiler knows that a class inherits the state of its base classes,
 * so a read of an inherited attribute is a read of the data of the type that
 * reads it. The model has to say so as well: the attribute is reached
 * through the type that declares it, and the edge points at that attribute
 * and not at one that does not exist.
 */
class TypeScriptInheritanceTest {

    private static final Path INHERITED = Path.of("src", "test", "resources", "inherited");

    private SystemModel model() {
        return new TypeScriptFrontend().parse(ParseRequest.ofSources(List.of(INHERITED)));
    }

    @Test
    @DisplayName("the class that inherits from another one says so")
    void drawsTheInheritance() {
        SystemModel model = model();

        TypeNode user = model.typeByFqn("users.User").orElseThrow();
        assertEquals(Set.of("users.Entity"),
                user.superTypes().stream().map(TypeNode::fqn).collect(Collectors.toSet()));
        assertTrue(hasRelation(model, RelationKind.INHERIT, "users.User", "users.Entity"));
    }

    @Test
    @DisplayName("a read of an inherited attribute reaches the attribute that holds it")
    void reachesTheInheritedAttribute() {
        SystemModel model = model();

        // The identifier is declared by the base class, so that is where the
        // edge points: the model holds no attribute "users.User.id".
        assertTrue(hasRelation(model, RelationKind.ACCESS, "users.User.label(0)",
                "users.Entity.id"));
        assertFalse(hasRelation(model, RelationKind.ACCESS, "users.User.label(0)",
                "users.User.id"));
        assertTrue(model.typeByFqn("users.User").orElseThrow().fields().stream()
                .map(StructuralNode::fqn).noneMatch(fqn -> fqn.equals("users.User.id")));
    }

    @Test
    @DisplayName("the data of the base class is the data of the class that inherits it")
    void countsTheInheritedDataAsOwnData() {
        SystemModel model = model();

        BehaviouralNode label = member(model, "users.User.label(0)");
        assertEquals(Set.of("users.Entity#id", "users.User#name"), label.accessesOwnData());
        assertTrue(label.accessesForeignData().isEmpty(),
                "read foreign data: " + label.accessesForeignData());

        // The same attribute, read through somebody else, is foreign data.
        BehaviouralNode register = member(model, "users.UserService.register(1)");
        assertTrue(register.accessesForeignData().contains("users.Entity#id"),
                "read foreign data: " + register.accessesForeignData());
    }

    @Test
    @DisplayName("the compiler resolves the names of the project")
    void resolvesTheNamesWithTheCompiler() {
        SystemModel model = model();

        // The type of a parameter is the type of the class it was written
        // with, and not the name of it.
        assertEquals(List.of("users.User"),
                member(model, "users.UserService.register(1)").parameterTypes());

        // The elements of an array are the type the array holds.
        assertEquals("users.User", model.typeByFqn("users.UserService").orElseThrow()
                .fields().stream().filter(f -> f.simpleName().equals("users"))
                .findFirst().orElseThrow().typeFqn());

        // The model misses nothing: every type of the project was found.
        assertTrue(model.totalReferences() > 0);
        assertEquals(0, model.unresolvedReferences());
        assertEquals(1.0, model.resolutionRatio(), 1e-9);
    }

    // ---- helpers -------------------------------------------------------------

    private static BehaviouralNode member(SystemModel model, String fqn) {
        for (TypeNode type : model.types()) {
            BehaviouralNode found = type.memberByFqn(fqn);
            if (found != null) {
                return found;
            }
        }
        throw new AssertionError("the model has no member " + fqn);
    }

    private static boolean hasRelation(SystemModel model, RelationKind kind,
                                       String source, String target) {
        return model.relations().stream()
                .anyMatch(r -> r.kind() == kind
                        && r.source().fqn().equals(source)
                        && r.target().fqn().equals(target));
    }
}
