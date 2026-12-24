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
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The extractor has to read the modern syntax of Python.
 *
 * <p>A comprehension keeps its conditions on the generators and a match case
 * has no line of its own. When the extractor reached for a field that is not
 * there, it raised, and the whole module dropped out of the model silently:
 * the report showed fewer types, and nothing said why.
 */
class PythonModernSyntaxTest {

    private static final Path MODERN = Path.of("src", "test", "resources", "modern");

    private record Parsed(SystemModel model, String errors) {
    }

    /** Parses the module and keeps what the extractor wrote to the error stream. */
    private static Parsed parse() {
        ByteArrayOutputStream captured = new ByteArrayOutputStream();
        PrintStream previous = System.err;
        System.setErr(new PrintStream(captured, true, StandardCharsets.UTF_8));
        try {
            PythonFrontend frontend = new PythonFrontend();
            SystemModel model = frontend.parse(ParseRequest.ofSources(List.of(MODERN)));
            return new Parsed(model, captured.toString(StandardCharsets.UTF_8));
        } finally {
            System.setErr(previous);
        }
    }

    @Test
    @DisplayName("a module with a comprehension and a match statement is not lost")
    void keepsTheWholeModule() {
        Parsed parsed = parse();
        assertFalse(parsed.errors().contains("[python error]"), parsed.errors());
        assertEquals(1, parsed.model().types().size(), parsed.model().types().toString());

        TypeNode basket = parsed.model().typeByFqn("shapes.Basket").orElseThrow();
        assertEquals("Basket", basket.simpleName());
        assertEquals("shapes", basket.owningPackage().fqn());
        assertEquals(List.of("__init__(1)", "discounted(1)", "first(1)"),
                basket.members().stream()
                        .map(member -> member.simpleName() + "("
                                + member.parameterTypes().size() + ")")
                        .toList());
    }

    @Test
    @DisplayName("the condition of a comprehension is a decision")
    void countsTheComprehension() {
        BehaviouralNode discounted = parse().model().typeByFqn("shapes.Basket").orElseThrow()
                .memberByFqn("shapes.Basket.discounted(1)");
        // One base and the condition of the comprehension.
        assertEquals(2, discounted.cyclomaticComplexity());
    }

    @Test
    @DisplayName("every case of a match statement is a decision")
    void countsTheMatchCases() {
        BehaviouralNode first = parse().model().typeByFqn("shapes.Basket").orElseThrow()
                .memberByFqn("shapes.Basket.first(1)");
        // One base and the three cases.
        assertEquals(4, first.cyclomaticComplexity());
        // The match statement opens a level of its own.
        assertEquals(1, first.maxNestingDepth());
        assertTrue(first.loc() > 0);
    }
}
