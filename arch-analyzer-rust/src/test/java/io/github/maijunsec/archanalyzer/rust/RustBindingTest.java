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
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The name that a use declaration binds is the name it stands for.
 *
 * <p>Rust writes <code>use {Number};</code> to bind a name that stands
 * for a name of the scope, and <code>use crate::inner::Name;</code> to
 * bind a name that stands for a name of another module. The frontend
 * stopped at the binding and did not follow the name it stands for.
 */
class RustBindingTest {

    /** The sample program. */
    private static final Path SAMPLE = Path.of("src", "test", "resources", "rust", "binding");

    @Test
    void theNameBoundAtTheRootOfTheCrateIsTheNameOfTheCrateRoot() {
        SystemModel model = new RustFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
        assertTrue(hasRelation(model, RelationKind.REFER,
                "binding.inner.read(1)", "binding.Number"),
                "the name bound at the root of the crate does not reach the module that uses it");
        assertEquals(0, model.referenceCounts(ReferenceKind.TYPE).unresolved(),
                "the name bound at the root of the crate is not a gap: "
                + model.referenceCounts(ReferenceKind.TYPE));
    }

    @Test
    void theNameTheGlobHandsOutComesFromTheCrateThatBindsIt() {
        SystemModel model = new RustFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
        assertEquals(1, model.referenceCounts(ReferenceKind.TYPE).total(),
                "the name of another crate is not a reference of the model: "
                + model.referenceCounts(ReferenceKind.TYPE));
        assertEquals(0, model.referenceCounts(ReferenceKind.TYPE).unresolved(),
                "the name the glob hands out comes from another crate: "
                + model.referenceCounts(ReferenceKind.TYPE));
    }

    @Test
    void theNameBoundInTurnComesFromTheCrateThatBindsIt() {
        SystemModel model = new RustFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
        SystemModel.ReferenceCounts types = model.referenceCounts(ReferenceKind.TYPE);
        assertEquals(1, types.total(),
                "the name of another crate is not a reference of the model: " + types);
        assertEquals(1, types.resolved(),
                "the name of the crate root is the one that is resolved: " + types);
        assertEquals(0, types.unresolved(),
                "the name that is bound in turn comes from another crate: " + types);
    }

    /** Whether the model holds an edge of a kind between two entities. */
    private static boolean hasRelation(SystemModel model, RelationKind kind,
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
}
