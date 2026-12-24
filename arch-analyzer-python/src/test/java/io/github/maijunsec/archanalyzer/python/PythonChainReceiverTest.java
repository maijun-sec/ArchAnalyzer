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
 * The first link of a chain of calls was taken for the receiver of the last
 * call.
 *
 * <p>"self.add_paragraph().add_run()" is a chain of two calls: the first one
 * is made on the receiver of the member, and the second one is made on the
 * result of the first. The frontend read the receiver of the chain as a call
 * and asked what it returns, so the member that is called on the result was
 * looked for in the wrong class, was not found there, and the call was
 * counted as a gap in the model - and the model does not miss it: the class
 * that the chain returns holds the member.
 */
class PythonChainReceiverTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "chainreceiver");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the call on the result of the chain is not a gap")
    void theCallOnTheResultOfTheChainIsNotAGap() {
        SystemModel model = model();

        // "run.add_picture(...)" calls a member of the class that the
        // chain returns, and the model holds it.
        assertEquals(0, model.referenceCounts(ReferenceKind.CALL).unresolved(),
                "unresolved calls: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the call reaches the member of the class the chain returns")
    void theCallReachesTheMemberOfTheClassTheChainReturns() {
        SystemModel model = model();

        // The call reaches the member that the class declares, and not
        // nothing at all.
        boolean called = false;
        for (Relation relation : model.relations()) {
            if (relation.kind() == RelationKind.CALL
                    && relation.target().fqn().equals("shop.Run.add_picture(1)")) {
                called = true;
            }
        }
        assertTrue(called, "the call of the member of the class: "
                + model.relations());
    }
}
