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
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * End-to-end test of the Java frontend against the bundled sample project.
 *
 * <p>The sample project is built so that every detector has a known true positive
 * and a known true negative, which makes this test the regression net for the
 * whole pipeline.
 */
class JavaAnalysisTest {

    private static AnalysisResult result;

    @BeforeAll
    static void analyzeTheSampleProject() throws IOException, URISyntaxException {
        Path sampleRoot = sampleRoot();
        SystemModel model = new JavaParserFrontend().parse(ParseRequest.ofSources(List.of(sampleRoot)));

        List<Rule> rules = new ArrayList<>();
        rules.addAll(RuleLoader.loadResource("/rules/class-flaws.yml"));
        rules.addAll(RuleLoader.loadResource("/rules/method-flaws.yml"));
        rules.addAll(RuleLoader.loadResource("/rules/package-flaws.yml"));

        result = new Analyzer(rules).analyze(model);
    }

    /**
     * Where the sample project lives.
     *
     * <p>The sample is read from the source tree. The copy that the build puts
     * on the test classpath lives in the output directory of the build, and an
     * analysis skips that: it holds copies of the sources, not the sources.
     */
    private static Path sampleRoot() throws URISyntaxException {
        Path source = Path.of("src", "test", "resources", "sample");
        if (Files.isDirectory(source)) {
            return source;
        }
        var resource = JavaAnalysisTest.class.getResource("/sample/com/example/app/GodClass.java");
        assert resource != null : "the sample project is missing from the test resources";
        Path file = Path.of(resource.toURI());
        return file.getParent().getParent().getParent().getParent();
    }

    private List<FlawInstance> flawsOfType(String flawId) {
        return result.flaws().stream().filter(f -> f.flawId().equals(flawId)).toList();
    }

    /**
     * The clean package of the sample is not reported.
     *
     * <p>A detector that reports everything reports nothing. The clean
     * package holds a small class with a small state, an interface that is
     * used and a class that asks the shapes for their area instead of
     * reading their fields. None of that is a smell, so the analysis has to
     * leave it alone.
     */
    @Test
    @DisplayName("the clean package of the sample is not reported")
    void theCleanPackageIsNotReported() throws IOException {
        Path clean = Path.of("src", "test", "resources", "clean");
        if (!Files.isDirectory(clean)) {
            return;
        }
        SystemModel model = new JavaParserFrontend().parse(ParseRequest.ofSources(List.of(clean)));

        List<Rule> rules = new ArrayList<>();
        rules.addAll(RuleLoader.loadResource("/rules/class-flaws.yml"));
        rules.addAll(RuleLoader.loadResource("/rules/method-flaws.yml"));
        rules.addAll(RuleLoader.loadResource("/rules/package-flaws.yml"));

        AnalysisResult cleanResult = new Analyzer(rules).analyze(model);
        assertTrue(cleanResult.flaws().isEmpty(),
                "the clean package was reported: "
                        + cleanResult.flaws().stream().map(FlawInstance::flawId).toList());
    }

    @Test
    @DisplayName("the model contains every type, method and field of the sample")
    void buildsTheModel() {
        assertTrue(result.model().types().size() >= 8, "types: " + result.model().types().size());
        assertTrue(result.model().packages().size() == 3,
                "packages: " + result.model().packages().size());
        assertTrue(result.model().resolutionRatio() > 0.95,
                "completeness: " + result.model().resolutionRatio());
    }

    @Test
    @DisplayName("the call graph links the callers to the members they call")
    void buildsTheCallGraph() {
        long calls = result.model().relations().stream()
                .filter(r -> r.kind() == RelationKind.CALL)
                .count();
        assertTrue(calls > 20, "call edges: " + calls);

        double callers = result.metrics()
                .getOrDefault("com.example.data.Customer.getBalance()", Map.of())
                .getOrDefault("CALLERS", 0.0);
        assertTrue(callers > 0,
                "the callers of getBalance are not known: " + callers);
    }

    @Test
    @DisplayName("the God Class is detected")
    void detectsTheGodClass() {
        List<FlawInstance> flaws = flawsOfType("GOD_CLASS");
        assertFalse(flaws.isEmpty(), "the God Class was not detected");
        assertTrue(flaws.get(0).entity().fqn().endsWith("GodClass"),
                "unexpected entity: " + flaws.get(0).entity().fqn());
    }

    @Test
    @DisplayName("the feature envy method is detected")
    void detectsTheFeatureEnvy() {
        List<FlawInstance> flaws = flawsOfType("FEATURE_ENVY");
        assertFalse(flaws.isEmpty(), "no feature envy was detected");
        assertTrue(flaws.stream().anyMatch(f -> f.entity().fqn().contains("OrderProcessor.totalOf")),
                "the expected method was not among the findings");
    }

    @Test
    @DisplayName("the three value classes are detected as data classes")
    void detectsTheDataClasses() {
        List<FlawInstance> flaws = flawsOfType("DATA_CLASS");
        assertTrue(flaws.size() >= 3, "data classes found: " + flaws.size());
        for (String name : List.of("Customer", "Order", "Product")) {
            assertTrue(flaws.stream().anyMatch(f -> f.entity().simpleName().equals(name)),
                    name + " was not detected as a data class");
        }
    }

    @Test
    @DisplayName("the unused interface is detected")
    void detectsTheUnderutilizedInterface() {
        List<FlawInstance> flaws = flawsOfType("UNDERUTILIZED_INTERFACE");
        assertFalse(flaws.isEmpty(), "the unused interface was not detected");
    }

    @Test
    @DisplayName("the package cycle is detected")
    void detectsTheCyclicDependencies() {
        List<FlawInstance> flaws = flawsOfType("CYCLIC_DEPENDENCIES");
        assertFalse(flaws.isEmpty(), "the package cycle was not detected");
    }

    @Test
    @DisplayName("an isolated package is not a SAP Breaker")
    void doesNotFlagTheIsolatedPackage() {
        for (FlawInstance flaw : flawsOfType("SAP_BREAKER")) {
            assertFalse(flaw.entity().fqn().contains("util"),
                    "the isolated utility package was flagged: " + flaw.entity().fqn());
        }
    }

    @Test
    @DisplayName("the cohesive utility class is not a data class")
    void doesNotFlagTheUtilityClass() {
        for (FlawInstance flaw : flawsOfType("DATA_CLASS")) {
            assertFalse(flaw.entity().simpleName().equals("Money"),
                    "the cohesive utility class was flagged as a data class");
        }
    }
}