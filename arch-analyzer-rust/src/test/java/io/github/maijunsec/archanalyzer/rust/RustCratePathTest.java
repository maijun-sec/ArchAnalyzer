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

package io.github.maijunsec.archanalyzer.rust;

import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.ReferenceKind;
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A path that names the project itself is a path inside the project.
 *
 * <p>Rust writes the way into its own tree with three words: {@code crate}
 * names the root of the crate, {@code self} names the module the name is
 * used in, and {@code super} names the module above it. A type that is
 * written with one of them stands for a type of the project, and the model
 * of the project holds it.
 */
class RustCratePathTest {

    /** The sample program. */
    private static final Path SAMPLE = Path.of("src", "test", "resources", "rust", "paths");

    @Test
    void thePathsThatNameTheProjectReachTheTypesOfTheProject() {
        SystemModel model = new RustFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
        List<String> edges = new ArrayList<>();
        for (Relation edge : model.relations()) {
            if (edge.kind() == RelationKind.REFER) {
                edges.add(edge.source().fqn() + " -> " + edge.target().fqn());
            }
        }
        edges.sort(String::compareTo);
        assertEquals(List.of(
                "paths.build(0) -> paths.Point",
                "paths.crate_export(1) -> paths.inner.Marked",
                "paths.crate_module(1) -> paths.inner.Marked",
                "paths.crate_point(1) -> paths.Point",
                "paths.imported(1) -> paths.inner.Marked",
                "paths.inner.own(1) -> paths.inner.Marked",
                "paths.inner.parent_point(1) -> paths.Point"),
                edges, "the types the paths of the project reach");
    }

    @Test
    void theTypesOfTheProjectAreNoGaps() {
        SystemModel model = new RustFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
        SystemModel.ReferenceCounts types = model.referenceCounts(ReferenceKind.TYPE);
        assertEquals(0, types.unresolved(),
                "a type that the path of the project names is not a gap: " + types);
        assertTrue(types.resolved() >= 7,
                "the paths of the project reach the types of the project: " + types);
    }
}
