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
import io.github.maijunsec.archanalyzer.core.model.ReferenceKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeKind;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The C and C++ frontend records the templates of a program.
 *
 * <p>A template is a type or a function that the program writes once and
 * that stands for a family of types or of functions. The frontend records
 * the shape of it: the template class is a type with its members, the
 * template function is a member like any other function, and the template
 * parameter is a formal parameter of the template rather than a type of the
 * project.
 *
 * <p>The body of a template is visible to libclang as soon as the template
 * is instantiated, and the frontend asks for the instantiations that the
 * program itself names. What is measured here is therefore the work inside
 * the templates as well: the branches of a member of a template, the calls
 * it makes and the state it reads.
 */
class CxxTemplateTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "templates");

    private static SystemModel model;

    @BeforeAll
    static void analyzeTheSample() {
        model = new ClangFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("a class template is a type with its members")
    void recordsTheClassTemplate() {
        TypeNode box = model.typeByFqn("Box").orElseThrow(
                () -> new AssertionError("the class template is not a type of the model"));

        assertTrue(member(box, "Box::get(0)"), "the getter of the template is a member");
        assertTrue(member(box, "Box::set(1)"), "the setter of the template is a member");
        assertTrue(member(box, "Box::size(0)"), "the method of the template is a member");
        assertTrue(member(box, "Box::Box<T>(1)"),
                "the constructor of the template is a member");
        assertEquals(1, box.fields().size(), "the field of the template is an attribute");
    }

    @Test
    @DisplayName("a function template is a member")
    void recordsTheTemplateFunction() {
        assertTrue(packageMember("twice(1)"),
                "the template function is a member of the package");
        assertTrue(packageMember("count(1)"),
                "the variadic template is a member of the package");
    }

    @Test
    @DisplayName("a member template is a member of its type")
    void recordsTheMemberTemplate() {
        TypeNode holder = model.typeByFqn("Holder").orElseThrow(
                () -> new AssertionError("the type of the member template is not in the model"));

        assertTrue(member(holder, "Holder::echo(1)"),
                "the member template is a member of its type");
    }

    @Test
    @DisplayName("a specialization is a type of its own")
    void keepsTheSpecializationApart() {
        TypeNode specialization = model.typeByFqn("Box<bool>").orElseThrow(
                () -> new AssertionError("the specialization is not a type of the model"));

        assertTrue(member(specialization, "Box<bool>::get(0)"),
                "the member of the specialization is its own");
        TypeNode pattern = model.typeByFqn("Box").orElseThrow();
        assertFalse(member(pattern, "Box<bool>::get(0)"),
                "the member of the specialization does not belong to the pattern");
    }

    @Test
    @DisplayName("a template parameter is not a type of the project")
    void doesNotCountATemplateParameterAsAGap() {
        assertEquals(0, model.unresolvedReferences(),
                "a template parameter is a formal parameter, not a gap in the model");
        SystemModel.ReferenceCounts types = model.referenceCounts(ReferenceKind.TYPE);
        assertEquals(4, types.total(), "the type references of the sample");
        assertEquals(4, types.resolved(), "the type references that were found");
        SystemModel.ReferenceCounts calls = model.referenceCounts(ReferenceKind.CALL);
        assertEquals(6, calls.total(), "the call references of the sample");
        assertEquals(6, calls.resolved(),
                "the calls that were found, the constructors that the compiler "
                        + "generates among them and the call of the template "
                        + "function at file scope");
    }

    @Test
    @DisplayName("the body of a template is measured")
    void measuresTheBodyOfATemplate() {
        TypeNode accumulator = model.typeByFqn("Accumulator").orElseThrow(
                () -> new AssertionError("the class template is not a type of the model"));
        BehaviouralNode add = memberOf(accumulator, "Accumulator::add(1)");

        assertEquals(2, add.cyclomaticComplexity(),
                "the branch inside the body of the template is a decision");
        assertTrue(add.loc() > 1,
                "the body of the template is more than the line of its declaration");
        assertTrue(add.calledMethods().stream().anyMatch(
                        name -> name.startsWith("Accumulator::bump")),
                "the call inside the body of the template is a call of the member");
        assertTrue(accesses(add, "Accumulator", "total_"),
                "the state that the body of the template reads is read by the member");
    }

    @Test
    @DisplayName("the body of an explicitly instantiated template is measured")
    void measuresTheBodyOfAnInstantiatedTemplate() {
        TypeNode counter = model.typeByFqn("Counter").orElseThrow(
                () -> new AssertionError("the class template is not a type of the model"));
        BehaviouralNode step = memberOf(counter, "Counter::step(1)");

        assertTrue(step.loc() > 1,
                "the body of the template is more than the line of its declaration");
        assertTrue(accesses(step, "Counter", "value_"),
                "the state that the body of the template reads is read by the member");
    }

    @Test
    @DisplayName("a class template is told apart from a struct template")
    void tellsAClassTemplateFromAStructTemplate() {
        assertEquals(TypeKind.CLASS,
                model.typeByFqn("Box").orElseThrow().kind(),
                "the template that was written as a class is a class");
        assertEquals(TypeKind.STRUCT,
                model.typeByFqn("Fixed").orElseThrow().kind(),
                "the template that was written as a struct is a structure");
    }

    /** The member of a type of that name. */
    private static BehaviouralNode memberOf(TypeNode type, String fqn) {
        for (BehaviouralNode member : type.members()) {
            if (fqn.equals(member.fqn())) {
                return member;
            }
        }
        throw new AssertionError("the member " + fqn + " is not in the model");
    }

    /** Whether a member reads the attribute of a type. */
    private static boolean accesses(BehaviouralNode member, String provider, String attribute) {
        String key = provider + "#" + attribute;
        return member.accessesOwnData().contains(key)
                || member.accessesForeignData().contains(key)
                || member.foreignDataDirect().contains(key)
                || member.foreignDataViaAccessor().contains(key);
    }

    /** Whether a type holds a member of that name. */
    private static boolean member(TypeNode type, String fqn) {
        for (BehaviouralNode member : type.members()) {
            if (fqn.equals(member.fqn())) {
                return true;
            }
        }
        return false;
    }

    /** Whether a package of the model holds a member of that name. */
    private static boolean packageMember(String fqn) {
        for (PackageNode pkg : model.packages()) {
            for (BehaviouralNode member : pkg.members()) {
                if (fqn.equals(member.fqn())) {
                    return true;
                }
            }
        }
        return false;
    }
}
