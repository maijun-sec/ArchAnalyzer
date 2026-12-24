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
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The names that a module binds outside of an assignment.
 *
 * <p>A module binds a name in more shapes than an assignment: a loop binds
 * the name it goes over, a "with" binds the name of the file it opens, an
 * "except" clause binds the name of the exception it caught and a walrus
 * binds the name it gives. Every one of them is a global of the module,
 * and the code that reads the name reads a global.
 *
 * <p>The name of a comprehension belongs to the comprehension and not to
 * the module, and the body of a lambda is a scope of its own.
 */
class PythonModuleStateTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "modulestate");

    /** The model of the sample. */
    private static final SystemModel MODEL =
            new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));

    @Test
    @DisplayName("the name that a loop binds is a global of the module")
    void theNameALoopBindsIsAGlobal() {
        assertTrue(globals().contains("item"),
                "the loop bound no global of the module: " + globals());
    }

    @Test
    @DisplayName("the name that a with binds is a global of the module")
    void theNameAWithBindsIsAGlobal() {
        assertTrue(globals().contains("handle"),
                "the with bound no global of the module: " + globals());
    }

    @Test
    @DisplayName("the name that an except clause binds is a global of the module")
    void theNameAnExceptClauseBindsIsAGlobal() {
        assertTrue(globals().contains("error"),
                "the clause bound no global of the module: " + globals());
    }

    @Test
    @DisplayName("the name that a walrus binds is a global of the module")
    void theNameAWalrusBindsIsAGlobal() {
        assertTrue(globals().contains("found"),
                "the walrus bound no global of the module: " + globals());
    }

    @Test
    @DisplayName("the name of a comprehension is not a global of the module")
    void theNameOfAComprehensionIsNotAGlobal() {
        assertFalse(globals().contains("square"),
                "the comprehension bound a global of the module: " + globals());
    }

    @Test
    @DisplayName("the code that reads the global of the module reaches it")
    void theCodeThatReadsTheGlobalReachesIt() {
        assertTrue(reads("modulestate::reads_the_name_of_the_loop(0)", "modulestate::item"),
                "the global of the loop was not reached");
        assertTrue(reads("modulestate::reads_the_name_of_the_with(0)", "modulestate::handle"),
                "the global of the with was not reached");
        assertTrue(reads("modulestate::reads_the_name_of_the_clause(0)", "modulestate::error"),
                "the global of the clause was not reached");
        assertTrue(reads("modulestate::reads_the_name_of_the_walrus(0)", "modulestate::found"),
                "the global of the walrus was not reached");
    }

    /** The globals of the module of the sample. */
    private static Set<String> globals() {
        return MODEL.packages().stream()
                .flatMap(pkg -> pkg.fields().stream())
                .map(StructuralNode::simpleName)
                .collect(Collectors.toSet());
    }

    /** Whether the member reads the global. */
    private static boolean reads(String source, String target) {
        for (Relation relation : MODEL.relations()) {
            if (relation.kind() == RelationKind.GLOBAL_ACCESS
                    && relation.source().fqn().equals(source)
                    && relation.target().fqn().equals(target)) {
                return true;
            }
        }
        return false;
    }
}
