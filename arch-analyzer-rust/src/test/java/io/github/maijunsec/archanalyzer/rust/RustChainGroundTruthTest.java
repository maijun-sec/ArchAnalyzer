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
import io.github.maijunsec.archanalyzer.core.metrics.MetricContext;
import io.github.maijunsec.archanalyzer.core.metrics.impl.RelationShapeMetrics;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The ground truth of the chains of calls of Rust.
 *
 * <p>A chain is a call that is made on the result of another call, as in
 * {@code a.b().c()}. It spreads one request over several objects, which is
 * what the core counts as a message chain. The frontend of Rust keeps the
 * chains of the calls of a member, so that the measure of the length of the
 * chain is not zero on Rust and the rule of the message chains can fire.
 *
 * <p>The expectations of this test are written by hand, from the sample
 * program and from the definitions of the measures, and not copied from the
 * output of the frontend. The sample holds four members:
 *
 * <ul>
 *   <li>{@code walk} walks a chain of six calls: the reading of the
 *       attribute {@code leaf} is not a link of the chain, for it is not a
 *       call, so the five calls of {@code next} and the one of
 *       {@code value} are the six links of it;</li>
 *   <li>{@code apart} makes two calls that stand on their own: neither of
 *       them is made on the result of the other, so there is no chain;</li>
 *   <li>{@code unknown} makes a call whose receiver type is not written
 *       down: the type of the variable is not written, so the call reaches
 *       no member of the project and no chain is recorded;</li>
 *   <li>{@code broken} walks a chain whose second link cannot be resolved:
 *       the type the first link returns is not a type of the project, so
 *       the whole chain is left out;</li>
 *   <li>{@code plain} walks a chain whose first link is a call made by its
 *       path: a call by its path is a link of the chain as well.</li>
 * </ul>
 */
class RustChainGroundTruthTest {

    /** The sample program. */
    private static final Path SAMPLE = Path.of("src", "test", "resources", "rust", "chains");

    /** The model of the sample program. */
    private static SystemModel model() {
        return new RustFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    /** The member of the sample that carries the given name. */
    private static BehaviouralNode member(SystemModel model, String name) {
        TypeNode chained = model.typeByFqn("chains.Chained").orElseThrow();
        return chained.members().stream()
                .filter(candidate -> candidate.simpleName().equals(name))
                .findFirst()
                .orElseThrow();
    }

    /** The length of the longest chain of the given member. */
    private static int chainLength(SystemModel model, BehaviouralNode member) {
        return new MetricContext(model)
                .value(new RelationShapeMetrics.ChainLength(), member)
                .intValue();
    }

    @Test
    @DisplayName("the chain of six calls is the longest chain of the member that walks it")
    void theChainOfSixCallsIsTheLongestOne() {
        SystemModel model = model();
        BehaviouralNode walk = member(model, "walk");

        // The chain holds six links: the five calls of `next` and the one
        // of `value`. The length of a chain is the number of the calls on
        // it, so chain_length = 6.
        assertEquals(6, chainLength(model, walk),
                "the length of the longest chain of the member that walks it");

        // The chain is the list of the qualified names of the calls that
        // form it, the receiver of the chain first: the five calls of
        // `next` come first and the call of `value` comes last. The
        // reading of the attribute `leaf` is not a link of it, for it is
        // not a call.
        assertEquals(List.of(List.of(
                "chains.Leaf.next(0)",
                "chains.Leaf.next(0)",
                "chains.Leaf.next(0)",
                "chains.Leaf.next(0)",
                "chains.Leaf.next(0)",
                "chains.Leaf.value(0)")), walk.callChains(),
                "the chain of the member that walks it");
    }

    @Test
    @DisplayName("a call whose receiver type is not written down makes no chain")
    void aCallWhoseReceiverTypeIsNotWrittenDownMakesNoChain() {
        SystemModel model = model();
        BehaviouralNode unknown = member(model, "unknown");

        // The type of the variable `leaf` is not written down, so the
        // type of the receiver of the call is not known: the call reaches
        // no member of the project, and a call that reaches none is not a
        // link of a chain. The member holds no chain at all, so
        // chain_length = 0.
        assertEquals(List.of(), unknown.callChains(),
                "the chains of the member whose receiver type is not written down");
        assertEquals(0, chainLength(model, unknown),
                "the length of the longest chain of the member whose receiver type is not written down");
    }

    @Test
    @DisplayName("two calls that stand on their own make no chain")
    void twoCallsThatStandOnTheirOwnMakeNoChain() {
        SystemModel model = model();
        BehaviouralNode apart = member(model, "apart");

        // Neither of the two calls is made on the result of the other, so
        // neither of them is a link of a chain: a chain needs two calls at
        // least. The member holds no chain at all, so chain_length = 0.
        assertEquals(List.of(), apart.callChains(),
                "the chains of the member that makes two calls that stand on their own");
        assertEquals(0, chainLength(model, apart),
                "the length of the longest chain of the member that makes two calls that stand on their own");
    }

    @Test
    @DisplayName("a call made by its path is a link of the chain as well")
    void aCallMadeByItsPathIsALinkOfTheChainAsWell() {
        SystemModel model = model();
        BehaviouralNode plain = member(model, "plain");

        // The chain holds two links: the call made by its path and the call
        // made on the value it returns. The name of the free function is
        // the qualified name of the member it reaches.
        assertEquals(List.of(List.of(
                "chains.make_leaf(0)",
                "chains.Leaf.value(0)")), plain.callChains(),
                "the chain of the member whose first link is a call made by its path");
        assertEquals(2, chainLength(model, plain),
                "the length of the longest chain of the member whose first link is a call made by its path");
    }

    @Test
    @DisplayName("a chain whose link cannot be resolved is left out")
    void aChainWhoseLinkCannotBeResolvedIsLeftOut() {
        SystemModel model = model();
        BehaviouralNode broken = member(model, "broken");

        // The first link of the chain is resolved, and the second one is
        // not: the type the first link returns is not a type of the
        // project, so the receiver of the second link is not known. One
        // unresolved call leaves the whole chain unknown, so the chain is
        // left out entirely and chain_length = 0.
        assertEquals(List.of(), broken.callChains(),
                "the chains of the member whose chain cannot be resolved");
        assertEquals(0, chainLength(model, broken),
                "the length of the longest chain of the member whose chain cannot be resolved");
    }
}
