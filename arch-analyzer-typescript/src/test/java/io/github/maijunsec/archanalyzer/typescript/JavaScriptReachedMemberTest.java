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
package io.github.maijunsec.archanalyzer.typescript;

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
 * A member that is not held by the class that reads it is held somewhere.
 *
 * <p>Two members of a project are not where the reading of them looks for
 * them, and the frontend reported both as gaps of the model:
 *
 * <ul>
 * <li>the function that a module hands out with `module.exports = async (npm,
 * opts) => { ... }` has no name of its own, so the model held no member for
 * it, and the call of the name that the importer binds it under landed on
 * nothing;</li>
 * <li>the member that a class leaves to the classes that derive from it is
 * held by one of them, and the frontend looked for it in the class that was
 * written only.</li>
 * </ul>
 *
 * <p>The first one is found and the call lands on it. The second one is
 * found as well, but no edge is drawn: the frontend cannot say which of the
 * derived classes holds it, and a wrong edge is worse than none.
 */
class JavaScriptReachedMemberTest {

    private static final Path MODULE_FUNCTION = Path.of("src", "test", "resources", "modulefn");
    private static final Path DERIVED_MEMBER = Path.of("src", "test", "resources", "derivedmember");

    private SystemModel model(Path sample) {
        return new JavaScriptFrontend().parse(ParseRequest.ofSources(List.of(sample)));
    }

    @Test
    @DisplayName("the function that a module hands out is a member of its package")
    void theFunctionTheModuleHandsOutIsAMember() {
        SystemModel model = model(MODULE_FUNCTION);

        assertEquals(0, model.unresolvedReferences(),
                "the references that were not found: " + model.unresolvedSamples());
        assertEquals(1.0, model.resolutionRatio(), 1e-9);
        assertTrue(hasRelation(model, RelationKind.CALL,
                        "src.commands.Whoami.run(0)", "src.utils.get-identity(2)"),
                "the call of the name that binds the function does not reach it");
    }

    @Test
    @DisplayName("the member that the derived classes hold is found from the class that reads it")
    void theMemberTheDerivedClassesHoldIsFound() {
        SystemModel model = model(DERIVED_MEMBER);

        assertEquals(0, model.unresolvedReferences(),
                "the references that were not found: " + model.unresolvedSamples());
        assertEquals(1.0, model.resolutionRatio(), 1e-9);
        assertFalse(hasRelation(model, RelationKind.CALL,
                        "src.BaseCmd.run(0)", "src.Install.exec(1)"),
                "the frontend may not say which of the derived classes holds the member");
    }

    // ---- helpers -------------------------------------------------------------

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