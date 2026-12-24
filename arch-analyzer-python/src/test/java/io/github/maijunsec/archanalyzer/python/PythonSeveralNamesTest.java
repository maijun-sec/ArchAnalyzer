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
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The globals that an assignment of several names declares
 *
 * <p>The module level of Python binds the globals of the module, and an
 * assignment that binds several names at once declares each of them:
 * "KEEP, CONFORM, STRICT = 0, 1, 2" declares three globals of the module.
 * A name that the module binds itself - a function, a class or an import -
 * stands for what the module binds, and not for the global variable of
 * another module that carries the same name.
 */
class PythonSeveralNamesTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "r88globals");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the globals that the assignment of several names declares are held")
    void theGlobalsThatTheAssignmentOfSeveralNamesDeclaresAreHeld() {
        SystemModel model = model();

        // "KEEP, CONFORM, STRICT = 0, 1, 2" declares three globals.
        List<String> globals = model.packageByFqn("zoo").orElseThrow().fields().stream()
                .map(field -> field.fqn())
                .toList();
        assertEquals(3, globals.size(), "the globals of the module: " + globals);
        assertTrue(globals.containsAll(List.of("zoo.first::KEEP",
                        "zoo.first::CONFORM", "zoo.first::STRICT")),
                "the globals of the module: " + globals);
    }

    @Test
    @DisplayName("the read of such a global reaches it")
    void theReadOfSuchAGlobalReachesIt() {
        SystemModel model = model();

        // "return STRICT" reads the global of the module.
        assertTrue(hasRelation(model, RelationKind.GLOBAL_ACCESS,
                        "zoo.first::read(0)", "zoo.first::STRICT"),
                "the read did not reach the global of the module: "
                        + relations(model));
    }

    @Test
    @DisplayName("the name that the module binds itself is not a global of another module")
    void theNameThatTheModuleBindsItselfIsNotAGlobalOfAnotherModule() {
        SystemModel model = model();

        // The module "second" binds the name "KEEP" with a function of its
        // own, and the read reaches that function, not the global of the
        // module "first".
        assertFalse(hasRelation(model, RelationKind.GLOBAL_ACCESS,
                        "zoo.second::read(0)", "zoo.first::KEEP"),
                "the read reached the global of the other module: "
                        + relations(model));
        assertTrue(hasRelation(model, RelationKind.CALL,
                        "zoo.second::read(0)", "zoo.second::KEEP(0)"),
                "the read did not reach the function of the own module: "
                        + relations(model));
    }

    @Test
    @DisplayName("the name that an import binds to a module is not a global of another module")
    void theNameThatAnImportBindsToAModuleIsNotAGlobalOfAnotherModule() {
        SystemModel model = model();

        // The module "third" binds the name "first" to the module
        // "zoo/first.py", and the read reaches that module and not the
        // global "first" of the package "park".
        assertFalse(hasRelation(model, RelationKind.GLOBAL_ACCESS,
                        "zoo.third::read(0)", "park.pond::first"),
                "the read reached the global of the other package: "
                        + relations(model));
    }

    @Test
    @DisplayName("the name that an import binds to a function is not a global of another module")
    void theNameThatAnImportBindsToAFunctionIsNotAGlobalOfAnotherModule() {
        SystemModel model = model();

        // The module "fifth" binds the name "KEEP" to the function of the
        // module "zoo/second.py", and the read reaches that function and
        // not the global "KEEP" of the module "zoo/first.py".
        assertFalse(hasRelation(model, RelationKind.GLOBAL_ACCESS,
                        "zoo.fifth::read(0)", "zoo.first::KEEP"),
                "the read reached the global of the other module: "
                        + relations(model));
        assertTrue(hasRelation(model, RelationKind.CALL,
                        "zoo.fifth::read(0)", "zoo.second::KEEP(0)"),
                "the read did not reach the function of the other module: "
                        + relations(model));
    }

    /** Whether the model holds the edge. */
    private static boolean hasRelation(SystemModel model,
                                       RelationKind kind,
                                       String source,
                                       String target) {
        for (var relation : model.relations()) {
            if (relation.kind() == kind
                    && relation.source().fqn().equals(source)
                    && relation.target().fqn().equals(target)) {
                return true;
            }
        }
        return false;
    }

    /** The edges of the model. */
    private static List<String> relations(SystemModel model) {
        return model.relations().stream()
                .map(relation -> relation.kind() + " "
                        + relation.source().fqn() + " -> "
                        + relation.target().fqn())
                .toList();
    }
}
