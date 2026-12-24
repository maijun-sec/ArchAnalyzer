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

import io.github.maijunsec.archanalyzer.core.analysis.AnalysisResult;
import io.github.maijunsec.archanalyzer.core.analysis.Analyzer;
import io.github.maijunsec.archanalyzer.core.detection.FlawInstance;
import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * End to end analysis of a JavaScript project.
 *
 * <p>The sample carries a service that is more interested in the data of
 * the other classes than in its own, two classes that only carry state, a
 * class that inherits a state it never uses, a signature of six
 * parameters and three types that are exported and that nothing depends
 * on. The analysis has to find all of them, and it has to say nothing
 * about the classes of the healthy part of the sample.
 */
class JavaScriptAnalysisTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "jsample");

    private AnalysisResult analyse() {
        JavaScriptFrontend frontend = new JavaScriptFrontend();
        SystemModel model = frontend.parse(ParseRequest.ofSources(List.of(SAMPLE)));
        return new Analyzer(frontend.defaultRules()).analyze(model);
    }

    @Test
    @DisplayName("the analysis finds the smells of the sample")
    void findsTheSmells() {
        AnalysisResult result = analyse();
        Set<String> found = result.flaws().stream()
                .map(f -> f.flawId() + "@" + f.entityFqn())
                .collect(Collectors.toSet());

        // The service envies the data of the other classes, method by
        // method.
        for (String method : List.of("register(2)", "check(2)", "reserve(2)",
                "deliver(2)", "cancel(2)", "price(2)")) {
            assertTrue(found.contains("FEATURE_ENVY@shop.OrderService." + method),
                    "found " + found);
        }
        // Two classes only carry state and hand it out again.
        assertTrue(found.contains("DATA_CLASS@shop.Customer"), "found " + found);
        assertTrue(found.contains("DATA_CLASS@shop.Basket"), "found " + found);
        // The class that inherits a state it never uses.
        assertTrue(found.contains("REFUSED_BEQUEST@shop.PremiumCustomer"), "found " + found);
        // The signature of six parameters.
        assertTrue(found.contains("LONG_PARAMETER_LIST@shop.PremiumCustomer.constructor(6)"),
                "found " + found);
        // Three types of the sample are exported and that nothing in the
        // sample depends on: the service, the basket and the customer that
        // pays in advance.
        for (String type : List.of("shop.OrderService", "shop.Basket",
                "shop.PremiumCustomer")) {
            assertTrue(found.contains("UNDERUTILIZED_INTERFACE@" + type), "found " + found);
        }
        assertEquals(13, result.flaws().size(), "found " + found);
    }

    @Test
    @DisplayName("the classes of the healthy part of the sample are not reported")
    void saysNothingAboutTheHealthyClasses() {
        Set<String> reported = analyse().flaws().stream()
                .map(FlawInstance::entityFqn).collect(Collectors.toSet());
        assertFalse(reported.contains("healthy.Counter"), "reported: " + reported);
        assertFalse(reported.contains("healthy.CounterGroup"), "reported: " + reported);
        assertFalse(reported.contains("healthy.CounterGroup.add(1)"), "reported: " + reported);
        assertFalse(reported.contains("healthy.CounterGroup.sum(0)"), "reported: " + reported);
    }

    @Test
    @DisplayName("every finding explains itself")
    void everyFindingHasATrace() {
        AnalysisResult result = analyse();
        assertFalse(result.flaws().isEmpty());
        for (FlawInstance flaw : result.flaws()) {
            assertNotNull(flaw.advice(), flaw.flawId() + " has no advice");
            assertFalse(flaw.trace().isEmpty(), flaw.flawId() + " has no trace");
            for (var decision : flaw.trace()) {
                assertNotNull(decision.condition());
                assertNotNull(decision.actualValue());
                assertNotNull(decision.threshold());
            }
        }
    }
}
