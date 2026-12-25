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
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The name of a partial names no class of the project
 *
 * <p>A module may bind a name to a partial of the standard library:
 * "spawn_all = partial(spawn, \"-m\", \"asyncio\")" binds the name
 * "spawn_all" to a partial that calls "spawn". The name names an object
 * of the library, and the call of the partial is the call of the function
 * that it wraps.
 *
 * <p>The model believed the class of the partial: the call built an
 * object of the library, and the reads on the result of the call were
 * looked up in that class - and their absence was counted as a gap of
 * the model.
 *
 */
class PythonPartialCallTest {

    /** The sample: a module that binds a partial, and the library of it. */
    private static final Path SAMPLE = Path.of("src", "test", "resources",
            "r83partialcall");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    private boolean hasRelation(SystemModel model, RelationKind kind,
                                String source, String target) {
        for (Relation relation : model.relations()) {
            if (relation.kind() == kind
                    && relation.source().fqn().equals(source)
                    && relation.target().fqn().equals(target)) {
                return true;
            }
        }
        return false;
    }

    @Test
    @DisplayName("the call of a partial is the call of the function it wraps")
    void theCallOfAPartialIsTheCallOfTheFunctionItWraps() {
        SystemModel model = model();

        // The partial builds a process, and the read of its attribute is
        // the read of the attribute of the process.
        assertTrue(hasRelation(model, RelationKind.ACCESS,
                        "pkg.Runner.run(0)", "pkg.Process.stdin"),
                "the read of the attribute of the process");

        // The read of the other attribute of the process is the read of
        // the attribute of the process as well.
        assertTrue(hasRelation(model, RelationKind.ACCESS,
                        "pkg.Runner.run(0)", "pkg.Process.returncode"),
                "the read of the other attribute of the process");

        assertEquals(List.of(), model.unresolvedSamples().stream()
                .map(gap -> gap.kind() + ":" + gap.symbol()).toList(),
                "gaps: " + model.unresolvedSamples());
    }
}