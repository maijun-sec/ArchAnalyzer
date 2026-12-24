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
import io.github.maijunsec.archanalyzer.core.model.ReferenceKind;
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
 * A member that the inheritance reaches through two paths was taken for two
 * members.
 *
 * <p>The classes of a diamond share a base: "class Cmd(Left, Right)" reaches
 * the members of the base of "Left" and of the base of "Right", and they are
 * the same base. The frontend collected the member of the base once for each
 * of the two paths, and the call was then made on two members of the same
 * name: the call could not be told from another one, and it was counted as a
 * gap in the model - and the model does not miss it: the base holds the
 * member.
 */
class PythonDiamondInheritanceTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "diamond");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the member the inheritance reaches twice is not a gap")
    void theMemberTheInheritanceReachesTwiceIsNotAGap() {
        SystemModel model = model();

        // "self.enter_context(...)" calls the member of the common base,
        // and the model holds it.
        assertEquals(0, model.referenceCounts(ReferenceKind.CALL).unresolved(),
                "unresolved calls: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the call reaches the member of the common base")
    void theCallReachesTheMemberOfTheCommonBase() {
        SystemModel model = model();

        // The call reaches the member that the base declares, and not
        // nothing at all.
        boolean called = false;
        for (Relation relation : model.relations()) {
            if (relation.kind() == RelationKind.CALL
                    && relation.target().fqn().contains("enter_context")) {
                called = true;
            }
        }
        assertTrue(called, "the call of the member of the base: "
                + model.relations());
    }
}
