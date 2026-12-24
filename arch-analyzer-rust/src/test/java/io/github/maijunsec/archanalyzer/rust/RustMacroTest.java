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
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */

package io.github.maijunsec.archanalyzer.rust;

import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The ground truth of the macros of a module.
 *
 * <p>The grammar reads the body of a macro: the patches of the grammar give
 * it the repetition operator of the macros and the tilde of their patterns,
 * so a file that holds macros is read without an error.
 */
class RustMacroTest {

    /** The sample program. */
    private static final Path SAMPLE = Path.of("src", "test", "resources", "rust", "macro");

    @Test
    void theFileOfTheMacrosIsReadWithoutAnError() {
        ByteArrayOutputStream caught = new ByteArrayOutputStream();
        PrintStream before = System.err;
        SystemModel model;
        try {
            System.setErr(new PrintStream(caught, true, StandardCharsets.UTF_8));
            model = new RustFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
        } finally {
            System.setErr(before);
        }
        String said = caught.toString(StandardCharsets.UTF_8);
        assertFalse(said.contains("[rust error]"),
                "the file of the macros was read with an error: " + said);
        assertNotNull(model);
    }

    @Test
    void theMacroIsAMemberOfItsModule() {
        SystemModel model = new RustFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
        PackageNode root = model.packageByFqn("macro").orElseThrow();
        List<String> names = root.members().stream().map(BehaviouralNode::simpleName).toList();
        assertTrue(names.contains("twice"), "the macro is not a member of its module: " + names);
        assertTrue(names.contains("pick"), "the macro is not a member of its module: " + names);
    }

    @Test
    void theSizeOfTheMacroKeepsTheNumberOfItsLines() {
        SystemModel model = new RustFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
        PackageNode root = model.packageByFqn("macro").orElseThrow();
        BehaviouralNode macro = root.members().stream()
                .filter(m -> m.simpleName().equals("twice"))
                .findFirst()
                .orElseThrow();
        // The macro stands on the five lines it is written on, from the
        // keyword to the brace that closes it.
        assertEquals(5, macro.loc());
        assertEquals(5, macro.nloc());
    }
}