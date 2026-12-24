package io.github.maijunsec.archanalyzer.audit;

import io.github.maijunsec.archanalyzer.core.analysis.AnalysisResult;
import io.github.maijunsec.archanalyzer.core.analysis.Analyzer;
import io.github.maijunsec.archanalyzer.core.detection.FlawInstance;
import io.github.maijunsec.archanalyzer.core.frontend.FrontendRegistry;
import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.frontend.SourceFrontend;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The accuracy of the rules against a corpus whose defects are known.
 *
 * <p>The corpus is written by {@link SeededCorpus}: every defect it holds was
 * planted on purpose, and the truth says which rule has to report which
 * entity. A rule that reports an entity the truth does not name is a false
 * positive, and a defect the truth names and that no rule reports is a false
 * negative.
 *
 * <p>This is the answer of the gap F3 of the gap list: the precision and the
 * recall of the rules are measured against a known answer instead of being
 * guessed. The rules that are not measured are named apart: a rule that no
 * defect of the corpus reaches would be reported as exact without having
 * been measured at all.
 */
class AccuracyCalibrationTest {

    @Test
    @DisplayName("every rule finds the defect it was planted with and nothing else")
    void theRulesFindThePlantedDefects(@TempDir Path dir) throws Exception {
        SeededCorpus corpus = new SeededCorpus(dir);
        corpus.write();

        SourceFrontend frontend = FrontendRegistry.find("java").orElseThrow(
                () -> new IllegalStateException("the frontend of Java is missing"));
        SystemModel model = frontend.parse(ParseRequest.ofSources(List.of(dir)));
        AnalysisResult result = new Analyzer(frontend.defaultRules()).analyze(model);

        Map<String, Set<String>> found = new LinkedHashMap<>();
        for (FlawInstance flaw : result.flaws()) {
            found.computeIfAbsent(flaw.flawId(), key -> new TreeSet<>())
                    .add(flaw.entityFqn());
        }
        // The measurement of every rule of the set.
        List<String> rows = new ArrayList<>();
        List<String> unmeasured = new ArrayList<>();
        int planted = 0;
        int hit = 0;
        int wrong = 0;
        int missed = 0;
        for (String rule : frontend.defaultRules().stream().map(r -> r.id()).sorted().toList()) {
            Set<String> expected = corpus.truth().getOrDefault(rule, Set.of());
            Set<String> actual = found.getOrDefault(rule, Set.of());
            Set<String> truePositive = new TreeSet<>(expected);
            truePositive.retainAll(actual);
            Set<String> falsePositive = new TreeSet<>(actual);
            falsePositive.removeAll(expected);
            Set<String> falseNegative = new TreeSet<>(expected);
            falseNegative.removeAll(actual);
            planted += expected.size();
            hit += truePositive.size();
            wrong += falsePositive.size();
            missed += falseNegative.size();
            if (expected.isEmpty()) {
                unmeasured.add(rule);
            }
            rows.add(String.format("%-32s %3d %3d %3d %3d %8s %8s",
                    rule, expected.size(), actual.size(), truePositive.size(),
                    falsePositive.size() + falseNegative.size(),
                    share(truePositive.size(), actual.size()),
                    share(truePositive.size(), expected.size())));
        }
        System.out.println("RULE                            PLANTED FOUND  TRUE FALSE PRECISION   RECALL");
        for (String row : rows) {
            System.out.println("CALIBRATION " + row);
        }
        System.out.println("CALIBRATION TOTAL planted=" + planted + " hit=" + hit
                + " wrong=" + wrong + " missed=" + missed
                + " rules=" + rows.size());
        write(dir, rows, planted, hit, wrong, missed);

        // Every planted defect is found.
        for (Map.Entry<String, Set<String>> entry : corpus.truth().entrySet()) {
            Set<String> actual = found.getOrDefault(entry.getKey(), Set.of());
            Set<String> missing = new TreeSet<>(entry.getValue());
            missing.removeAll(actual);
            assertTrue(missing.isEmpty(),
                    "the rule " + entry.getKey() + " does not find " + missing);
        }
        // And nothing else is found.
        for (Map.Entry<String, Set<String>> entry : found.entrySet()) {
            Set<String> expected = corpus.truth().getOrDefault(entry.getKey(), Set.of());
            Set<String> surplus = new TreeSet<>(entry.getValue());
            surplus.removeAll(expected);
            assertTrue(surplus.isEmpty(),
                    "the rule " + entry.getKey() + " reports " + surplus
                            + ", which the corpus does not hold");
        }
        // No rule is left unmeasured: a rule that no defect of the corpus
        // reaches would be reported as exact without having been measured.
        // The module criteria are read at the granularity of the package,
        // and the corpus of this audit plants its defects in the types: the
        // module criteria are measured on the corpora of the languages.
        assertEquals(List.of(), unmeasured.stream()
                        .filter(rule -> !rule.endsWith("_MODULE")).toList(),
                "the rules the corpus does not reach: " + unmeasured);
    }


    @Test
    @DisplayName("the rule that Java cannot have is measured on a corpus of Python")
    void theGlobalDataAccessRuleIsMeasured(@TempDir Path dir) throws Exception {
        SeededGlobalCorpus corpus = new SeededGlobalCorpus(dir);
        corpus.write();

        SourceFrontend frontend = FrontendRegistry.find("python").orElseThrow(
                () -> new IllegalStateException("the frontend of Python is missing"));
        SystemModel model = frontend.parse(ParseRequest.ofSources(List.of(dir)));
        AnalysisResult result = new Analyzer(frontend.defaultRules()).analyze(model);

        Set<String> found = new TreeSet<>();
        for (FlawInstance flaw : result.flaws()) {
            if ("GLOBAL_DATA_ACCESS".equals(flaw.flawId())) {
                found.add(flaw.entityFqn());
            }
        }
        Set<String> expected = corpus.truth().get("GLOBAL_DATA_ACCESS");
        assertEquals(expected, found,
                "the rule Global Data Access has to report the planted type and nothing else");
    }

    /** The share of the part in the whole, as a text. */
    private static String share(int part, int whole) {
        if (whole == 0) {
            return "-";
        }
        return String.format("%.2f%%", 100.0 * part / whole);
    }
    /** Writes the measurement next to the report of the run. */
    private static void write(Path dir, List<String> rows, int planted, int hit,
            int wrong, int missed) throws IOException {
        StringBuilder json = new StringBuilder();
        json.append("{\"planted\": ").append(planted);
        json.append(", \"found\": ").append(hit);
        json.append(", \"falsePositives\": ").append(wrong);
        json.append(", \"falseNegatives\": ").append(missed);
        json.append(", \"rules\": [");
        for (int index = 0; index < rows.size(); index++) {
            if (index > 0) {
                json.append(", ");
            }
            json.append("\"").append(rows.get(index).trim()).append("\"");
        }
        json.append("]}");
        Path target = Path.of("target", "accuracy-calibration.json");
        Files.createDirectories(target.getParent());
        Files.write(target, json.toString().getBytes(StandardCharsets.UTF_8));
    }
}
