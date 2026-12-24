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

import io.github.maijunsec.archanalyzer.core.detection.Rule;
import io.github.maijunsec.archanalyzer.core.detection.RuleLoader;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for the detection strategies that the ArkTS rule set ships with.
 *
 * <p>Every condition is evaluated against a small model. A rule that
 * mentions a metric which does not exist, or a condition the expression
 * language cannot parse, fails here instead of silently disappearing from
 * the report.
 */
class ArkTSRulesTest {

    private List<Rule> rules() throws IOException {
        return RuleLoader.loadResource("/rules/arkts-flaws.yml");
    }

    @Test
    @DisplayName("the ArkTS rule set covers every documented defect")
    void shipsTheExpectedRules() throws IOException {
        ArkTSRules.shipsTheExpectedRules(rules());
    }

    @Test
    @DisplayName("the frontend ships the same rule set")
    void theFrontendShipsTheRules() throws IOException {
        List<String> ids = new ArrayList<>();
        for (Rule rule : new ArkTSFrontend().defaultRules()) {
            ids.add(rule.id());
        }
        assertEquals(ArkTSRules.EXPECTED, ids);
    }

    @Test
    @DisplayName("every rule of the ArkTS set can be evaluated")
    void everyConditionEvaluates() throws IOException {
        ArkTSRules.everyConditionEvaluates(rules());
    }

    @Test
    @DisplayName("the thresholds of ArkTS follow the language")
    void theThresholdsFitArkTS() throws IOException {
        // The method that builds the user interface of a screen is the one
        // member of a component that is not behaviour, so a data class of
        // ArkTS may have exactly one member that is not an accessor.
        assertTrue(ArkTSRules.conditionOf(rules(), "DATA_CLASS").contains("nom_nonacc <= 1.0"),
                ArkTSRules.conditionOf(rules(), "DATA_CLASS"));

        // The description of a user interface is a tree, and a tree is
        // written one line per node, so a method of a component is allowed
        // to be longer than a method of TypeScript before it is reported.
        assertTrue(ArkTSRules.conditionOf(rules(), "LONG_METHOD").contains("loc > 120"),
                ArkTSRules.conditionOf(rules(), "LONG_METHOD"));
    }

    @Test
    @DisplayName("the threshold of the exposed state follows the language")
    void theExposedStateThresholdFitsTheLanguage() throws IOException {
        // The number of public attributes that counts as too much state
        // is calibrated for the language: it is the smallest number at
        // which the criterion reports at most two percent of the types of
        // a real project of the language.
        assertTrue(ArkTSRules.conditionOf(rules(), "EXPOSED_STATE").contains("npa >= 10.0"),
                ArkTSRules.conditionOf(rules(), "EXPOSED_STATE"));
    }
}
