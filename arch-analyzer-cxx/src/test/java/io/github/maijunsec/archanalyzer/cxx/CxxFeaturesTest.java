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

package io.github.maijunsec.archanalyzer.cxx;

import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import io.github.maijunsec.archanalyzer.core.model.Visibility;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The shapes of C++ that the model had no place for.
 *
 * <p>The constants of an enumeration, a static data member and an aggregate
 * without a name are all part of the state of a type. When the frontend left
 * them out, the attributes of the type were fewer than they are in the code,
 * and the reads of them were not counted at all.
 */
class CxxFeaturesTest {

    private static final Path FEATURES = Path.of("src", "test", "resources", "features");

    private static final Path MULTI = Path.of("src", "test", "resources", "multi");

    private static SystemModel model() {
        return new ClangFrontend().parse(ParseRequest.ofSources(List.of(FEATURES)));
    }

    @Test
    @DisplayName("the constants of an enumeration are attributes of the enumeration")
    void theConstantsAreAttributes() {
        SystemModel model = model();
        TypeNode color = model.typeByFqn("Color").orElseThrow();
        assertEquals(Set.of("RED", "GREEN"), Set.copyOf(names(model, "Color")));
        // A constant of an enumeration is visible to everyone.
        assertEquals(Visibility.PUBLIC, attribute(model, "Color", "RED").visibility());
        assertEquals(Visibility.PUBLIC, attribute(model, "Color", "GREEN").visibility());
        assertEquals(2, color.fields().size());
    }

    @Test
    @DisplayName("the read of a constant is a data access")
    void theReadOfAConstantIsAnAccess() {
        SystemModel model = model();
        assertTrue(hasRelation(model, RelationKind.ACCESS,
                        "Counter::weightOf(1)", "Color::RED"),
                "the read of the constant is not an access");
    }

    @Test
    @DisplayName("a static data member is an attribute of the class")
    void aStaticMemberIsAnAttribute() {
        SystemModel model = model();
        assertEquals(Set.of("total", "value"), Set.copyOf(names(model, "Counter")));
        assertTrue(attribute(model, "Counter", "total").isStatic(),
                "a static data member is static");
        assertFalse(attribute(model, "Counter", "value").isStatic(),
                "a member variable is not static");
    }

    @Test
    @DisplayName("the members of an aggregate without a name belong to the type that holds it")
    void theMembersOfAnUnnamedAggregate() {
        SystemModel model = model();
        assertEquals(Set.of("asInt", "asFloat", "named"), Set.copyOf(names(model, "Shape")));
        // The aggregate without a name is not a type of the model: the
        // parser names it after the file and the line it stands on, and a
        // reader of the report has no use for that.
        for (TypeNode type : model.types()) {
            assertFalse(type.simpleName().startsWith("(anonymous"),
                    "the model holds the aggregate " + type.fqn());
        }
        // The members of the aggregate are the state of the structure.
        for (StructuralNode field : model.typeByFqn("Shape").orElseThrow().fields()) {
            assertEquals("Shape", field.owner().fqn());
        }
    }

    @Test
    @DisplayName("a header of a C++ project keeps the level of its members")
    void aHeaderKeepsTheLevelOfItsMembers() {
        SystemModel model = new ClangFrontend()
                .parse(ParseRequest.ofSources(List.of(MULTI)));
        // The header is read with the flags of the translation unit that
        // includes it, and those flags name C++.
        assertEquals(Visibility.PROTECTED, attribute(model, "Shape", "name_").visibility(),
                "a protected member of a header is protected");
        assertEquals(Visibility.PUBLIC, member(model, "Shape::name(0)").visibility(),
                "a public member of a header is public");
        assertEquals(Visibility.PRIVATE, attribute(model, "Circle", "radius_").visibility(),
                "a private member of a header is private");
    }

    // ---- helpers -------------------------------------------------------------

    private static List<String> names(SystemModel model, String typeFqn) {
        return model.typeByFqn(typeFqn).orElseThrow().fields().stream()
                .map(StructuralNode::simpleName).sorted().toList();
    }

    private static StructuralNode attribute(SystemModel model, String typeFqn, String name) {
        return model.typeByFqn(typeFqn).orElseThrow().fields().stream()
                .filter(field -> field.simpleName().equals(name))
                .findFirst()
                .orElseThrow(() -> new AssertionError(
                        "the type " + typeFqn + " has no attribute " + name));
    }

    private static BehaviouralNode member(SystemModel model, String fqn) {
        for (TypeNode type : model.types()) {
            BehaviouralNode member = type.memberByFqn(fqn);
            if (member != null) {
                return member;
            }
        }
        throw new AssertionError("the model has no member " + fqn);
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
