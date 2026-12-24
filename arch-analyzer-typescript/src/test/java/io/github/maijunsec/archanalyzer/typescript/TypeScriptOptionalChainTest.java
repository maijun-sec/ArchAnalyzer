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
import io.github.maijunsec.archanalyzer.core.frontend.SourceFrontend;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The optional chain is a decision point.
 *
 * <p>The optional chain stops the path when the receiver is null or undefined:
 * the call of a?.b() runs only when a is there, so it opens an alternative
 * path of its own. It is the same kind of decision that the nullish
 * coalescing operator is, and the same kind that the branches of the other
 * seven languages are.
 *
 * <p>The TypeScript family did not agree about it, and the test was written
 * because of that: the same code came out with a smaller complexity in
 * TypeScript and in JavaScript than it did in the other languages.
 */
class TypeScriptOptionalChainTest {

    private static final Path TYPESCRIPT = Path.of("src", "test", "resources", "optionalchain");
    private static final Path JAVASCRIPT = Path.of("src", "test", "resources", "joptionalchain");

    @Test
    @DisplayName("the optional chain and the nullish coalescing are decision points")
    void theOptionalChainAndTheNullishCoalescingAreDecisionPoints() {
        // One base, the optional chain and the nullish coalescing.
        assertEquals(3, complexity(new TypeScriptFrontend(), TYPESCRIPT, "chained"));
    }

    @Test
    @DisplayName("the receiver that is always there opens no path")
    void theReceiverThatIsAlwaysThereOpensNoPath() {
        // One base and nothing else.
        assertEquals(1, complexity(new TypeScriptFrontend(), TYPESCRIPT, "plain"));
    }

    @Test
    @DisplayName("the optional chain of JavaScript is a decision point as well")
    void theOptionalChainOfJavaScriptIsADecisionPointAsWell() {
        // One base, the optional chain and the nullish coalescing.
        assertEquals(3, complexity(new JavaScriptFrontend(), JAVASCRIPT, "chained"));
    }

    @Test
    @DisplayName("the receiver that is always there opens no path in JavaScript either")
    void theReceiverThatIsAlwaysThereOpensNoPathInJavaScriptEither() {
        // One base and nothing else.
        assertEquals(1, complexity(new JavaScriptFrontend(), JAVASCRIPT, "plain"));
    }

    /** The complexity of the member with the given simple name. */
    private static int complexity(SourceFrontend frontend, Path sample, String name) {
        SystemModel model = frontend.parse(ParseRequest.ofSources(List.of(sample)));
        for (TypeNode type : model.types()) {
            for (BehaviouralNode member : type.members()) {
                if (member.simpleName().equals(name)) {
                    return member.cyclomaticComplexity();
                }
            }
        }
        throw new AssertionError("the model has no member " + name);
    }
}
