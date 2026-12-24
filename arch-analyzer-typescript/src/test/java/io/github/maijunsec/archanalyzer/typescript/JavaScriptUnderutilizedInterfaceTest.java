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
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * An exported type that nobody uses is an underutilised abstraction.
 *
 * <p>JavaScript has no interface syntax, so the criterion of the family
 * could not ask "is this an interface?" and it never fired. The marker
 * that takes its place is the export statement: a type that nobody outside
 * its own module may use cannot be underutilised, and a type that is
 * exported and that no module depends on is the "exposed but hardly used"
 * of the help documentation of inFusion.
 */
class JavaScriptUnderutilizedInterfaceTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "jsample");

    private SystemModel model() {
        return new JavaScriptFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    private AnalysisResult analyse() {
        return new Analyzer(new JavaScriptFrontend().defaultRules()).analyze(model());
    }

    @Test
    @DisplayName("the criterion fires on the exported types that nothing depends on")
    void itFiresOnTheExportedTypesThatNothingDependsOn() {
        Set<String> found = analyse().flaws().stream()
                .filter(flaw -> flaw.flawId().equals("UNDERUTILIZED_INTERFACE"))
                .map(FlawInstance::entityFqn)
                .collect(Collectors.toSet());

        // The service, the basket and the customer that pays in advance are
        // exported, and nothing of the sample depends on them.
        assertEquals(Set.of("shop.OrderService", "shop.Basket", "shop.PremiumCustomer"),
                found);
    }

    @Test
    @DisplayName("a type that is not exported is not an underutilised abstraction")
    void aTypeThatIsNotExportedIsNotOne() {
        Set<String> reported = analyse().flaws().stream()
                .map(FlawInstance::entityFqn)
                .collect(Collectors.toSet());

        // The classes of the healthy part of the sample belong to their
        // own module: nobody outside it may use them, so they cannot be
        // underutilised.
        assertFalse(reported.contains("healthy.Counter"), "reported: " + reported);
        assertFalse(reported.contains("healthy.CounterGroup"), "reported: " + reported);
    }

    @Test
    @DisplayName("the export of a type is a fact of the model")
    void theExportIsAFactOfTheModel() {
        SystemModel model = model();

        assertTrue(model.typeByFqn("shop.Product").orElseThrow().isExported(),
                "the product is exported");
        assertFalse(model.typeByFqn("healthy.Counter").orElseThrow().isExported(),
                "the counter belongs to its own module");
    }
}
