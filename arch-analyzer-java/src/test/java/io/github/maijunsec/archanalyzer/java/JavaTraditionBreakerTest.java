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

package io.github.maijunsec.archanalyzer.java;

import io.github.maijunsec.archanalyzer.core.analysis.AnalysisResult;
import io.github.maijunsec.archanalyzer.core.analysis.Analyzer;
import io.github.maijunsec.archanalyzer.core.detection.FlawInstance;
import io.github.maijunsec.archanalyzer.core.detection.Rule;
import io.github.maijunsec.archanalyzer.core.detection.RuleLoader;
import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The tradition breaker criterion judges a type that inherits behaviour from
 * a class and adds nothing of its own.
 *
 * <p>A type that only implements an interface replaces the operations of that
 * interface, but an interface carries a contract and not an implementation,
 * so it inherits no behaviour at all and it is not a tradition breaker.
 */
class JavaTraditionBreakerTest {

    private static AnalysisResult result;

    @BeforeAll
    static void analyzeTheSample() throws IOException, URISyntaxException {
        SystemModel model = new JavaParserFrontend().parse(ParseRequest.ofSources(List.of(sampleRoot())));

        List<Rule> rules = new ArrayList<>();
        rules.addAll(RuleLoader.loadResource("/rules/class-flaws.yml"));
        rules.addAll(RuleLoader.loadResource("/rules/method-flaws.yml"));
        rules.addAll(RuleLoader.loadResource("/rules/package-flaws.yml"));

        result = new Analyzer(rules).analyze(model);
    }

    /**
     * Where the sample lives.
     *
     * <p>The sample is read from the source tree. The copy that the build
     * puts on the test classpath lives in the output directory of the build,
     * and an analysis skips that: it holds copies of the sources, not the
     * sources.
     */
    private static Path sampleRoot() throws URISyntaxException {
        Path source = Path.of("src", "test", "resources", "tradition");
        if (Files.isDirectory(source)) {
            return source;
        }
        var resource = JavaTraditionBreakerTest.class.getResource(
                "/tradition/com/example/tradition/Base.java");
        assert resource != null : "the sample is missing from the test resources";
        Path file = Path.of(resource.toURI());
        return file.getParent().getParent().getParent().getParent();
    }

    private List<FlawInstance> breakers() {
        return result.flaws().stream()
                .filter(f -> f.flawId().equals("TRADITION_BREAKER"))
                .toList();
    }

    private String names() {
        return breakers().stream().map(f -> f.entity().fqn()).toList().toString();
    }

    @Test
    @DisplayName("a type that inherits a class and adds nothing is a tradition breaker")
    void reportsTheTypeThatOnlyInherits() {
        assertTrue(breakers().stream()
                        .anyMatch(f -> f.entity().fqn().equals("com.example.tradition.Echo")),
                "the type that only inherits was not reported: " + names());
    }

    @Test
    @DisplayName("a type that only implements an interface is not a tradition breaker")
    void doesNotReportTheTypeThatOnlyImplements() {
        assertFalse(breakers().stream()
                        .anyMatch(f -> f.entity().fqn().equals("com.example.tradition.Polite")),
                "the type that only implements an interface was reported: " + names());
    }

    @Test
    @DisplayName("the count of the overridden operations of a superclass leaves the interfaces out")
    void countsOnlyTheSuperclassOverrides() {
        Map<String, Double> polite = result.metrics().get("com.example.tradition.Polite");
        Map<String, Double> echo = result.metrics().get("com.example.tradition.Echo");
        assertNotNull(polite, "the metrics of the implementing type are missing");
        assertNotNull(echo, "the metrics of the inheriting type are missing");

        assertEquals(1.0, polite.getOrDefault("NOO", 0.0),
                "the classic count must still count the operation of the interface");
        assertEquals(0.0, polite.getOrDefault("NOO_SUPERCLASS", 0.0),
                "the operation of the interface comes from no superclass");
        assertEquals(1.0, echo.getOrDefault("NOO_SUPERCLASS", 0.0),
                "the operation of the base class comes from a superclass");
    }
}
