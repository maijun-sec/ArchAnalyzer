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
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The function of a module that a body reads
 *
 * <p>The members of a module are its global variables and its classes, and a
 * body may read a function of it: "shlex.quote" reads the function
 * "quote" of the module "shlex". The model holds the function, and the
 * read of it named no member of the model: the read was a gap.
 *
 * <p>The name of the module may be the name of a class of it as well - the
 * module "lexer" holds the class "lexer" - and then the name of the
 * receiver names the class and not the module. The import binds the name
 * to the module, and the module wins.
 */
class PythonModuleFunctionReadTest {

    /** The sample: the functions of a module that a body reads. */
    private static final Path SAMPLE = Path.of("src", "test", "resources",
            "r76modfunc");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    /** The member of the model that has the given qualified name. */
    private BehaviouralNode member(SystemModel model, String fqn) {
        for (PackageNode pkg : model.packages()) {
            for (BehaviouralNode candidate : pkg.members()) {
                if (candidate.fqn().equals(fqn)) {
                    return candidate;
                }
            }
        }
        throw new AssertionError("the model holds no member " + fqn);
    }

    @Test
    @DisplayName("the function of a module that a body reads is no gap")
    void theFunctionOfAModuleThatABodyReadsIsNoGap() {
        SystemModel model = model();

        // "tools.quote" reads the function "quote" of the module "tools",
        // and the model holds the function: the read is not a gap.
        assertEquals(2, model.referenceCounts(ReferenceKind.FIELD).total(),
                "the reads of the model");
        assertEquals(0, model.referenceCounts(ReferenceKind.FIELD).unresolved(),
                "unresolved: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the module wins over the class of the same name")
    void theModuleWinsOverTheClassOfTheSameName() {
        SystemModel model = model();

        // The module "lexer" holds the class "lexer" as well, and the name
        // of the receiver names the module: the import binds the name to
        // the module, and the class of the same name is a different class.
        assertTrue(model.types().stream()
                        .anyMatch(type -> type.simpleName().equals("lexer")),
                "the model holds no class of the module");
        assertEquals(List.of(),
                model.unresolvedSamples().stream()
                        .map(gap -> gap.kind() + ":" + gap.symbol())
                        .toList(),
                "gaps: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the model holds the function that the body reads")
    void theModelHoldsTheFunctionThatTheBodyReads() {
        SystemModel model = model();

        // The two functions of the two modules are members of the model,
        // and the body reads them.
        assertEquals("tools::quote(1)", member(model, "tools::quote(1)").fqn());
        assertEquals("lexer::helper(1)", member(model, "lexer::helper(1)").fqn());
    }
}
