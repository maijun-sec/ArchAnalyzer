package io.github.maijunsec.archanalyzer.audit;

import io.github.maijunsec.archanalyzer.core.detection.BaselineLoader;
import io.github.maijunsec.archanalyzer.core.detection.Rule;
import io.github.maijunsec.archanalyzer.core.frontend.FrontendRegistry;
import io.github.maijunsec.archanalyzer.core.frontend.SourceFrontend;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * The criteria that read a module are the same in every language.
 *
 * <p>The module of the criteria is the package of the model, and the four
 * criteria that read it - the god module, the blob module, the data module
 * and the schizophrenic module - are written down once: the module of the
 * criteria of inFusion reads a module, and the model of this tool holds no
 * module of its own, so the reading of the module is the one of this tool
 * and it does not depend on the language.
 *
 * <p>The thresholds are the anchors of the academic baseline: a module that
 * carries the behaviour of ten god classes, a body of a thousand lines, a
 * module that exposes three attributes and carries no behaviour of its own,
 * and a module that five other modules use and that five other modules are
 * used by.
 *
 * <p>One criterion is not in the rule set of one language, and the reason is
 * a fact of that language: the compiler of Kotlin writes an accessor for
 * every property, so a package that holds three attributes holds three
 * methods as well and the criterion of the data module cannot hold there.
 * A rule that can never fire is not kept.
 *
 * <p>A criterion that one language reads differently is a criterion that
 * reports something else in that language than in the others, and the
 * comparison of the languages - the table of the metric audit - rests on the
 * criteria being the same. This test holds that: it reads the rule set of
 * every frontend of the product and compares the four criteria.
 */
class ModuleCriteriaConsistencyTest {

    /** The criteria that read a module, and the languages that hold them. */
    private static final Map<String, List<String>> HOLDERS = new LinkedHashMap<>(Map.of(
            "GOD_MODULE", List.of("java", "python", "typescript", "javascript",
                    "arkts", "kotlin", "go", "rust", "cxx"),
            "BLOB_MODULE", List.of("java", "python", "typescript", "javascript",
                    "arkts", "kotlin", "go", "rust", "cxx"),
            "DATA_MODULE", List.of("java", "python", "typescript", "javascript",
                    "arkts", "go", "rust", "cxx"),
            "SCHIZOPHRENIC_MODULE", List.of("java", "python", "typescript",
                    "javascript", "arkts", "kotlin", "go", "rust", "cxx")));

    /** The criteria, as they are written down. */
    private static final Map<String, String> CRITERIA = new LinkedHashMap<>(Map.of(
            "GOD_MODULE", "package_cyclo >= 470.0",
            "BLOB_MODULE", "(package_loc > 1000.0 and package_cyclo > 100.0)",
            "DATA_MODULE", "(package_attributes >= 3.0 and package_methods == 0.0)",
            "SCHIZOPHRENIC_MODULE", "(ca >= 5.0 and ce >= 5.0)"));

    @Test
    @DisplayName("every frontend carries the criteria of the module it can hold")
    void everyFrontendCarriesTheCriteriaOfTheModule() {
        Map<String, List<Rule>> sets = ruleSets();
        assertEquals(9, sets.size(), "the nine frontends: " + sets.keySet());
        for (Map.Entry<String, List<String>> holder : HOLDERS.entrySet()) {
            List<String> found = new ArrayList<>();
            for (Map.Entry<String, List<Rule>> entry : sets.entrySet()) {
                if (find(entry.getValue(), holder.getKey()) != null) {
                    found.add(entry.getKey());
                }
            }
            List<String> wanted = new ArrayList<>(holder.getValue());
            Collections.sort(wanted);
            Collections.sort(found);
            assertEquals(wanted, found,
                    "the languages that hold " + holder.getKey());
        }
    }

    @Test
    @DisplayName("the criteria of the module are the documented ones")
    void theCriteriaOfTheModuleAreTheDocumentedOnes() {
        for (Map.Entry<String, List<Rule>> entry : ruleSets().entrySet()) {
            for (Map.Entry<String, String> criterion : CRITERIA.entrySet()) {
                Rule rule = find(entry.getValue(), criterion.getKey());
                if (rule == null) {
                    continue;
                }
                assertEquals(criterion.getValue(), rule.condition().describe(),
                        criterion.getKey() + " in " + entry.getKey());
            }
        }
    }

    @Test
    @DisplayName("the criteria of the module are the same in every language")
    void theCriteriaOfTheModuleAreTheSameInEveryLanguage() {
        Map<String, List<Rule>> sets = ruleSets();
        for (Map.Entry<String, List<String>> holder : HOLDERS.entrySet()) {
            Rule reference = null;
            for (String language : holder.getValue()) {
                Rule rule = find(sets.get(language), holder.getKey());
                assertNotNull(rule, holder.getKey() + " in " + language);
                if (reference == null) {
                    reference = rule;
                    continue;
                }
                String where = holder.getKey() + " in " + language;
                assertEquals(reference.condition().describe(),
                        rule.condition().describe(), where);
                assertEquals(reference.weight(), rule.weight(), 1e-9, where);
                assertEquals(reference.defaultSeverity(),
                        rule.defaultSeverity(), where);
                assertEquals(reference.severityBands().size(),
                        rule.severityBands().size(), where);
                for (int i = 0; i < rule.severityBands().size(); i++) {
                    Rule.SeverityBand band = rule.severityBands().get(i);
                    Rule.SeverityBand other = reference.severityBands().get(i);
                    assertEquals(other.severity(), band.severity(), where);
                    assertEquals(other.score(), band.score(), 1e-9, where);
                    assertEquals(describe(other.condition()),
                            describe(band.condition()), where);
                }
            }
        }
    }

    /** The rule set of every frontend of the product, as the product loads it. */
    private static Map<String, List<Rule>> ruleSets() {
        Map<String, List<Rule>> sets = new LinkedHashMap<>();
        for (SourceFrontend frontend : FrontendRegistry.all().values()) {
            sets.put(frontend.languageId(), frontend.defaultRules(BaselineLoader.bundled()));
        }
        return sets;
    }

    /** The rule of that id, or null when the rule set does not carry it. */
    private static Rule find(List<Rule> rules, String id) {
        for (Rule rule : rules) {
            if (rule.id().equals(id)) {
                return rule;
            }
        }
        return null;
    }

    /** The text of a condition of a band, null when the band always holds. */
    private static String describe(io.github.maijunsec.archanalyzer.core.detection.Expression expression) {
        return expression == null ? null : expression.describe();
    }
}