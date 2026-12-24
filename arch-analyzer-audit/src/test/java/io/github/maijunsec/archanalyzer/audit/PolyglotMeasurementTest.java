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

package io.github.maijunsec.archanalyzer.audit;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.maijunsec.archanalyzer.core.analysis.AnalysisResult;
import io.github.maijunsec.archanalyzer.core.analysis.Analyzer;
import io.github.maijunsec.archanalyzer.core.detection.Baseline;
import io.github.maijunsec.archanalyzer.core.detection.Rule;
import io.github.maijunsec.archanalyzer.core.detection.RuleLoader;
import io.github.maijunsec.archanalyzer.core.frontend.FrontendRegistry;
import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.frontend.SourceFrontend;
import io.github.maijunsec.archanalyzer.core.model.ModelExporter;
import io.github.maijunsec.archanalyzer.core.model.ModelMerger;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The measurement of a system that spans several languages.
 *
 * <p>A system with a Java core and a TypeScript front end is one system, so
 * one run has to measure it as one: the models of the languages are merged
 * into one model, and the analysis measures the whole of it at once.
 *
 * <p>The sample of the test holds the same type in the two languages, on
 * purpose. Two languages may name their types the same way, and a model that
 * holds two types of the same name measures neither of them, so every
 * language gets a namespace of its own.
 *
 * <p>The rules follow the same line: the thresholds of a criterion follow the
 * conventions of the language the rule was written for, so a rule of a
 * language is applied to the entities of that language only.
 */
class PolyglotMeasurementTest {

    /** The root of the sample that holds both languages. */
    private static final Path SAMPLE = Path.of("src", "test", "resources", "polyglot");

    @Test
    @DisplayName("the model of the system holds the types of both languages")
    void theModelOfTheSystemHoldsTheTypesOfBothLanguages() {
        SystemModel merged = ModelMerger.merge(List.of(model("java"), model("typescript")));

        List<String> names = merged.types().stream().map(TypeNode::fqn).sorted().toList();
        assertEquals(List.of("java.core.Service", "typescript.core.Service"), names,
                "the types of the two languages do not overwrite each other");
        assertEquals(List.of("java", "typescript"), merged.languages(),
                "the model knows the languages it holds");
    }

    @Test
    @DisplayName("one run measures the lines of code of both languages")
    void oneRunMeasuresTheLinesOfCodeOfBothLanguages() {
        SystemModel java = model("java");
        SystemModel typescript = model("typescript");

        AnalysisResult merged = new Analyzer(List.of()).analyze(
                ModelMerger.merge(List.of(java, typescript)));
        AnalysisResult alone = new Analyzer(List.of()).analyze(java);
        AnalysisResult other = new Analyzer(List.of()).analyze(typescript);

        assertEquals(alone.pyramid().packages() + other.pyramid().packages(),
                merged.pyramid().packages(), "the packages of both languages are measured");
        assertEquals(alone.pyramid().classes() + other.pyramid().classes(),
                merged.pyramid().classes(), "the types of both languages are measured");
        assertEquals(alone.pyramid().methods() + other.pyramid().methods(),
                merged.pyramid().methods(), "the members of both languages are measured");
        assertEquals(alone.pyramid().linesOfCode() + other.pyramid().linesOfCode(),
                merged.pyramid().linesOfCode(),
                "the lines of code of both languages are measured");
    }

    @Test
    @DisplayName("a rule of a language is applied to that language only")
    void aRuleOfALanguageIsAppliedToThatLanguageOnly() {
        SystemModel merged = ModelMerger.merge(List.of(model("java"), model("typescript")));

        AnalysisResult java = new Analyzer(rules("java", "JAVA_ONLY")).analyze(merged);
        AnalysisResult typescript = new Analyzer(rules("typescript", "TYPESCRIPT_ONLY"))
                .analyze(merged);

        assertEquals(1, java.flaws().size(),
                "the rule of the language fires on the types of that language only");
        assertEquals("java.core.Service", java.flaws().get(0).entityFqn(),
                "the finding is in the language of the rule");
        assertEquals(1, typescript.flaws().size());
        assertEquals("typescript.core.Service", typescript.flaws().get(0).entityFqn(),
                "the finding is in the language of the rule");
    }

