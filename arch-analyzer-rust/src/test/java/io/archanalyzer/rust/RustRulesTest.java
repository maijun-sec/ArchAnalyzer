package io.archanalyzer.rust;

import io.archanalyzer.core.detection.Rule;
import io.archanalyzer.core.detection.RuleLoader;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The rule set of Rust covers every documented defect, and nothing else.
 *
 * <p>The other frontends carry the same guard. A rule set that holds a
 * rule that the documentation does not list is a rule that no reader can
 * find, and one that is missing a rule is a smell that the tool cannot report.
 */
class RustRulesTest {

    private static final List<String> EXPECTED_RULES = List.of(
            "GOD_CLASS", "GOD_CLASS_INFUSION", "BLOB_CLASS", "DATA_CLASS",
            "SCHIZOPHRENIC_CLASS", "DISTORTED_HIERARCHY", "UNDERUTILIZED_INTERFACE",
            "EXCESSIVE_COUPLING", "DATA_CLUMPS", "TRADITION_BREAKER", "MIDDLE_MAN",
            "UTILITY_CLASS", "DUPLICATED_CODE", "SIGNIFICANT_SIBLING_DUPLICATION",
            "SIGNIFICANT_INTERNAL_DUPLICATION", "FEATURE_ENVY", "INTENSIVE_COUPLING",
            "LONG_METHOD", "BLOB_OPERATION", "COMPLEX_METHOD", "LONG_PARAMETER_LIST",
            "MESSAGE_CHAINS", "DEEP_NESTING", "DIVERGENT_CHANGE", "SPECULATIVE_GENERALITY",
            "SHOTGUN_SURGERY", "SAP_BREAKER", "UNSTABLE_DEPENDENCIES",
            "SIGNIFICANT_EXTERNAL_DUPLICATION", "UNNECESSARY_COUPLING",
            "GLOBAL_DATA_ACCESS");

    @Test
    @DisplayName("the Rust rule set covers every documented defect")
    void shipsTheExpectedRules() throws IOException {
        List<Rule> rules = RuleLoader.loadResource("/rules/rust-flaws.yml");
        List<String> ids = new ArrayList<>();
        for (Rule rule : rules) {
            ids.add(rule.id());
        }
        assertTrue(ids.containsAll(EXPECTED_RULES),
                "missing rules: " + EXPECTED_RULES.stream()
                        .filter(id -> !ids.contains(id)).toList());
        assertEquals(EXPECTED_RULES, ids,
                "the rule set carries rules that are not documented");
    }
}
