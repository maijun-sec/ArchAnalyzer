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
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The overload set of a class.
 *
 * <p>A class may declare the same method twice: once as a signature and
 * once as the body that carries it out. The two are one member, and the
 * member is the body, because the signature says that the method exists
 * and the body says what it does. A member that kept the signature would
 * lose the calls, the data accesses, the size and the complexity of the
 * body, and every measure of the class with it.
 */
class TypeScriptOverloadTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "overloads");

    private SystemModel model() {
        return new TypeScriptFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the signature and the body of an overload set are one member")
    void keepsOneMemberForTheOverloadSet() {
        SystemModel model = model();
        TypeNode formatter = model.typeByFqn("shapes.Formatter").orElseThrow();
        assertEquals(List.of("constructor(1)", "format(1)", "describe(0)"),
                formatter.members().stream()
                        .map(member -> member.simpleName() + "(" + member.parameterTypes().size() + ")")
                        .toList());
    }

    @Test
    @DisplayName("the member of an overload set carries the body")
    void keepsTheBodyOfTheOverloadSet() {
        SystemModel model = model();
        BehaviouralNode format = model.typeByFqn("shapes.Formatter").orElseThrow()
                .memberByFqn("shapes.Formatter.format(1)");
        assertNotNull(format, "the overload set has no member");

        // The body decides once and reads the field of its own class: the
        // complexity is two, the member is six lines long and the body is
        // one level deep.
        assertEquals(2, format.cyclomaticComplexity());
        assertEquals(6, format.loc());
        assertEquals(6, format.nloc());
        assertEquals(1, format.maxNestingDepth());

        // The body was read: the field it reads is an access of it.
        assertEquals(Set.of("shapes.Formatter#prefix"), format.accessesOwnData());
    }

    @Test
    @DisplayName("the accesses and the calls of the body are drawn")
    void drawsTheEdgesOfTheBody() {
        SystemModel model = model();

        // The field that the body reads.
        assertTrue(hasRelation(model, RelationKind.ACCESS,
                "shapes.Formatter.format(1)", "shapes.Formatter.prefix"));
        // The call that reaches the member.
        assertTrue(hasRelation(model, RelationKind.CALL,
                "shapes.Formatter.describe(0)", "shapes.Formatter.format(1)"));
    }

    @Test
    @DisplayName("an overload set of a free function is one member as well")
    void keepsTheBodyOfAnOverloadSetOfAFunction() {
        SystemModel model = model();

        // A function of a file is a member of its package.
        PackageNode shapes = model.packageByFqn("shapes").orElseThrow();
        assertEquals(List.of("render(1)"),
                shapes.members().stream()
                        .map(member -> member.simpleName() + "(" + member.parameterTypes().size() + ")")
                        .toList());

        // The body decides once, so the member is two complex and six
        // lines long.
        BehaviouralNode render = shapes.members().get(0);
        assertEquals(2, render.cyclomaticComplexity());
        assertEquals(6, render.loc());
    }

    @Test
    @DisplayName("a method that has no body stays the member it is")
    void keepsTheMembersThatHaveNoBody() {
        SystemModel model = model();

        // The abstract method of a class has no body, and it stays as it is.
        TypeNode base = model.typeByFqn("shapes.Base").orElseThrow();
        assertTrue(base.isAbstract());
        BehaviouralNode describe = base.memberByFqn("shapes.Base.describe(0)");
        assertNotNull(describe, "the abstract method is no member");
        assertEquals(1, describe.cyclomaticComplexity());
        assertEquals(1, describe.loc());

        // The signature of an interface has no body either.
        BehaviouralNode area = model.typeByFqn("shapes.Shape").orElseThrow()
                .memberByFqn("shapes.Shape.area(0)");
        assertNotNull(area, "the signature of the interface is no member");
        assertEquals(1, area.cyclomaticComplexity());
        assertEquals(1, area.loc());
    }

    // ---- helpers -------------------------------------------------------------

    private static boolean hasRelation(SystemModel model, RelationKind kind,
                                       String source, String target) {
        for (io.github.maijunsec.archanalyzer.core.model.Relation relation : model.relations()) {
            if (relation.kind() == kind
                    && relation.source().fqn().equals(source)
                    && relation.target().fqn().equals(target)) {
                return true;
            }
        }
        return false;
    }
}