    @Test
    @DisplayName("the command line measures a system of several languages")
    void theCommandLineMeasuresASystemOfSeveralLanguages(@TempDir Path dir)
            throws IOException, InterruptedException {
        Path report = dir.resolve("report.json");
        Path runtime = Path.of(System.getProperty("java.home"), "bin", "java");
        ProcessBuilder builder = new ProcessBuilder(runtime.toString(),
                "-cp", System.getProperty("java.class.path"),
                "io.github.maijunsec.archanalyzer.core.cli.Main", "analyze",
                "-s", SAMPLE.toAbsolutePath().toString(),
                "--lang", "java,typescript",
                "-o", report.toAbsolutePath().toString());
        builder.redirectErrorStream(true);
        Process process = builder.start();
        String output = new String(process.getInputStream().readAllBytes(),
                StandardCharsets.UTF_8);
        int code = process.waitFor();
        assertEquals(0, code, "the run of the command line failed: " + output);
        assertTrue(Files.exists(report), "the command line wrote no report");

        JsonNode root = new ObjectMapper().readTree(report.toFile());
        JsonNode pyramid = root.get("pyramid");
        assertEquals(2, pyramid.get("classes").asInt(),
                "the report counts the types of both languages");
        // The TypeScript class writes its constructor down, so the
        // constructor is a member of it: the Java class holds one member and
        // the TypeScript class holds two.
        assertEquals(3, pyramid.get("methods").asInt(),
                "the report counts the members of both languages");

        Set<String> entities = new LinkedHashSet<>();
        root.get("metrics").fieldNames().forEachRemaining(entities::add);
        assertTrue(entities.contains("java.core.Service"),
                "the report holds the measures of the type of the first language: " + entities);
        assertTrue(entities.contains("typescript.core.Service"),
                "the report holds the measures of the type of the second language: " + entities);
    }

    @Test
    @DisplayName("a model of several languages is measured with the rules of every language")
    void aModelOfSeveralLanguagesIsMeasuredWithTheRulesOfEveryLanguage(@TempDir Path dir)
            throws IOException, InterruptedException {
        Path model = dir.resolve("model.json");
        ModelExporter.write(ModelMerger.merge(List.of(model("java"), model("typescript"))), model);

        Path report = dir.resolve("report.json");
        Path runtime = Path.of(System.getProperty("java.home"), "bin", "java");
        ProcessBuilder builder = new ProcessBuilder(runtime.toString(),
                "-cp", System.getProperty("java.class.path"),
                "io.github.maijunsec.archanalyzer.core.cli.Main", "analyze",
                "--model", model.toAbsolutePath().toString(),
                "-o", report.toAbsolutePath().toString());
        builder.redirectErrorStream(true);
        Process process = builder.start();
        String output = new String(process.getInputStream().readAllBytes(),
                StandardCharsets.UTF_8);
        int code = process.waitFor();
        assertEquals(0, code, "the run of the command line failed: " + output);

        JsonNode root = new ObjectMapper().readTree(report.toFile());
        assertEquals(2, root.get("pyramid").get("classes").asInt(),
                "the report counts the types of both languages");
        Set<String> entities = new LinkedHashSet<>();
        root.get("metrics").fieldNames().forEachRemaining(entities::add);
        assertTrue(entities.contains("java.core.Service"),
                "the report holds the measures of the type of the first language: " + entities);
        assertTrue(entities.contains("typescript.core.Service"),
                "the report holds the measures of the type of the second language: " + entities);
    }

    /** The model of one language of the sample. */
    private static SystemModel model(String language) {
        SourceFrontend frontend = FrontendRegistry.find(language).orElseThrow(
                () -> new IllegalStateException("the frontend of " + language + " is missing"));
        SystemModel model = frontend.parse(ParseRequest.ofSources(List.of(SAMPLE)));
        model.setLanguage(frontend.languageId(), frontend.commentStyle());
        return model;
    }

    /**
     * A rule that fires on every type, of the given language.
     *
     * @param language the language of the rule
     * @param id       the id of the rule
     * @return the rule
     */
    private static List<Rule> rules(String language, String id) {
        String yaml = """
                rules:
                  - id: %s
                    name: Rule of a language
                    scope: TYPE
                    condition: "wmc >= 1"
                    severity: MEDIUM
                    weight: 1.0
                    designProperties: [SIZE_COMPLEXITY]
                    advice: none
                """.formatted(id);
        List<Rule> loaded = new ArrayList<>(RuleLoader.load(new StringReader(yaml),
                Baseline.empty()));
        assertNotNull(loaded);
        return loaded.stream().map(rule -> rule.withLanguage(language)).toList();
    }
}
