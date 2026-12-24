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
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.ReferenceKind;
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Two classes of the same name in one package are two classes.
 *
 * <p>A package of Python is a directory, and two modules of it may declare
 * classes of the same name. The name of the package does not tell them
 * apart: the name of the module does. The frontend named every class by the
 * package it lives in, so the two classes were one class in the model, the
 * members of both were the members of one, and the measures of the one were
 * the measures of the two.
 */
class PythonCollidingClassTest {

    /** The sample: two modules of one package that declare a class of the same name. */
    private static final Path SAMPLE = Path.of("src", "test", "resources", "collide");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    /** The type of the project with that qualified name. */
    private TypeNode type(SystemModel model, String fqn) {
        return model.typeByFqn(fqn).orElseThrow(
                () -> new AssertionError("the model holds no type " + fqn));
    }

    /** The names of the members of a type. */
    private Set<String> fields(TypeNode type) {
        Set<String> names = new java.util.LinkedHashSet<>();
        for (StructuralNode field : type.fields()) {
            names.add(field.simpleName());
        }
        return names;
    }

    /** The member of the project with that qualified name. */
    private BehaviouralNode member(SystemModel model, String fqn) {
        for (PackageNode pkg : model.packages()) {
            for (BehaviouralNode member : pkg.members()) {
                if (member.fqn().equals(fqn)) {
                    return member;
                }
            }
        }
        for (TypeNode type : model.types()) {
            for (BehaviouralNode member : type.members()) {
                if (member.fqn().equals(fqn)) {
                    return member;
                }
            }
        }
        throw new AssertionError("the model holds no member " + fqn);
    }

    @Test
    @DisplayName("the two classes of the same name are two classes")
    void theTwoClassesOfTheSameNameAreTwoClasses() {
        SystemModel model = model();

        // The classes of the two modules are two classes, and the name of
        // the module tells them apart.
        assertTrue(model.typeByFqn("data.first.Item").isPresent(),
                "the model holds the class of the first module");
        assertTrue(model.typeByFqn("data.second.Item").isPresent(),
                "the model holds the class of the second module");
        int named = 0;
        for (TypeNode type : model.types()) {
            if ("Item".equals(type.simpleName())) {
                named++;
            }
        }
        assertEquals(2, named, "the classes of the name");
    }

    @Test
    @DisplayName("the members of the two classes are not merged")
    void theMembersOfTheTwoClassesAreNotMerged() {
        SystemModel model = model();

        // The class of the first module holds the member it declares, and
        // not the member of the class of the second module.
        assertEquals(Set.of("left"), fields(type(model, "data.first.Item")),
                "the members of the class of the first module");
        assertEquals(Set.of("right"), fields(type(model, "data.second.Item")),
                "the members of the class of the second module");
    }

    @Test
    @DisplayName("the annotation of the code names the class of its module")
    void theAnnotationOfTheCodeNamesTheClassOfItsModule() {
        SystemModel model = model();

        // "from data.first import Item" binds the name to the class of the
        // module "data.first", and that is the class the annotation names.
        assertEquals(List.of("data.first.Item"),
                member(model, "data.app::read(1)").parameterTypes(),
                "the parameter types of the function");
    }

    @Test
    @DisplayName("the read of a member of the class is resolved")
    void theReadOfAMemberOfTheClassIsResolved() {
        SystemModel model = model();

        // The model holds the member of the class of the module, so the
        // read of it is not a gap.
        assertEquals(0, model.referenceCounts(ReferenceKind.FIELD).unresolved(),
                "unresolved: " + model.unresolvedSamples());
    }
}
