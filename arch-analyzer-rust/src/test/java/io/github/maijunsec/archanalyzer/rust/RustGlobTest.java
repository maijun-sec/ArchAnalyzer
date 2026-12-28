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
 * A glob hands out every name of a module, and a macro invocation holds
 * the declarations of the module.
 *
 * <p>Rust writes <code>pub use inner::*;</code> to hand the names of a
 * module out: the module that writes it holds every name of the module it
 * names. The frontend read the names a use declaration names one by one,
 * and a star names none of them.
 *
 * <p>A macro invocation may hold the declarations of the module that
 * holds it, and the frontend read no macro at all.
 */
class RustGlobTest {

    /** The sample program. */
    private static final Path SAMPLE = Path.of("src", "test", "resources", "rust", "glob");

    @Test
    void theNamesOfTheModuleAreHeldByTheOneThatHandsThemOut() {
        SystemModel model = new RustFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
        assertTrue(hasRelation(model, RelationKind.REFER,
                "glob.deep.read(1)", "glob.inner.Number"),
                "the name the glob hands out does not reach the module that uses it");
        assertEquals(0, model.referenceCounts(ReferenceKind.TYPE).unresolved(),
                "the name the glob hands out is not a gap: "
                + model.referenceCounts(ReferenceKind.TYPE));
    }

    @Test
    void theDeclarationOfTheBodyOfAMacroIsHeldByTheModule() {
        SystemModel model = new RustFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
        assertTrue(hasRelation(model, RelationKind.REFER,
                "glob.deep.count(1)", "glob.Count"),
                "the declaration the body of the macro holds does not reach the module");
        assertEquals(0, model.referenceCounts(ReferenceKind.TYPE).unresolved(),
                "the declaration the body of the macro holds is not a gap: "
                + model.referenceCounts(ReferenceKind.TYPE));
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
