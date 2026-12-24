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

package io.github.maijunsec.archanalyzer.go;

import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Go generics: type parameters, type arguments and instantiations.
 *
 * <p>Go writes its types down, and a generic declaration writes two of them:
 * the type parameters of the declaration ({@code type Stack[T any]}) and the
 * type arguments of a use ({@code NewStack[int]()}). The frontend has to read
 * both without mixing them up - the type arguments are never part of the name
 * of the type - and without losing the members of the generic type.
 */
class GoGenericTest {

    private static final Path GENERICS = Path.of("src", "test", "resources", "generics");

    private SystemModel model() {
        return new GoFrontend().parse(ParseRequest.ofSources(List.of(GENERICS)));
    }

    @Test
    @DisplayName("a generic type is a type of its own, not an array with a length")
    void theGenericTypeIsAType() {
        SystemModel model = model();
        Optional<TypeNode> stack = model.typeByFqn("generics.Stack");
        assertTrue(stack.isPresent(),
                "the generic type is missing: " + fqns(model.types()));
        assertTrue(hasMember(stack.get(), "generics.Stack.Push(1)"),
                "the method of the generic type is missing: "
                        + fqns(stack.get().members()));
        assertTrue(hasField(stack.get(), "generics.Stack.items"),
                "the field of the generic type is missing: "
                        + fqns(stack.get().fields()));
    }

    @Test
    @DisplayName("a generic type with two parameters keeps both of its fields")
    void theGenericTypeWithTwoParametersIsAType() {
        SystemModel model = model();
        Optional<TypeNode> pair = model.typeByFqn("generics.Pair");
        assertTrue(pair.isPresent(),
                "the generic type is missing: " + fqns(model.types()));
        assertTrue(hasField(pair.get(), "generics.Pair.Key"),
                "the first field is missing: " + fqns(pair.get().fields()));
        assertTrue(hasField(pair.get(), "generics.Pair.Value"),
                "the second field is missing: " + fqns(pair.get().fields()));
    }

    @Test
    @DisplayName("a generic type with a constraint keeps the constraint as an interface")
    void theConstraintOfAGenericTypeIsAnInterface() {
        SystemModel model = model();
        Optional<TypeNode> box = model.typeByFqn("generics.Box");
        assertTrue(box.isPresent(),
                "the generic type is missing: " + fqns(model.types()));
        assertTrue(hasMember(box.get(), "generics.Box.Label(0)"),
                "the method of the generic type is missing: "
                        + fqns(box.get().members()));
        Optional<TypeNode> named = model.typeByFqn("generics.Named");
        assertTrue(named.isPresent(),
                "the constraint is missing: " + fqns(model.types()));
        assertEquals("INTERFACE", named.get().kind().name(),
                "the constraint is not an interface");
    }

    @Test
    @DisplayName("a generic function keeps the parameters it declares")
    void theGenericFunctionKeepsItsParameters() {
        SystemModel model = model();
        Optional<PackageNode> pkg = model.packageByFqn("generics");
        assertTrue(pkg.isPresent(), "the package of the sample is missing");
        BehaviouralNode map = member(pkg.get(), "generics.Map(2)");
        assertTrue(map != null,
                "the generic function is missing: " + fqns(pkg.get().members()));
        assertEquals(List.of("[]T", "func(T)U"), map.parameterTypes(),
                "the parameters of the generic function are wrong");
    }

    @Test
    @DisplayName("a call through a generic instance reaches the method of the generic type")
    void theCallThroughAGenericInstanceIsResolved() {
        SystemModel model = model();
        assertTrue(hasRelation(model, RelationKind.CALL,
                        "generics.UseGenerics(0)", "generics.Stack.Push(1)"),
                "the call on the generic instance is missing");
        assertTrue(hasRelation(model, RelationKind.CALL,
                        "generics.UseGenerics(0)", "generics.Stack.Pop(0)"),
                "the call on the generic instance is missing");
    }

    @Test
    @DisplayName("a generic instantiation is a call to the function, not to the type argument")
    void theGenericInstantiationIsACall() {
        SystemModel model = model();
        assertTrue(hasRelation(model, RelationKind.CALL,
                        "generics.UseGenerics(0)", "generics.NewStack(0)"),
                "the call of the instantiation is missing");
        Optional<PackageNode> pkg = model.packageByFqn("generics");
        assertTrue(pkg.isPresent(), "the package of the sample is missing");
        assertTrue(member(pkg.get(), "generics.int(0)") == null,
                "the type argument was taken for a member: " + fqns(pkg.get().members()));
    }

    @Test
    @DisplayName("nothing of the sample is left unresolved")
    void nothingIsUnresolved() {
        SystemModel model = model();
        assertEquals(0, model.unresolvedReferences(),
                "unresolved: " + model.unresolvedSamples());
        assertEquals(1.0, model.resolutionRatio(), 1e-9);
    }

    /** Whether the type holds a member of that name. */
    private static boolean hasMember(TypeNode type, String fqn) {
        for (BehaviouralNode member : type.members()) {
            if (member.fqn().equals(fqn)) {
                return true;
            }
        }
        return false;
    }

    /** Whether the type holds a field of that name. */
    private static boolean hasField(TypeNode type, String fqn) {
        for (StructuralNode field : type.fields()) {
            if (field.fqn().equals(fqn)) {
                return true;
            }
        }
        return false;
    }

    /** The member of the package of that name, or null. */
    private static BehaviouralNode member(PackageNode pkg, String fqn) {
        for (BehaviouralNode member : pkg.members()) {
            if (member.fqn().equals(fqn)) {
                return member;
            }
        }
        return null;
    }

    /** Whether the model holds an edge of a kind between two entities. */
    private static boolean hasRelation(SystemModel model,
                                       RelationKind kind,
                                       String source,
                                       String target) {
        for (Relation relation : model.relations()) {
            if (relation.kind() == kind
                    && relation.source().fqn().equals(source)
                    && relation.target().fqn().equals(target)) {
                return true;
            }
        }
        return false;
    }

    /** The names of the entities, for the message of a failed assertion. */
    private static List<String> fqns(List<? extends Object> entities) {
        return entities.stream()
                .map(entity -> entity instanceof TypeNode type ? type.fqn()
                        : entity instanceof BehaviouralNode member ? member.fqn()
                        : entity instanceof StructuralNode field ? field.fqn()
                        : String.valueOf(entity))
                .toList();
    }
}
