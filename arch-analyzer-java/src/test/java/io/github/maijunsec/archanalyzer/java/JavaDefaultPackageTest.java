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

package io.github.maijunsec.archanalyzer.java;

import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The default package keeps its relations.
 *
 * <p>A class in the default package has no package in its qualified name,
 * while the model names the package it is in. The two names are not the same,
 * and the frontend has to reconcile them: a type of the default package that
 * is treated as a type of a library loses every relation it has, and the
 * model of the project then says that the project is not coupled to
 * anything.
 */
class JavaDefaultPackageTest {

    private static final Path DEFAULT_PACKAGE = Path.of("src", "test", "resources", "defaultpkg");

    private static SystemModel model;

    @BeforeAll
    static void analyzeTheDefaultPackage() {
        if (!Files.isDirectory(DEFAULT_PACKAGE)) {
            return;
        }
        model = new JavaParserFrontend().parse(ParseRequest.ofSources(List.of(DEFAULT_PACKAGE)));
    }

    @Test
    @DisplayName("the types of the default package are part of the model")
    void keepsTheTypesOfTheDefaultPackage() {
        assertNotNull(model, "the sample of the default package was not analyzed");
        assertEquals(2, model.types().size(),
                "types of the default package: " + model.types().size());
    }

    @Test
    @DisplayName("the calls of the default package are relations")
    void keepsTheCallsOfTheDefaultPackage() {
        long calls = model.relations().stream()
                .filter(relation -> relation.kind() == RelationKind.CALL)
                .count();
        assertEquals(2, calls, "call relations of the default package: " + calls);
    }

    @Test
    @DisplayName("the accesses and the references of the default package are relations")
    void keepsTheAccessesAndTheReferences() {
        long accesses = model.relations().stream()
                .filter(relation -> relation.kind() == RelationKind.ACCESS)
                .count();
        long references = model.relations().stream()
                .filter(relation -> relation.kind() == RelationKind.REFER)
                .count();
        assertTrue(accesses >= 3, "access relations of the default package: " + accesses);
        assertTrue(references >= 1, "reference relations of the default package: " + references);
    }

    @Test
    @DisplayName("a member of the default package reaches the state of the other type")
    void keepsTheForeignData() {
        BehaviouralNode run = methodNamed(typeNamed("Sample"), "run");
        assertTrue(run.accessesForeignData().stream()
                        .anyMatch(access -> access.endsWith("Helper#total")),
                "the foreign data of run: " + run.accessesForeignData());
        assertTrue(run.calledMethods().stream()
                        .anyMatch(call -> call.contains("Helper.add")),
                "the calls of run: " + run.calledMethods());
    }

    private TypeNode typeNamed(String name) {
        return model.types().stream()
                .filter(type -> type.simpleName().equals(name))
                .findFirst()
                .orElseThrow(() -> new AssertionError("the model has no type " + name));
    }

    private BehaviouralNode methodNamed(TypeNode type, String name) {
        return type.members().stream()
                .filter(member -> member.simpleName().equals(name))
                .findFirst()
                .orElseThrow(() -> new AssertionError(
                        "the type " + type.fqn() + " has no member " + name));
    }
}
