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
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import io.github.maijunsec.archanalyzer.core.model.Visibility;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The visibility of the members and of the attributes, and the type that a
 * member returns.
 *
 * <p>C++ states the level of every member of a class in the section that it
 * is declared in, and C states no level at all. The frontend has to tell
 * the two apart, and it has to keep the level that the language gave to a
 * declaration.
 */
class CxxVisibilityTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "sample");

    private SystemModel model() {
        return new ClangFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("a member is as visible as the section that declares it")
    void statesTheLevelOfEveryMember() {
        SystemModel model = model();

        assertEquals(Visibility.PUBLIC, member(model, "demo::Greeter::greet(0)").visibility(),
                "a member of the public section of a class is public");
        assertEquals(Visibility.PUBLIC, member(model, "demo::Greeter::setName(1)").visibility(),
                "a member of the public section of a class is public");
        assertEquals(Visibility.PUBLIC, member(model, "demo::Greeter::Greeter(1)").visibility(),
                "a constructor of the public section of a class is public");
        assertEquals(Visibility.PRIVATE, member(model, "demo::Greeter::greetings(0)").visibility(),
                "a member of the private section of a class is private");
    }

    @Test
    @DisplayName("an attribute is as visible as the section that declares it")
    void statesTheLevelOfEveryAttribute() {
        SystemModel model = model();

        assertEquals(Visibility.PRIVATE, attribute(model, "demo::Greeter", "name_").visibility(),
                "an attribute of the private section of a class is private");
    }

    @Test
    @DisplayName("every member and every attribute of a C++ class carries a level")
    void everyMemberOfAClassCarriesALevel() {
        SystemModel model = model();

        TypeNode greeter = model.typeByFqn("demo::Greeter").orElseThrow();
        for (BehaviouralNode member : greeter.members()) {
            assertTrue(member.visibility() == Visibility.PUBLIC
                            || member.visibility() == Visibility.PRIVATE,
                    "the member " + member.fqn() + " of a C++ class carries a level");
        }
        for (StructuralNode field : greeter.fields()) {
            assertTrue(field.visibility() == Visibility.PUBLIC
                            || field.visibility() == Visibility.PRIVATE,
                    "the attribute " + field.fqn() + " of a C++ class carries a level");
        }
    }

    @Test
    @DisplayName("a member of a C translation unit is package visible")
    void statesTheLevelOfEveryMemberOfC() {
        SystemModel model = model();

        assertEquals(Visibility.PACKAGE, member(model, "total(2)").visibility(),
                "a function of a C translation unit is package visible");
        assertEquals(Visibility.PACKAGE, attribute(model, "Plain", "x").visibility(),
                "a member of a C structure is package visible");
    }

    @Test
    @DisplayName("a member that returns a type of the project returns that type")
    void statesTheTypeThatAMemberReturns() {
        SystemModel model = model();

        assertEquals("demo::Greeter", member(model, "demo::Greeter::copy(0)").returnTypeFqn(),
                "a member that returns a type of the project returns that type");
        assertNull(member(model, "demo::Greeter::greet(0)").returnTypeFqn(),
                "a member that returns a type that is not in the model returns no type");
        assertNull(member(model, "demo::Greeter::greetings(0)").returnTypeFqn(),
                "a member that returns a primitive type returns no type");
    }

    /** The member with the given qualified name, wherever it belongs to. */
    private BehaviouralNode member(SystemModel model, String fqn) {
        for (TypeNode type : model.types()) {
            BehaviouralNode member = type.memberByFqn(fqn);
            if (member != null) {
                return member;
            }
        }
        for (PackageNode pkg : model.packages()) {
            for (BehaviouralNode member : pkg.members()) {
                if (member.fqn().equals(fqn)) {
                    return member;
                }
            }
        }
        throw new AssertionError("the model has no member " + fqn);
    }

    /** The attribute with the given name of the given type. */
    private StructuralNode attribute(SystemModel model, String typeFqn, String name) {
        TypeNode type = model.typeByFqn(typeFqn).orElse(null);
        assertNotNull(type, "the model has no type " + typeFqn);
        return type.fields().stream()
                .filter(field -> field.simpleName().equals(name))
                .findFirst()
                .orElseThrow(() -> new AssertionError(
                        "the type " + typeFqn + " has no attribute " + name));
    }
}
