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

package io.github.maijunsec.archanalyzer.core.model;

import io.github.maijunsec.archanalyzer.core.metrics.MetricContext;
import io.github.maijunsec.archanalyzer.core.metrics.impl.VisibilityMetrics;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for the visibility of the entities and for the type a member returns.
 *
 * <p>Both facts came to the model late, and both of them are optional: a
 * frontend that says nothing about them still produces a correct model, and a
 * frontend that says them produces a model that tells how much of a type is
 * visible from the outside.
 */
class VisibilityTest {

    private static SystemModel model() {
        SystemModel model = new SystemModel("test");
        PackageNode pkg = new PackageNode("p", "p", PackageNode.Kind.PACKAGE,
                null, null, -1, -1);
        model.addPackage(pkg);
        return model;
    }

    private static TypeNode type(SystemModel model, PackageNode pkg) {
        TypeNode type = new TypeNode("p.A", "A", TypeKind.CLASS, false, pkg, "A.java", 1, 40);
        model.addType(type);
        return type;
    }

    private static StructuralNode field(TypeNode owner, PackageNode pkg,
                                        String name, Visibility visibility) {
        StructuralNode field = new StructuralNode("p.A." + name, name, owner, pkg,
                "A.java", 1, 1, false);
        field.setVisibility(visibility);
        owner.addField(field);
        return field;
    }

    private static BehaviouralNode member(TypeNode owner, PackageNode pkg, String name,
                                          boolean isPublic, Visibility visibility) {
        BehaviouralNode member = new BehaviouralNode("p.A." + name, name, owner, pkg,
                "A.java", 1, 5, 1, 3, 2, false, false, isPublic);
        member.setVisibility(visibility);
        owner.addMember(member);
        return member;
    }

    @Test
    @DisplayName("a member that says nothing keeps the level the public flag implies")
    void aMemberThatSaysNothingKeepsThePublicFlag() {
        SystemModel model = model();
        PackageNode pkg = model.packages().get(0);
        TypeNode type = type(model, pkg);

        BehaviouralNode open = new BehaviouralNode("p.A.open", "open", type, pkg,
                "A.java", 1, 5, 1, 3, 2, false, false, true);
        BehaviouralNode closed = new BehaviouralNode("p.A.closed", "closed", type, pkg,
                "A.java", 1, 5, 1, 3, 2, false, false, false);

        assertEquals(Visibility.PUBLIC, open.visibility());
        assertTrue(open.isPublic());
        assertEquals(Visibility.PACKAGE, closed.visibility());
        assertTrue(!closed.isPublic());
    }

    @Test
    @DisplayName("a member that states its level is read exactly as it was stated")
    void aMemberThatStatesItsLevelIsReadAsStated() {
        SystemModel model = model();
        PackageNode pkg = model.packages().get(0);
        TypeNode type = type(model, pkg);

        BehaviouralNode member = member(type, pkg, "m", true, Visibility.PRIVATE);

        assertEquals(Visibility.PRIVATE, member.visibility());
        assertTrue(!member.isPublic(), "a private member is not public");
        assertEquals(Visibility.PROTECTED, Visibility.parse("protected"));
        assertEquals(Visibility.PUBLIC, Visibility.parse("PUBLIC"));
        assertEquals(Visibility.PACKAGE, Visibility.parse(null));
        assertEquals(Visibility.PACKAGE, Visibility.parse("something else"));
    }

    @Test
    @DisplayName("the public attributes are counted")
    void thePublicAttributesAreCounted() {
        SystemModel model = model();
        PackageNode pkg = model.packages().get(0);
        TypeNode type = type(model, pkg);

        field(type, pkg, "open", Visibility.PUBLIC);
        field(type, pkg, "guarded", Visibility.PROTECTED);
        field(type, pkg, "closed", Visibility.PRIVATE);
        member(type, pkg, "m1", true, Visibility.PUBLIC);
        member(type, pkg, "m2", true, Visibility.PRIVATE);

        MetricContext context = new MetricContext(model);

        assertEquals(1, context.value(new VisibilityMetrics.Npa(), type));
    }

    @Test
    @DisplayName("the visibility and the returned type survive the round trip")
    void theVisibilityAndTheReturnedTypeSurviveTheRoundTrip() {
        SystemModel model = model();
        PackageNode pkg = model.packages().get(0);
        TypeNode type = type(model, pkg);

        field(type, pkg, "closed", Visibility.PRIVATE);
        BehaviouralNode member = member(type, pkg, "m", true, Visibility.PROTECTED);
        member.setReturnTypeFqn("p.A");

        SystemModel reloaded = ModelImporter.importModel(ModelExporter.export(model));

        TypeNode other = reloaded.typeByFqn("p.A").orElseThrow();
        assertEquals(Visibility.PRIVATE, other.fields().get(0).visibility());
        BehaviouralNode twin = other.memberByFqn("p.A.m");
        assertEquals(Visibility.PROTECTED, twin.visibility());
        assertEquals("p.A", twin.returnTypeFqn());
    }

    @Test
    @DisplayName("a member that returns nothing reports no type")
    void aMemberThatReturnsNothingReportsNoType() {
        SystemModel model = model();
        PackageNode pkg = model.packages().get(0);
        TypeNode type = type(model, pkg);

        BehaviouralNode member = member(type, pkg, "m", true, Visibility.PUBLIC);

        assertNull(member.returnTypeFqn());
    }
}
