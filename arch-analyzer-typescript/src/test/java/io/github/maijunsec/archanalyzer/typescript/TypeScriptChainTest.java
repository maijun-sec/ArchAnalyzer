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

import io.github.maijunsec.archanalyzer.core.analysis.Analyzer;
import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.metrics.MetricContext;
import io.github.maijunsec.archanalyzer.core.metrics.MetricRegistry;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The chains of calls of a member of TypeScript.
 *
 * <p>A chain is a call that walks through the objects of the project before
 * it reaches the one it wants, as in a.b.c(). Every link of the walk is a
 * link of the chain, and the length of the chain is the measure the rule of
 * the message chains is written over.
 */
class TypeScriptChainTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "chains");

    private static final MetricRegistry REGISTRY = Analyzer.defaultMetrics();

    private SystemModel model() {
        return new TypeScriptFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("a call that walks through the properties of an object is a chain")
    void readsTheChain() {
        SystemModel model = model();
        BehaviouralNode deep = member(model, "sample.Report.deep(1)");
        assertEquals(List.of(List.of("child", "child", "child", "child", "child", "text")),
                deep.callChains());
    }

    @Test
    @DisplayName("the length of the chain is the measure of the message chains")
    void measuresTheChain() {
        SystemModel model = model();
        BehaviouralNode deep = member(model, "sample.Report.deep(1)");
        MetricContext context = new MetricContext(model);
        int length = (int) context.valueById("CHAIN_LENGTH", deep, REGISTRY);
        assertTrue(length >= 5, "the chain is shorter than the rule of the message chains: " + length);
        assertEquals(6, length);
    }

    // ---- helpers -------------------------------------------------------------

    private static BehaviouralNode member(SystemModel model, String fqn) {
        for (TypeNode type : model.types()) {
            BehaviouralNode found = type.memberByFqn(fqn);
            if (found != null) {
                return found;
            }
        }
        throw new AssertionError("the model has no member " + fqn);
    }
}
