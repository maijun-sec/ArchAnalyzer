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

import io.github.maijunsec.archanalyzer.core.detection.Rule;
import io.github.maijunsec.archanalyzer.core.detection.RuleLoader;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for the detection strategies that the JavaScript rule set ships
 * with.
 *
 * <p>Every condition is evaluated against a small model. A rule that
 * mentions a metric which does not exist, or a condition the expression
 * language cannot parse, fails here instead of silently disappearing from
 * the report.
 */
class JavaScriptRulesTest {

    private List<Rule> rules() throws IOException {
        return RuleLoader.loadResource("/rules/javascript-flaws.yml");
    }

    @Test
    @DisplayName("the JavaScript rule set covers every documented defect")
    void shipsTheExpectedRules() throws IOException {
        DialectRules.shipsTheExpectedRules(rules());
    }

    @Test
    @DisplayName("the frontend ships the same rule set")
    void theFrontendShipsTheRules() throws IOException {
        List<String> ids = new java.util.ArrayList<>();
        for (Rule rule : new JavaScriptFrontend().defaultRules()) {
            ids.add(rule.id());
        }
        assertEquals(DialectRules.EXPECTED, ids);
    }

    @Test
    @DisplayName("every rule of the JavaScript set can be evaluated")
    void everyConditionEvaluates() throws IOException {
        DialectRules.everyConditionEvaluates(rules());
    }

    @Test
    @DisplayName("the thresholds of JavaScript follow the language")
    void theThresholdsFitJavaScript() throws IOException {
        // JavaScript hands out its state with fewer accessors than
        // TypeScript does, so two accessors are enough to call a class a
        // data class, where TypeScript asks for four.
        assertTrue(DialectRules.conditionOf(rules(), "DATA_CLASS").contains("nom_acc >= 2.0"),
                DialectRules.conditionOf(rules(), "DATA_CLASS"));

        // JavaScript is written with braces, so a body that is nested four
        // levels deep is as hard to read as it is in Java.
        assertEquals("max_nesting >= 4.0", DialectRules.conditionOf(rules(), "DEEP_NESTING"));

        // JavaScript has no interfaces, so the criterion of an abstraction
        // that nobody uses falls on the types that are exported: a type
        // that nobody outside its own module may use cannot be
        // underutilised.
        assertEquals("((is_exported == 1.0 and fanin == 0.0) and nom >= 1.0)",
                DialectRules.conditionOf(rules(), "UNDERUTILIZED_INTERFACE"));
    }

    @Test
    @DisplayName("the threshold of the exposed state follows the language")
    void theExposedStateThresholdFitsTheLanguage() throws IOException {
        // The number of public attributes that counts as too much state
        // is calibrated for the language: it is the smallest number at
        // which the criterion reports at most two percent of the types of
        // a real project of the language.
        assertTrue(DialectRules.conditionOf(rules(), "EXPOSED_STATE").contains("npa >= 7.0"),
                DialectRules.conditionOf(rules(), "EXPOSED_STATE"));
    }
}
