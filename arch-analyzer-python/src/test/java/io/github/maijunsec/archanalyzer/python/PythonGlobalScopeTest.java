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
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The scope of the names of Python, and the globals that a member reads.
 *
 * <p>The scope rules of the language decide whether a name is a global: a
 * name that the body reads and that no local name hides is a global, and a
 * name that a {@code global} declaration names is one even where the body
 * writes to it. An attribute of the own type is not a name of the program:
 * {@code self.total} does not read the module level {@code total}.
 *
 * <p>The scope of the names is read from the parse tree and not from the text
 * of the file, so a name that only stands in a comment or in a string is not
 * a read either.
 */
class PythonGlobalScopeTest {

    /** The sample: a global, an attribute of the same name and a declaration. */
    private static final Path SAMPLE = Path.of("src", "test", "resources", "scope");

    /** The model of the sample. */
    private static final SystemModel MODEL =
            new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));

    @Test
    @DisplayName("an attribute of the own type is not a read of the global")
    void anAttributeOfTheOwnTypeIsNotARead() {
        assertFalse(reads("_root.Helper.add(1)", "scope::total"),
                "the attribute of the own type was counted as a read of the global");
    }

    @Test
    @DisplayName("the global declaration says that the name is the global")
    void theGlobalDeclarationSaysThatTheNameIsTheGlobal() {
        assertTrue(reads("_root.Helper.bump(0)", "scope::total"),
                "the read of the global was missed");
    }

    @Test
    @DisplayName("a local variable of the same name hides the global")
    void aLocalVariableHidesTheGlobal() {
        assertFalse(reads("_root.Helper.shadow(0)", "scope::total"),
                "the global was counted although a local variable hides it");
    }

    @Test
    @DisplayName("a function of the module reads the global")
    void aFunctionOfTheModuleReadsTheGlobal() {
        assertTrue(reads("scope::read_global(0)", "scope::total"),
                "the read of the global was missed");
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
