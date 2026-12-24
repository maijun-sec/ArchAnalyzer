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

package io.github.maijunsec.archanalyzer.cxx;

import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The constructs that are decision points.
 *
 * <p>The definition is the one the metric definitions of this repository
 * write down: one plus the decision points, and a decision point is a branch,
 * a loop, a case, a catch clause, the ternary expression or a short-circuit
 * operator. A try block is not one of them, because the catch clauses beside
 * it are the alternatives to the block.
 */
class CxxDecisionTest {

    private static final Path DECISIONS = Path.of("src", "test", "resources", "decisions");

    private static SystemModel model() {
        return new ClangFrontend().parse(ParseRequest.ofSources(List.of(DECISIONS)));
    }

    @Test
    @DisplayName("a branch, a short circuit and a ternary are decision points")
    void countsTheBranches() {
        // One base, the branch and the short circuit.
        assertEquals(3, complexity("guarded(2)"));
        // One base and the ternary.
        assertEquals(2, complexity("chosen(1)"));
    }

    @Test
    @DisplayName("every case of a switch is a decision point")
    void countsTheCases() {
        // One base, the two cases and the default.
        assertEquals(4, complexity("counted(1)"));
    }

    @Test
    @DisplayName("the catch clauses are the decision points of a try")
    void countsTheCatchClauses() {
        // One base, the branch and the two catch clauses. The try block
        // itself is not a decision point.
        assertEquals(4, complexity("guardedByTry(1)"));
    }

    /** The complexity of the member with the given qualified name. */
    private static int complexity(String fqn) {
        SystemModel model = model();
        for (PackageNode pkg : model.packages()) {
            for (BehaviouralNode member : pkg.members()) {
                if (member.fqn().equals(fqn)) {
                    return member.cyclomaticComplexity();
                }
            }
        }
        for (BehaviouralNode member : model.types().stream()
                .flatMap(type -> type.members().stream()).toList()) {
            if (member.fqn().equals(fqn)) {
                return member.cyclomaticComplexity();
            }
        }
        throw new AssertionError("the model has no member " + fqn);
    }
}
