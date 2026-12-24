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

package io.github.maijunsec.archanalyzer.arkts;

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
 * End to end analysis of an ArkTS project.
 *
 * <p>The sample carries a component that reads the state of the orders and
 * nothing else, a component that only carries state and hands it out again
 * and a package of models that the screens depend on. The analysis has to
 * find all of them, and it has to say nothing about the component of the
 * healthy part of the sample.
 */
class ArkTSAnalysisTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "arkts");

    private AnalysisResult analyse() {
        ArkTSFrontend frontend = new ArkTSFrontend();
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

        // The component that reads the state of the orders.
        assertTrue(found.contains("FEATURE_ENVY@components.CounterView.report(1)"),
                "found " + found);
        // The component that only carries state and hands it out again. The
        // method that builds the interface is the one member of it that is
        // not an accessor, and the rule set of ArkTS allows exactly that
        // one.
        assertTrue(found.contains("DATA_CLASS@components.OrderPanel"), "found " + found);
        // The package of the models that the screens depend on.
        assertTrue(found.contains("SAP_BREAKER@model"), "found " + found);
        assertEquals(3, result.flaws().size(), "found " + found);
    }

    @Test
    @DisplayName("the component of the healthy part of the sample is not reported")
    void saysNothingAboutTheHealthyClasses() {
        Set<String> reported = analyse().flaws().stream()
                .map(FlawInstance::entityFqn).collect(Collectors.toSet());
        assertFalse(reported.contains("healthy.Badge"), "reported: " + reported);
        assertFalse(reported.contains("healthy.Badge.build(0)"), "reported: " + reported);
        assertFalse(reported.contains("healthy.Badge.update(1)"), "reported: " + reported);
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
