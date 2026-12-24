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
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A variable that holds the result of a call made on the result of
 * another call was given the type of the receiver of the last call.
 *
 * <p>A call may be made on the result of another call:
 * "get_default_environment().get_distribution(name)" holds what
 * "get_distribution" returns, and not what "get_default_environment"
 * returns. The frontend took the name in front of the first parenthesis
 * - the name of the first call of the chain - and asked what it returns,
 * so the variable was given the type of the environment.
 *
 * <p>The reads on the variable were then looked up in that type, and their
 * absence was counted as a gap in the model - and the model does not miss
 * them: the distribution holds the member, and the model holds the
 * distribution.
 */
class PythonCallChainTypeTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "chaincall");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the member the last call of the chain returns is not a gap")
    void theMemberTheLastCallOfTheChainReturnsIsNotAGap() {
        SystemModel model = model();

        // "existing.keep" reads a member of the distribution, and the
        // distribution is what the last call of the chain returns. The
        // member of the other distribution is a gap all the same: no
        // class declares it.
        assertEquals(Set.of("missing"),
                model.unresolvedSamples().stream()
                        .filter(sample -> sample.kind() == ReferenceKind.FIELD)
                        .map(sample -> sample.symbol())
                        .collect(Collectors.toSet()));
    }

    @Test
    @DisplayName("the type the last call of the chain returns is held")
    void theTypeTheLastCallOfTheChainReturnsIsHeld() {
        SystemModel model = model();

        // The class "Base" is a class of the project: it is held, and the
        // method it declares is a member of the model.
        TypeNode base = model.typeByFqn("data.Base").orElseThrow();
        assertEquals(List.of("keep(0)"),
                base.members().stream()
                        .map(member -> member.simpleName()
                                + "(" + member.parameterTypes().size() + ")")
                        .toList());
    }

    @Test
    @DisplayName("the type of the receiver of the last call is held as well")
    void theTypeOfTheReceiverOfTheLastCallIsHeldAsWell() {
        SystemModel model = model();

        // The class "Env" is a class of the project too: the frontend
        // must not lose it when it reads the chain.
        TypeNode env = model.typeByFqn("data.Env").orElseThrow();
        assertTrue(env.members().size() >= 2,
                "the members of the environment: " + env.members().size());
    }
}
